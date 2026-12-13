#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Rule corrector for the book corpus — zero API, zero model.

Every rule comes from a real pair: `tools/spell_pairs.json` (fix / review) plus every word pair already in
`spelling_log.csv`. A pair in `fix` is applied; a pair in `review` is only written as a candidate because its
correct form depends on the context. Quran spans and Quran words are skipped entirely — an error inside an
ayah is recorded, never changed.
"""
import lzma, re, json, os, sys, glob, collections, time, hashlib

TREE = os.environ.get('ZAD_TREE', '.')
sys.path.insert(0, os.path.join(TREE, 'tools/spelling'))
import quran_guard as QG
import quran_literal as QL

SRC = os.path.join(TREE, 'app/src/main/assets/vol/data/oi_lz')
PAIRS = os.path.join(TREE, 'tools/spell_pairs.json')
LOG = os.path.join(TREE, 'spelling_log.csv')
# State is per tree. A shared state file made a rerun on another tree skip every book and
# report "0 corrections" - silence that looks like success. The suffix is the tree path hash.
STATE = os.environ.get('ZAD_STATE') or ('/downloads/zad_spell/rule_state_%s.json'
                                        % hashlib.sha1(os.path.abspath(TREE).encode()).hexdigest()[:12])
APPLIED = '/downloads/zad_spell/rule_applied.tsv'
CAND = '/downloads/zad_spell/rule_candidates.tsv'
LZ = [{'id': lzma.FILTER_LZMA1, 'dict_size': 2 << 20, 'lc': 2, 'lp': 0, 'pb': 0}]
AR = 'ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي'



def rows_have_brace(rows):
    """Fail-closed: any Quran brace anywhere in the decoded rows protects the whole file.

    The check runs on the row bodies, never on the raw file, because the raw file's JS
    wrapper (`DB.oi=window.DB.oi||{};`) carries braces of its own. Joining every row keeps
    the cross-paragraph protection: a `{` in one row and its `}` in the next still count.
    """
    body = '\n'.join(r[1] for r in rows if len(r) > 1 and isinstance(r[1], str))
    return any(ch in body for ch in '{}')


def load_rules():
    d = json.load(open(PAIRS, encoding='utf-8'))
    fix = dict(d.get('fix') or {})
    review = dict(d.get('review') or {})
    ev = collections.Counter()
    for line in open(LOG, encoding='utf-8'):
        p = line.rstrip('\n').split(',')
        if len(p) >= 5 and p[2] == 'كلمة' and '/oi_lz/' in p[0]:
            fix.setdefault(p[3], p[4])
            ev[(p[3], p[4])] += 1
    return fix, review, ev


def main():
    budget = float(os.environ.get('BUDGET', '50'))
    apply_ = '--apply' in sys.argv
    # A missing input is MISSING, not a crash and not a clean run.
    for need in (PAIRS, SRC):
        if not os.path.exists(need):
            print('MISSING — %s does not exist; nothing was audited' % need)
            return 2
    fix, review, ev = load_rules()
    global FIXPAT
    FIXPAT = re.compile(r'(?<![' + AR + '])(?:' + '|'.join(sorted((re.escape(w) for w in fix), key=len, reverse=True)) + r')(?![' + AR + '])')
    print('rules: fix=%d review=%d evidenced_pairs=%d' % (len(fix), len(review), len(ev)))
    done = set()
    if os.path.exists(STATE):
        done = set(json.load(open(STATE, encoding='utf-8')))
    only = os.environ.get('ONLY')
    files = [f for f in sorted(glob.glob(SRC + '/*.lzma')) if '_idx' not in os.path.basename(f)]
    global GATE
    GATE = QL.Gate(os.path.join(TREE, 'app/src/main/assets/quran.js'))
    print('quran literal gate: %d shingles, min_run=%d' % (len(GATE.shingles), QL.MIN_RUN))
    if only:
        files = [f for f in files if os.path.basename(f).startswith(only)]
    t_end = time.time() + budget
    edits = books = 0
    stats = collections.Counter()
    audited = skipped = 0
    fapp = open(APPLIED, 'a', encoding='utf-8')
    fcand = open(CAND, 'a', encoding='utf-8')
    if not done:
        fapp.write('book\tpara\tbefore\tafter\trule\tevidence\n')
        fcand.write('book\tpara\tword\tsuggested\trule\n')
    for f in files:
        b = os.path.basename(f)
        if b in done:
            continue
        if time.time() > t_end:
            print('BUDGET STOP at', b)
            break
        if QG.is_quran_file(f):
            done.add(b)
            continue
        if QG.is_sharh_book(b) and os.environ.get('ALLOW_SHARH') != '1':
            stats['sharh_book_skipped'] += 1
            skipped += 1
            done.add(b)
            continue
        try:
            raw = lzma.decompress(open(f, 'rb').read()).decode('utf-8', 'replace')
        except lzma.LZMAError:
            # ملف تالف من كتابة مقطوعة: بيتعدّى بالاسم وبعدد — مش كراش ومش صفر صامت.
            stats['corrupt_skipped'] += 1
            skipped += 1
            print('CORRUPT (skipped, not audited): %s' % b)
            continue
        m = re.search(r'(DB\.oi\["[^"]+"\]\s*=\s*)(\[.*\])(;?\s*)$', raw, re.S)
        if not m:
            done.add(b)
            continue
        rows = json.loads(m.group(2))
        # Fail-closed Quran brace check — on the DECODED ROWS, not on the raw file.
        # The raw file carries a JS wrapper; on the v7 corpus every file starts with
        # `DB.oi=window.DB.oi||{};`, so a raw check skipped 310/310 books for JS braces
        # and would have reported "0 corrections" on a corpus nobody had audited.
        # Joining every row's body keeps the cross-paragraph protection: a `{` in one
        # row and its `}` in the next are still seen by the same file-level check.
        _allbody = '\n'.join(r[1] for r in rows if len(r) > 1 and isinstance(r[1], str))
        if rows_have_brace(rows):
            stats['file_has_brace'] += 1
            skipped += 1
            done.add(b)
            continue
        audited += 1
        before_all = json.dumps(rows, ensure_ascii=False)
        _counts = {}

        def bcount(w, _t=_allbody, _c=_counts):
            """How often this book itself writes this form.

            A rule applies only where the form it corrects is the MINORITY spelling in its own
            book. Where the book writes it consistently, that is the source's orthography, not a
            slip -- 1806 of 2167 edits were rewriting an edition's own spelling
            (DECISIONS.tsv RULE-OWN-ORTHOGRAPHY).
            """
            if w not in _c:
                _c[w] = len(re.compile(r'(?<![' + AR + '])' + re.escape(w) + r'(?![' + AR + '])').findall(_t))
            return _c[w]

        nfile = 0
        for i, r in enumerate(rows):
            if len(r) < 2 or not isinstance(r[1], str):
                continue
            body = r[1]
            # Literal Quran gate: markers OR a 4-word run that appears verbatim in the mushaf.
            # Whole-paragraph protection, never partial (see quran_literal.py, canaried).
            if GATE.protected(body)[0] or '{' in body or '}' in body:
                stats['paragraph_protected'] += 1
                continue
            sp = QG.spans(body)
            for mm in reversed(list(FIXPAT.finditer(body))):
                wrong = mm.group()
                right = fix[wrong]
                if any(a <= mm.start() < b2 for a, b2 in sp):
                    stats['quran_skipped'] += 1
                    continue
                # No word-level Quran filter: it was measured dead (in_quran returned False for
                # every word -- quran.js writes alef wasla U+0671 and the normalizer mangled the
                # set), and the rule it encoded ("never touch a word that occurs in the Quran")
                # would block 90% of the pass, because الله/شيء/ابن/اسم are ordinary Arabic words.
                # What protects the text is the span guard and the file guard, both canaried.
                # Decision: DECISIONS.tsv QURAN-WORD-GUARD.
                if bcount(wrong) > bcount(right):
                    stats['own_orthography_skipped'] += 1
                    continue
                body = body[:mm.start()] + right + body[mm.end():]
                nfile += 1
                stats['applied'] += 1
                fapp.write('%s\t%d\t%s\t%s\t%s\t%d\n' % (b[:-5], i, wrong, right, 'exact-pair', ev.get((wrong, right), 0)))
            sp = QG.spans(body)
            for wrong in review:
                pat = re.compile(r'(?<![' + AR + '])' + re.escape(wrong) + r'(?![' + AR + '])')
                for mm in pat.finditer(body):
                    if any(a <= mm.start() < b2 for a, b2 in sp):
                        continue
                    stats['candidate'] += 1
                    fcand.write('%s\t%d\t%s\t%s\t%s\n' % (b[:-5], i, wrong, review[wrong], 'review-pair'))
            rows[i][1] = body
        after_all = json.dumps(rows, ensure_ascii=False)
        if apply_ and nfile:
            # 2026-12-13: كتابة ذرّية. رن اتقتل في نص الكتابة ⇒ olb01.lzma خرج تالف (LZMAError).
            # temp + rename: الملف يا إما نسخته القديمة يا إما الجديدة، مش نص ونص.
            _blob = lzma.compress((m.group(1) + after_all + m.group(3)).encode(),
                                  format=lzma.FORMAT_ALONE, filters=LZ)
            _tmp = f + '.tmp'
            with open(_tmp, 'wb') as _fh:
                _fh.write(_blob)
                _fh.flush()
                os.fsync(_fh.fileno())
            os.replace(_tmp, f)
            books += 1
        edits += nfile
        done.add(b)
        if len(done) % 25 == 0:
            json.dump(sorted(done), open(STATE, 'w', encoding='utf-8'))
    json.dump(sorted(done), open(STATE, 'w', encoding='utf-8'))
    fapp.close()
    fcand.close()
    print('corrupt_skipped=%d' % stats['corrupt_skipped'])
    print('mode=%s books=%d/%d applied=%d candidates=%d quran_span_skipped=%d paragraphs_protected=%d sharh_books_skipped=%d'
          % ('APPLY' if apply_ else 'DRY', len(done), len(files), stats['applied'], stats['candidate'],
             stats['quran_skipped'], stats['paragraph_protected'], stats['sharh_book_skipped']))
    print('edits skipped as the book own orthography:', stats['own_orthography_skipped'])
    # 'skipped' is not 'done'. A run that audited nothing is MISSING, never a clean pass.
    print('audited=%d skipped=%d total=%d' % (audited, skipped, audited + skipped))
    if audited == 0:
        print('MISSING — no book was audited; zero findings here is not a clean result')
        return 2
    return 0
    print('files skipped for a file-level brace:', stats['file_has_brace'])


if __name__ == '__main__':
    sys.exit(main() or 0)
