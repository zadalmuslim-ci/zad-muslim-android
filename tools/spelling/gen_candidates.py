#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Zad spelling audit — candidate generation (deterministic, local, zero network, zero edits).

Per book file it tokenizes every paragraph body (Quran spans and «quoted» spans are skipped) and
flags candidates by three rules:
  exact    : the token is in a hand-built list of definite Arabic spelling errors
  chars    : tatweel inside a word / 3+ repeated letter / latin or digit glued to Arabic / invisible char
  typo     : token is rare in its own book (<=RARE) and one allowed spelling edit away from a much more
             frequent token in the same book that shares its first 3 letters (doubling, transposition,
             confusable letter, long-vowel insertion/deletion)
Nothing is written back to any text. Output is one JSONL row per candidate.
"""
import lzma, re, json, os, sys, glob, collections, time

MARKS = set('\u064b\u064c\u064d\u064e\u064f\u0650\u0651\u0652\u0653\u0654\u0655\u0656\u0657\u0658\u0670'
            '\u06d6\u06d7\u06d8\u06d9\u06da\u06db\u06dc\u06dd\u06de\u06df\u06e0\u06e1\u06e2\u06e3'
            '\u06e4\u06e5\u06e6\u06e7\u06e8\u06e9\u06ea\u06eb\u06ec\u06ed')
TATWEEL = '\u0640'
INVIS = {'\u200b', '\u200c', '\u200d', '\u200e', '\u200f', '\ufeff', '\u00ad'}
AR = 'ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي'
TOKEN_RE = re.compile('[' + AR + '\u064b-\u0652\u0670\u0640]+')
QURAN = re.compile(r'[{}\u06de\u06e9\u06dd][^{}\u06de\u06e9]{0,400}[}\u06dd]|\ufd3f[^\ufd3e]{0,600}\ufd3e')
QUOTE = re.compile(r'\u00ab[^\u00bb]{0,600}\u00bb')

EXACT = {
    'إسم': 'اسم', 'الإسم': 'الاسم', 'إسمه': 'اسمه', 'إسمها': 'اسمها', 'إجتماع': 'اجتماع',
    'إحتجاج': 'احتجاج', 'إحترام': 'احترام', 'إستغفار': 'استغفار', 'إستقامة': 'استقامة',
    'إستغفر': 'استغفر', 'إستطاع': 'استطاع', 'إستمع': 'استمع', 'إستماع': 'استماع',
    'إنصراف': 'انصراف', 'إنكسار': 'انكسار', 'إبتدأ': 'ابتدأ', 'إبتداء': 'ابتداء',
    'مسئلة': 'مسألة', 'مسائلة': 'مسألة', 'مسئولية': 'مسؤولية', 'شئ': 'شيء', 'شىء': 'شيء',
    'شيئ': 'شيء', 'عبئ': 'عبء', 'بطئ': 'بطء', 'مسئول': 'مسؤول', 'هذة': 'هذه',
    'هاذه': 'هذه', 'هاذا': 'هذا', 'ذالك': 'ذلك', 'كذالك': 'كذلك', 'اللة': 'الله',
    'الذى': 'الذي', 'التى': 'التي', 'هى': 'هي', 'فى': 'في', 'لاكن': 'لكن',
    'اذا': 'إذا', 'اولئك': 'أولئك', 'هؤلا': 'هؤلاء', 'إنشالله': 'إن شاء الله',
    'انشالله': 'إن شاء الله', 'انشاءالله': 'إن شاء الله',
}
PROTECTED = {'الله', 'اللهم', 'صلى', 'رضي', 'تعالى', 'عز', 'جل'}
RARE = 2
NBMIN = 200
RATIO = 50
MINLEN = 4
HEAD = 3
VOW = set('اوياء')
CONF = {'ة': 'ه', 'ه': 'ة', 'ى': 'ي', 'ي': 'ى', 'ض': 'ظ', 'ظ': 'ض', 'ص': 'س', 'س': 'ص',
        'ث': 'ت', 'ت': 'ث', 'ق': 'ف', 'ف': 'ق', 'ذ': 'ز', 'ز': 'ذ', 'ح': 'خ', 'خ': 'ح'}


def base(t):
    return ''.join(c for c in t if c not in MARKS and c != TATWEEL)


def norm(t):
    b = base(t)
    for a, c in (('أ', 'ا'), ('إ', 'ا'), ('آ', 'ا'), ('ؤ', 'و'), ('ئ', 'ي'), ('ى', 'ي')):
        b = b.replace(a, c)
    return b


def one_edit_class(a, b):
    if a == b:
        return False
    la, lb = len(a), len(b)
    if abs(la - lb) > 1:
        return False
    if la == lb:
        diff = [(x, y) for x, y in zip(a, b) if x != y]
        if len(diff) == 1:
            x, y = diff[0]
            return CONF.get(x) == y or (x in VOW or y in VOW)
        if len(diff) == 2:
            i = next(i for i in range(la) if a[i] != b[i])
            return a[i] == b[i + 1] and a[i + 1] == b[i] and (a[i] in VOW or a[i + 1] in VOW)
        return False
    s, l = (a, b) if la < lb else (b, a)
    for i in range(len(l)):
        if l[:i] + l[i + 1:] == s:
            return True
    return False


def read_oi(path):
    raw = lzma.decompress(open(path, 'rb').read()).decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\["[^"]+"\]\s*=\s*(\[.*\]);?\s*$', raw.strip(), re.S)
    if not m:
        raise ValueError('no DB.oi row')
    return json.loads(m.group(1))


def paragraphs(rows):
    for ridx, row in enumerate(rows):
        body = row[1] if len(row) > 1 else ''
        if not isinstance(body, str):
            continue
        body = body.strip()
        if len(body) < 20:
            continue
        yield ridx, body


def spans(txt):
    sp = [(m.start(), m.end()) for m in QURAN.finditer(txt)]
    sp += [(m.start(), m.end()) for m in QUOTE.finditer(txt)]
    return sp


def in_span(pos, sp):
    for a, b in sp:
        if a <= pos < b:
            return True
    return False


def candidates_for_book(path):
    rows = read_oi(path)
    freq = collections.Counter()
    surf = collections.defaultdict(collections.Counter)
    parsed = []
    for ridx, body in paragraphs(rows):
        toks = [(m.start(), m.end(), m.group()) for m in TOKEN_RE.finditer(body)]
        sp = spans(body)
        parsed.append((ridx, body, toks, sp))
        for s, e, t in toks:
            if in_span(s, sp):
                continue
            k = norm(t)
            if len(k) < 2:
                continue
            freq[k] += 1
            surf[k][base(t)] += 1
    byhead = collections.defaultdict(list)
    for k, n in freq.items():
        if n >= NBMIN:
            byhead[k[:HEAD]].append(k)
    out = []
    for ridx, body, toks, sp in parsed:
        for s, e, t in toks:
            if in_span(s, sp):
                continue
            b = base(t)
            if len(b) < MINLEN or b in PROTECTED:
                continue
            k = norm(t)
            f = freq[k]
            ctx = body[max(0, s - 90):min(len(body), e + 90)].replace('\n', ' ')
            rule = sug = None
            if t in EXACT:
                rule, sug = 'exact', EXACT[t]
            elif any(c in INVIS for c in t):
                rule = 'chars'
            elif TATWEEL in t.strip(TATWEEL) or re.search('([' + AR + r'])\1{2,}', b):
                rule = 'chars'
            elif re.search('[' + AR + '][0-9A-Za-z]|[0-9A-Za-z][' + AR + ']', t):
                rule = 'chars'
            elif f <= RARE:
                best, bestf = None, 0
                for c in byhead.get(k[:HEAD], ()):
                    if freq[c] >= RATIO * max(f, 1) and freq[c] > bestf and one_edit_class(k, c):
                        best, bestf = c, freq[c]
                if best:
                    rule = 'typo'
                    sug = surf[best].most_common(1)[0][0]
            if rule:
                out.append({'book': os.path.basename(path)[:-5], 'para': ridx, 'word': t,
                            'suggestion': sug or '', 'rule': rule, 'ctx': ctx, 'local_freq': f})
    return out, len(parsed), sum(freq.values())


def main():
    src, out = sys.argv[1], sys.argv[2]
    stats = sys.argv[3] if len(sys.argv) > 3 else out + '.stats.tsv'
    files = [f for f in sorted(glob.glob(src + '/*.lzma')) if '_idx' not in os.path.basename(f)]
    lo = int(sys.argv[4]) if len(sys.argv) > 4 else 0
    hi = int(sys.argv[5]) if len(sys.argv) > 5 else len(files)
    done = set()
    if os.path.exists(stats):
        for i, line in enumerate(open(stats, encoding='utf-8')):
            if i == 0:
                continue
            done.add(line.split('\t')[0])
    new = not os.path.exists(stats)
    t_end = time.time() + float(os.environ.get('BUDGET', '100'))
    with open(out, 'a', encoding='utf-8') as fh, open(stats, 'a', encoding='utf-8') as sh:
        if new:
            sh.write('book\tparagraphs\ttokens\tcandidates\texact\tchars\ttypo\n')
        for p in files[lo:hi]:
            if os.path.basename(p)[:-5] in done:
                continue
            if time.time() > t_end:
                print('BUDGET STOP at', os.path.basename(p))
                break
            try:
                cands, npar, ntok = candidates_for_book(p)
            except Exception as ex:
                print('ERR', os.path.basename(p), ex, file=sys.stderr)
                continue
            cnt = collections.Counter(c['rule'] for c in cands)
            for c in cands:
                fh.write(json.dumps(c, ensure_ascii=False) + '\n')
            fh.flush()
            sh.write('%s\t%d\t%d\t%d\t%d\t%d\t%d\n' % (os.path.basename(p)[:-5], npar, ntok, len(cands),
                                                       cnt['exact'], cnt['chars'], cnt['typo']))
            sh.flush()
            print('%-16s paras=%-6d tok=%-7d cands=%-5d' % (os.path.basename(p)[:-5], npar, ntok, len(cands)))


if __name__ == '__main__':
    main()
