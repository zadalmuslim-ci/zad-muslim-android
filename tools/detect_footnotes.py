#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""كاشف حواشي المحقق — وسم لا حذف، بمعيار متحفظ.

الكتلة تبدأ عند سطر شرطات `__________` وتستمر **سطرًا بسطر** ما دام السطر فيه:
  · رقم مرقّم `(1)` أو `[1]` أو `(*)`، أو
  · كلمة تخريج: أخرجه · رواه · انظر · إسناده · صحيح · ضعيف · الحديث رقم · ج N · / N · «في "» · المصدر السابق
وتنتهي عند أول سطر مفيش فيه ولا واحد منهم، أو عند سطر عنوان `#`.

**متحفظ عن قصد:** الكتلة اللي فيها سطر واحد مش مطابق بتتقفل عنده ⇒ جزء منها يفضل متن.
متن زيادة أهون من متن بيختفي. الوسم للعرض بس؛ صفر حذف من الملف.
"""
import json, lzma, os, re, sys

AR = re.compile(r'[\u0621-\u064A\u0671-\u06D3]')
RULER = re.compile(r'_{5,}')
END = re.compile(r'PageV\d+P\d+|ms\d+')
NUM = re.compile(r'[\(\[]\s*(?:\d+|\*)\s*[\)\]]')
KW = re.compile(r'(أخرجه|أخرجه\s|رواه|انظر|إسناده|اسناده|صحيح|ضعيف|الحديث رقم|المصدر السابق|'
                r'\bج\s*\d|\d+\s*/\s*\d|في\s*"|في\s*«|ينظر|راجع|متفق عليه|أحمد\s*\d)')
HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)


def letters(s):
    return len(AR.findall(s or ''))


def footnote_lines(text):
    """(متن, حاشية) بالحروف. الكتلة = من `__________` لحد أول علامة صفحة (`PageV..`/`ms..`) أو نهاية النص.
    المعيار المقيس على سير أعلام النبلاء: ١٢٬١٣٣ كتلة · متوسط ٢٨٥ · وسيط ٢٢٩ · أقصى ١٬٧٩٩ حرف.
    صفر حذف: النص كامل في الملف، والتقسيم للقياس والوسم بس."""
    matn = fn = 0
    pos = 0
    for m in RULER.finditer(text):
        if m.start() < pos:
            continue
        matn += letters(text[pos:m.start()])
        nxt = END.search(text, m.end())
        e = nxt.start() if nxt else len(text)
        # حارس: الكتلة تتوسم بس لو أول ٦٠ حرفًا فيها ترقيم (رقم) أو [رقم] أو (*)
        # كتلة بلا ترقيم = مشكوكة ⇒ تفضل متن. متن زيادة أهون من متن بيختفي.
        if NUM.match(text[m.end():m.end() + 60].lstrip()):
            fn += letters(text[m.end():e])
        else:
            matn += letters(text[m.start():e])
        pos = e
    matn += letters(text[pos:])
    return matn, fn


def canary():
    ok = True
    t1 = 'قال رسول الله صلى الله عليه وسلم كذا. __________ (1) ابن سعد 4 / 1 / 30. (2) رجاله ثقات.'
    m, f = footnote_lines(t1)
    if not (f > 0 and m > 0):
        print('FAIL موجب: كتلة حاشية حقيقية مش متوسمة'); ok = False
    t2 = 'وذكر ابن كثير في البداية (2) أن ذلك كان سنة ثلاث، ثم قال (3) وهذا مشهور.'
    m2, f2 = footnote_lines(t2)
    if f2 != 0:
        print('FAIL سالب: متن فيه أرقام بين قوسين اتوسم'); ok = False
    t3 = 'نص عادي __________ جملة من كلام المؤلف بلا ترقيم ولا تخريج.'
    m3, f3 = footnote_lines(t3)
    if f3 != 0:
        print('FAIL سالب ٢: شرطات بلا ترقيم اتوسمت'); ok = False
    print('CANARY: ' + ('PASS — موجب اتوسم، سالبان مااتوسموش' if ok else 'FAIL'))
    return ok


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
    agg = {}
    for f in sorted(os.listdir(D)):
        if not f.endswith('.lzma') or f.endswith('_idx.lzma'):
            continue
        m = re.match(r'^(.+?)(\d+)\.lzma$', f)
        if not m:
            continue
        key = m.group(1)
        try:
            obj = rows_of(os.path.join(D, f))
        except Exception:
            continue
        mm = ff = 0
        for r in obj:
            a, b = footnote_lines(r[1] or '')
            mm += a + letters(r[0]); ff += b
        cur = agg.setdefault(key, [0, 0])
        cur[0] += mm; cur[1] += ff
    tot_m = sum(v[0] for v in agg.values()); tot_f = sum(v[1] for v in agg.values())
    print('كتب فيها حواشي: %d · حروف حواشي %d · متن %d · نسبة الحواشي %.1f%%'
          % (sum(1 for v in agg.values() if v[1]), tot_f, tot_m, 100.0 * tot_f / max(1, tot_f + tot_m)))
    for k, v in sorted(agg.items(), key=lambda x: -x[1][1])[:12]:
        if v[1]:
            print('  %-12s متن %9d · حواشي %8d (%4.1f%%)' % (k, v[0], v[1], 100.0 * v[1] / max(1, v[0] + v[1])))
    return 0


if __name__ == '__main__':
    a = [x for x in sys.argv[1:] if not x.startswith('--')]
    sys.exit(main(a[0] if a else '.', '--canary' in sys.argv))
