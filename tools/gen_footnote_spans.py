#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يولّد `tools/FOOTNOTE_SPANS.tsv` — مواضع حواشي المحقق جوّه أقسام الكتب. صفر مسّ بالمتن.

القرار (main، ١٢ ديسمبر ٢٠٢٦): الوسم بقائمة مواضع منفصلة (ج) — النص المشحون يفضل بايت ببايت زي ما هو،
والفلتر في طبقة العرض. القايمة **تتولّد** ولا تُكتب بالإيد، فتقدر تتقارن وتتولّد من جديد.

القاعدة (متحفظة): الكتلة تبدأ عند `__________` وتنتهي عند أول `PageV…`/`ms…` أو نهاية القسم،
وتتوسم **بس** لو أول ٦٠ حرفًا بعد الشرطات فيها ترقيم `(1)`/`[1]`/`(*)`. غير كده ⇒ تفضل متن.

الأعمدة: key · vol · sec · from · to · reason
  from/to = إزاحة بالحرف (code point) جوّه **متن القسم** (العنصر الثاني في [عنوان, متن])، ‏to حصرية.

  python3 tools/gen_footnote_spans.py <tree> [--canary]
"""
import json, lzma, os, re, sys

RULER = re.compile(r'_{5,}')
END = re.compile(r'PageV\d+P\d+|ms\d+')
NUM = re.compile(r'^\s*[\(\[]\s*(?:\d+|\*)\s*[\)\]]')
HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
OUT = os.path.join('tools', 'FOOTNOTE_SPANS.tsv')


# 2026-12-12: النهاية كانت أول علامة صفحة OpenITI (`PageV01P013`/`ms001`)، فالمدى بين الشرطات وعلامة
# الصفحة هو اللي كان بيتقاس — مش الحاشية. التوزيع كان: وسيط 375 · متوسط 441 · أطول 2,431 · 34.7% فوق 500.
# النهاية بقت **أول `(n)` في أول سطر** (حاشية تالية)، ولو مفيش: الـspan **unbounded ويتشال** —
# مش بيتقصّ عند رقم اعتباطي، لأن الحاشية الناقصة أسوأ من الغياب: بتدّعي إنها كاملة.
NEXTNOTE = re.compile(r'[\(\[]\s*(?:\d+|\*)\s*[\)\]]')


def spans_in(text, stats=None):
    out = []
    pos = 0
    for m in RULER.finditer(text):
        if m.start() < pos:
            continue
        head = NUM.match(text[m.end():m.end() + 60].lstrip())
        if not head:
            continue
        # البحث عن الحاشية **التالية** يبدأ بعد رقم الحاشية الحالية، وإلا الـspan بيقف على رقمه هو.
        skip = m.end() + (len(text[m.end():m.end() + 60]) - len(text[m.end():m.end() + 60].lstrip())) + head.end()
        nxt = NEXTNOTE.search(text, skip)
        if nxt is None:
            # مفيش حاشية تالية: مش بنقصّ، بنشيل.
            if stats is not None:
                stats['unbounded'] = stats.get('unbounded', 0) + 1
            pos = m.end()
            continue
        e = nxt.start()
        # حاشية بلا نص (رقم وبس) مش حاشية — بتعرض للمستخدم رقم من غير كلام. بتتشال وتتعدّ لوحدها.
        body = text[m.end():e].strip()
        if len(NUM.sub('', body, count=1).strip()) < 3:
            if stats is not None:
                stats['empty'] = stats.get('empty', 0) + 1
            pos = e
            continue
        out.append((m.start(), e))
        pos = e
    return out


def canary():
    ok = True
    s = spans_in('قال رسول الله كذا. __________ (1) ابن سعد 4 / 1 / 30. (2) رجاله ثقات.')
    if len(s) != 1:
        print('FAIL موجب: كتلة حاشية حقيقية مش موجودة'); ok = False
    s2 = spans_in('وذكر ابن كثير في البداية (2) أن ذلك كان سنة ثلاث، ثم قال (3) وهذا مشهور.')
    if s2:
        print('FAIL سالب: متن فيه أرقام بين قوسين اتوسم'); ok = False
    s3 = spans_in('نص عادي __________ جملة من كلام المؤلف بلا ترقيم.')
    if s3:
        print('FAIL سالب ٢: شرطات بلا ترقيم اتوسمت'); ok = False
    print('CANARY: ' + ('PASS — موجب موجود، سالبان مش موجودين' if ok else 'FAIL'))
    return ok


def catalogue_keys(root='.'):
    """مفاتيح الكتالوج — المرجع لتقسيم اسم الملف لمفتاح + رقم جزء."""
    p = os.path.join(root, 'app/src/main/assets/oi_books.json')
    d = json.load(open(p, encoding='utf-8'))
    rows = d if isinstance(d, list) else d.get('books', d)
    return {r['key'] for r in rows if isinstance(r.get('key'), str) and not r['key'].startswith('data:')}


def volume_files(root='.'):
    """خريطة (key, vol) → مسار الجزء. المفتاح = أطول مفتاح معروف في الكتالوج الملف بيبدأ بيه، والباقي أرقام.

    2026-12-12 (عيب مقيس): `(.+?)(\\d+)\\.lzma` غير جشِع، فـ`x05901.lzma` كان بيطلع ('x', 5901) بدل
    ('x059', 1) — ٥٦٥ span (٥٫١٪) اتنسبوا لكتاب «x» مش موجود في الكتالوج (مواضع ميتة) وبرقم جزء غلط.
    """
    D = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    keys = sorted(catalogue_keys(root), key=len, reverse=True)
    out = {}
    for f in sorted(os.listdir(D)):
        if not f.endswith('.lzma') or f.endswith('_idx.lzma'):
            continue
        stem = f[:-len('.lzma')]
        for k in keys:
            if stem.startswith(k):
                rest = stem[len(k):]
                if rest.isdigit():
                    out[(k, int(rest))] = os.path.join(D, f)
                    break
    return out


def rows_of(path):
    t = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    m = HEAD.match(t)
    return json.JSONDecoder().raw_decode(t[m.end():])[0]


def main(root='.', canary_only=False):
    if not canary():
        return 1
    if canary_only:
        return 0
    D = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    files = {}
    for (k, v), path in volume_files(root).items():
        files.setdefault(k, []).append((v, os.path.basename(path)))
    out = ['key\tvol\tsec\tfrom\tto\treason']
    n = 0
    for key in sorted(files):
        for vol, f in sorted(files[key]):
            try:
                obj = rows_of(os.path.join(D, f))
            except Exception:
                continue
            for i, r in enumerate(obj):
                for a, b in spans_in(r[1] or ''):
                    out.append('%s\t%d\t%d\t%d\t%d\t%s' % (key, vol, i, a, b, 'رقم في أول ٦٠ حرفًا'))
                    n += 1
    open(os.path.join(root, OUT), 'w', encoding='utf-8').write('\n'.join(out) + '\n')
    print('FOOTNOTE_SPANS.tsv: %d span في %d كتاب' % (n, len({l.split(chr(9))[0] for l in out[1:]})))
    return 0


if __name__ == '__main__':
    a = [x for x in sys.argv[1:] if not x.startswith('--')]
    sys.exit(main(a[0] if a else '.', '--canary' in sys.argv))
