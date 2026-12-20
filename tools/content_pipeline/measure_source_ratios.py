#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""قياس نسبة المتن لكل كتاب مقابل مصدره — يكتب `tools/SOURCE_RATIOS.tsv`.

قاعدة العدّ (وحدة واحدة في البسط والمقام):
  البسط  : حروف (عنوان + متن) في الأقسام المشحونة، **إلا عنوان بيكرّر نص المتن**
           (كان بيكرّر سلسلة الإسناد فيعدّها مرتين وينفوخ النسبة).
  المقام : حروف المصدر بعد شيل أجهزة المصدر **وسطر حاشية المحقق كامل**
           (من «تعليق» لآخر السطر، مش اللي بعد النقطتين بس).
  الحروف : **عربية فقط** `[\\u0621-\\u064A\\u0671-\\u06D3]` — بدون لاتيني (أكواد OpenITI) وبدون تشكيل.
           (اللاتيني كان بيكبّر المقام ٣٫٤٪ ويخلي كل كتاب يبان ناقص.)
الأجهزة المشالة: `#META#…` · `######OpenITI#` · `PageV\\d+P\\d+` · `ms\\d+` · `@[A-Z]{2,8}\\d+` · `[ص: N]` · `ص: N` · `[N]`

تعريف 2026-12-13 (بعد قياس `ola` على مصدره بالبصمة): العنوان المكرر من المتن مش بيتحسب،
وسطر الحاشية بيتشال كامل. القياس على 42 كتاب: مفيش كتاب اتحرك أكتر من 0.005 إلا `sadi` (كان صفه قديم).
قيد معروف: نسبة `ola` 0.9942 وفيها 0.6% (75,038 حرف) هي ملاحظات محقق مكتوبة `#` من غير كلمة
«تعليق» — الـregex مش بيفرّقها عن نص الكتاب في كتب تانية، فسايبها في المقام بدل ما يتحايل عليها.
قاعدة: أي تغيير في تعريف المقياس لازم يتجرّب على كل الصفوف الأول — قاعدة بتكسر نص البيانات قاعدة غلط.
المصدر: `tools/SOURCE_MAP.tsv` (مفتاح الكتاب → معرّف المصدر) بأولوية، وإلا معرّف OpenITI من `lic`.
`supersededVolumes` في الكتالوج بتتشال من العدّ (مجلدات ميتة).
"""
import argparse, csv, hashlib, json, lzma, os, re, sys

HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
OID = re.compile(r'([0-9]{4}[A-Za-z][\w\.\-]*?ara\d)')
FOOT = re.compile(r'تعليق\s+\S[^\n:]{0,40}:\s*(.*)')
CODE = re.compile(r'#META#[^\n]*|######OpenITI#|@[A-Z]{2,8}\d+|ms\d+|PageV\d+P\d+|\[\s*ص\s*:\s*\d+\s*\]|ص\s*:\s*\d+|\[\d+\]')
ARABIC = re.compile(r'[\u0621-\u064A\u0671-\u06D3]')

def letters(s):
    return len(ARABIC.findall(CODE.sub(' ', s)))

def norm(s):
    return re.sub(r'\s+', '', CODE.sub(' ', s))

def load_map(root):
    m = {}
    p = os.path.join(root, 'tools/SOURCE_MAP.tsv')
    if not os.path.exists(p):
        return None                       # MISSING: the caller must fail, not measure against nothing
    if True:
        for ln in open(p, encoding='utf-8'):
            if ln.startswith('#') or not ln.strip():
                continue
            parts = ln.rstrip('\n').split('\t')
            if len(parts) >= 2:
                m[parts[0]] = parts[1]
    return m

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--sources', default='/tmp/srcs')
    ap.add_argument('--out', default=None)
    a = ap.parse_args()
    root = os.path.abspath(a.tree)
    D = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    out = a.out or os.path.join(root, 'tools/SOURCE_RATIOS.tsv')
    books = json.load(open(os.path.join(root, 'app/src/main/assets/oi_books.json'), encoding='utf-8'))['books']
    srcs = {f[:-4]: os.path.join(a.sources, f) for f in os.listdir(a.sources) if f.endswith('.txt')}
    smap = load_map(root)
    if smap is None:
        print('SOURCE_RATIOS: FAIL — tools/SOURCE_MAP.tsv غايب: مفيش مصدر معلن لأي كتاب، والنِسب مش هتتحسب')
        return 2
    rows = []
    for b in books:
        k = b.get('key') or ''
        m = OID.search(b.get('lic') or '')
        sid = smap.get(k) or (m.group(1) if m else '')
        if not k or sid not in srcs:
            continue
        dead = set(b.get('supersededVolumes') or [])
        tot = 0; nf = 0
        for f in sorted(os.listdir(D)):
            if not f.endswith('.lzma') or '_idx' in f or not f.startswith(k):
                continue
            base = f[len(k):-5]
            if base and not base.isdigit():
                continue
            if f[:-5] in dead:
                continue
            raw = lzma.open(os.path.join(D, f), 'rt', encoding='utf-8').read()
            mm = HEAD.match(raw)
            d, _ = json.JSONDecoder().raw_decode(raw[mm.end():])
            body_all = norm('\n'.join((x[1] or '') for x in d))
            for x in d:
                tt, bd = x[0] or '', x[1] or ''
                tot += letters(bd)
                nt = norm(tt)
                # العنوان بيتحسب إلا لو بيكرّر نص المتن (سلسلة الإسناد كانت بتتعدّ مرتين)
                if not (len(nt) > 12 and nt in body_all):
                    tot += letters(tt)
            nf += 1
        if not nf:
            continue
        blob = open(srcs[sid], 'rb').read()
        ssha = hashlib.sha256(blob).hexdigest()
        text = blob.decode('utf-8-sig', 'replace')
        # المقام = متن المصدر بدون حواشي المحقق — السطر كامل (اسم المحقق + نصه).
        # النسخة القديمة كانت بتشيل اللي بعد النقطتين بس، فاسم المحقق يفضل في المقام.
        foot = [ln for ln in text.split('\n') if not ln.startswith('#META#') and FOOT.search(ln)]
        sl = letters(text) - letters('\n'.join(foot))
        rows.append((k, sid, nf, tot, sl, round(tot / sl, 4) if sl else 0.0, ssha))
    # عمود basis: استثناء مسمّى بسبب مقيس — بيتحفظ زي ما هو، مش بيتولّد
    old = {}
    if os.path.exists(out):
        for r in csv.DictReader(open(out, encoding='utf-8'), delimiter='\t'):
            if r.get('basis'):
                old[r['book']] = r['basis']
    den = 'source minus editor footnotes — pattern: line matching «تعليق <name> :» — measured 2026-12-12'
    rows = [tuple(r) + (old.get(r[0], ''), den) for r in rows]
    rows.sort()
    with open(out, 'w', encoding='utf-8', newline='') as f:
        w = csv.writer(f, delimiter='\t')
        w.writerow(['book', 'source', 'volFiles', 'shippedLetters', 'sourceLetters', 'ratio', 'source_sha256', 'basis', 'denominator'])
        w.writerows(rows)
    print(f'SOURCE_RATIOS: {len(rows)} كتاب · {len(books) - len(rows)} بلا مصدر محلي · {out}')
    return 0

if __name__ == '__main__':
    sys.exit(main())
