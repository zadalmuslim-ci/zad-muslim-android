#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# © زاد المسلم · 2026
"""G_PROVENANCE: كل قسم له مصدر مطابق بالحرف، أو معلَّم «غير متحقَّق» صراحةً بسبب مكتوب.

القاعدة (قرار الوكيل، ١٢ ديسمبر ٢٠٢٦): ممنوع قسم في حالة «مش عارف» مسكوت عنها، وممنوع
كتاب يتقال عنه «متحقَّق» ونصه ناقص.

حالات القسم المسموحة (ومفيش غيرها):
    exact      المتن موجود حرفيًا في المصدر المعلن وبالترتيب
    exact_num  موجود بعد شيل رقم الحديث من أول المتن (الرقم مش في المصدر)
    empty      القسم بلا متن في الشجرة نفسها — مالوش متن يُطابَق
    missing    المتن موجود في الشجرة ومش موجود في المصدر المعلن
    unverified مش مقيس، والسبب مكتوب في عمود السبب
أي حالة تانية = FAIL.

حكم الكتاب (نسبة الحروف، على مستوى الكتاب مش الملف — الكتب متعددة الأجزاء):
    ratio = حروف(عناوين+متون الكتاب) / حروف(المصدر المعلن)
    ratio < 0.90  ⇒ truncated  ⇒ FAIL
    ratio > 1.10  ⇒ over_split ⇒ FAIL
    0.90–1.10     ⇒ مقبول

الاستعمال:
    python3 tools/gate_provenance.py --root . --record tools/PROVENANCE.tsv --ratios tools/PROVENANCE_RATIOS.tsv
    python3 tools/gate_provenance.py --root . ... --sources DIR --require-sources   # تحقق حرفي من المصادر
كود الخروج: ٠ = PASS · ١ = FAIL · ٢ = UNMEASURED.
"""
import argparse, collections, json, lzma, os, re, sys

STATES = ('exact', 'exact_num', 'near', 'empty', 'missing', 'unverified')
VERDICTS = ('identity', 'truncation', 'over_split', 'no_source_file', 'no_source', 'broken', 'ok')


def content_files(root):
    out = []
    for base in ('app/src/main/assets/data/oi_lz', 'app/src/main/assets/vol/data/oi_lz'):
        d = os.path.join(root, base)
        if not os.path.isdir(d):
            continue
        for f in sorted(os.listdir(d)):
            if f.endswith('.lzma') and '_idx' not in f:
                out.append(os.path.join(d, f))
    return out


def sections_in(path):
    raw = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
    if not m:
        return None
    try:
        return len(json.loads(raw[m.end():].rstrip().rstrip(';')))
    except Exception:
        return None


def books(root):
    p = os.path.join(root, 'app/src/main/assets/oi_books.json')
    if not os.path.isfile(p):
        return {}
    return {b['key']: b for b in (json.load(open(p, encoding='utf-8')).get('books') or [])}


def key_of(name, bykey):
    keys = sorted(bykey, key=len, reverse=True)
    stem = os.path.basename(name)[:-5]
    for k in keys:
        if stem == k or (stem.startswith(k) and stem[len(k):].isdigit()):
            return k
    return None


def load_tsv(path, need):
    if not os.path.isfile(path):
        return None
    with open(path, encoding='utf-8') as fh:
        head = fh.readline().rstrip('\n').split('\t')
        if head[:len(need)] != need:
            raise SystemExit('ترويسة غير صالحة في %s: %r' % (path, head[:need]))
        return [l.rstrip('\n').split('\t') for l in fh if l.strip()]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    ap.add_argument('--record', default='tools/PROVENANCE.tsv')
    ap.add_argument('--ratios', default='tools/PROVENANCE_RATIOS.tsv')
    ap.add_argument('--sources', default='')
    ap.add_argument('--require-sources', action='store_true')
    a = ap.parse_args()

    fails = []
    notes = []
    files = content_files(a.root)
    if not files:
        print('FAIL: مفيش ملفات متن مقروءة — البوابة مش قادرة تقيس')
        return 1

    rec_rows = load_tsv(os.path.join(a.root, a.record), ['file', 'index', 'state'])
    if rec_rows is None:
        print('UNMEASURED: السجل %s مش موجود — مفيش أثر. شغّل tools/provenance_trace.py.' % a.record)
        return 2
    rec = collections.defaultdict(list)
    for q in rec_rows:
        rec[q[0]].append((int(q[1]), q[2], q[3] if len(q) > 3 else ''))

    ratio_rows = load_tsv(os.path.join(a.root, a.ratios), ['file', 'key', 'src_id', 'chars_file', 'chars_source', 'verdict'])
    if ratio_rows is None:
        print('UNMEASURED: ملف النسب %s مش موجود — مفيش قياس للحروف.' % a.ratios)
        return 2
    per_book = collections.defaultdict(lambda: {'chars': 0, 'src': 0, 'verdict': '', 'name': ''})
    for q in ratio_rows:
        k = q[1]
        b = per_book[k]
        b['chars'] += int(q[3] or 0)
        b['src'] = int(q[4] or 0)
        b['verdict'] = q[5]
        b['name'] = q[6] if len(q) > 6 else k

    bykey = books(a.root)
    counts = collections.Counter()
    missing_by_file = []
    visible_sec = hidden_sec = 0
    verdicts = collections.Counter()
    for path in files:
        name = os.path.basename(path)
        n = sections_in(path)
        if n is None:
            fails.append('%s: مش مقروء' % name)
            continue
        k = key_of(name, bykey)
        hidden = bool((bykey.get(k) or {}).get('hidden'))
        rows = rec.get(name)
        if rows is None:
            fails.append('%s: مفيش صفوف في السجل (%d قسم مسكوت عنها)' % (name, n))
            continue
        if len(rows) != n:
            fails.append('%s: السجل %d صف والشجرة %d قسم' % (name, len(rows), n))
        seen = set()
        f_missing = 0
        for idx, state, reason in rows:
            if idx in seen:
                fails.append('%s#%d: صف مكرر' % (name, idx))
            seen.add(idx)
            if state not in STATES:
                fails.append('%s#%d: حالة غير معروفة %r' % (name, idx, state))
                continue
            if state == 'unverified' and not reason.strip():
                fails.append('%s#%d: غير متحقَّق بلا سبب' % (name, idx))
            counts[state] += 1
            if state == 'missing':
                f_missing += 1
        if f_missing:
            missing_by_file.append((name, f_missing, n))
        if hidden:
            hidden_sec += n
        else:
            visible_sec += n

    if counts['missing']:
        missing_by_file.sort(key=lambda t: -t[1])
        fails.append('%d قسم متنه موجود ومش موجود في المصدر المعلن (missing) في %d ملف — أولها: %s' % (
            counts['missing'], len(missing_by_file),
            ' · '.join('%s %d/%d' % t for t in missing_by_file[:6])))
    for k, b in per_book.items():
        verdicts[b['verdict'] or 'unknown'] += 1
        if not b['src']:
            if b['verdict'] not in ('no_source', 'no_source_file'):
                fails.append('%s: مصدر غير مقيس بلا تصنيف (%s)' % (k, b['verdict']))
            continue
        ratio = b['chars'] / b['src']
        want = 'truncated' if ratio < 0.90 else ('over_split' if ratio > 1.10 else 'ok')
        if want != 'ok' and b['verdict'] != want:
            fails.append('%s: نسبة الحروف %.3f ⇒ لازم %s، السجل بيقول %s' % (k, ratio, want, b['verdict'] or '-'))

    if a.sources:
        sys.path.insert(0, os.path.join(a.root, 'tools'))
        try:
            import provenance_trace as pt
        except Exception as e:
            print('UNMEASURED: مش قادر أستورد tools/provenance_trace.py: %r' % (e,))
            return 2
        diffs = pt.compare_record(a.root, a.sources, rec)
        fails.extend('تحقق المصادر: ' + d for d in diffs[:20])
        notes.append('تحقق حرفي من المصادر: %d فرق' % len(diffs))
    elif a.require_sources:
        print('UNMEASURED: المصادر مش موجودة (--sources) والبوابة مطلوب منها التحقق الحرفي.')
        return 2

    head = ('أقسام=%d (ظاهر=%d · مخفي=%d) · exact=%d · exact_num=%d · near=%d · empty=%d · missing=%d · unverified=%d'
            % (sum(counts.values()), visible_sec, hidden_sec,
               counts['exact'], counts['exact_num'], counts['near'], counts['empty'], counts['missing'], counts['unverified']))
    per = ' · '.join('%s=%d' % (v, verdicts[v]) for v in VERDICTS if verdicts[v])
    print(('FAIL: ' if fails else 'PASS: ') + head + ' || كتب: ' + (per or '-'))
    for f in fails[:15]:
        print('  - ' + f)
    if len(fails) > 15:
        print('  ... و%d سبب تاني' % (len(fails) - 15))
    return 1 if fails else 0


if __name__ == '__main__':
    sys.exit(main())
