#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يبني جزء oi_lz من ملف مصدر OpenITI — قاعدة التقسيم 2026-12-13.
`###`=قسم جديد · `#`=سطر متن في القسم الحالي · `~~`=تكملة · `PageV*/ms*`/`#META#`=ترميز يتشال.
صفر سطر يتحوّل قسمًا من غير `###`.
  python3 build_oi_part.py --source X.mARkdown --key olr --out /tmp/olr01.lzma
"""
import argparse, hashlib, json, lzma, re, sys

META_END = '#META#Header#End#'
# ضغط حتمي: كل المعاملات مكتوبة — صفر اعتماد على الافتراضي (2026-12-13)
FILTERS = [{'id': lzma.FILTER_LZMA1, 'preset': 6, 'dict_size': 1 << 23}]
HEAD = re.compile(r'^#+\s*\|')  # عنوان = أي مستوى # + شرطة، مش النص اللي بيبدأ بـ#


PAGE = re.compile(r'^#+\s*\$\s*[\d\s\-–—]*')   # علامة صفحة `### $ 1 -` — مش عنوان ومش متن


def strip_markup(s):
    s = re.sub(r'\s?PageV\d+P\d+', '', s)
    s = re.sub(r'\s?ms\d+', '', s)
    return s


def parse(text):
    lines = text.split('\n')
    start = 0
    for i, l in enumerate(lines):
        if l.startswith(META_END):
            start = i + 1
            break
    secs = []
    cur = None
    for i in range(start, len(lines)):
        l = lines[i]
        if not l.strip():
            continue
        if PAGE.match(l):
            continue                      # علامة صفحة: تتشال، مش قسم ومش متن
        if HEAD.match(l):
            if cur:
                secs.append(cur)
            cur = [re.sub(r'^#+\s*\|*\s*', '', l).strip(), []]
            continue
        if l.startswith('~~'):
            t = strip_markup(l[2:].strip())
            if cur is None:
                cur = ['', []]
            if cur[1]:
                cur[1][-1] = cur[1][-1] + ' ' + t
            else:
                cur[1].append(t)
            continue
        if l.startswith('#'):
            if cur is None:
                cur = ['', []]
            cur[1].append(strip_markup(l[1:].strip()))
            continue
        if cur is not None:
            cur[1].append(strip_markup(l.strip()))
    if cur:
        secs.append(cur)
    return [(t, ' '.join(b).strip()) for t, b in secs]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--source', required=True)
    ap.add_argument('--key', required=True)
    ap.add_argument('--out', required=True)
    a = ap.parse_args()
    text = open(a.source, encoding='utf-8', errors='replace').read()
    # fail-closed: مصدر بلا ### مالوش قاعدة معروفة — القاعدة الحالية بتحوّله قسم واحد،
    # وده يمسح الكتاب. فبنرفض البناء بدل ما نطلّع ناتج غلط (2026-12-13، عيّنة ٣ من ٦).
    # `######OpenITI#` بيبدأ بـ### كمان — فبنعدّ العناوين الحقيقية `#+ |` (أي مستوى)
    n_head = sum(1 for l in text.split(chr(10)) if re.match(r'^#+\s*\|', l))
    if n_head == 0:
        print('REFUSED — المصدر بلا ### (صفر عنوان) ⇒ قاعدة مختلفة · مش هبني · ' + a.source,
              file=sys.stderr)
        return 3
    secs = parse(text)
    arr = [[t, b] for t, b in secs]
    head = 'DB.oi=window.DB.oi||{};DB.oi["%s"]=' % a.key
    blob = (head + json.dumps(arr, ensure_ascii=False) + ';').encode('utf-8')
    open(a.out, 'wb').write(lzma.compress(blob, format=lzma.FORMAT_ALONE, filters=FILTERS))
    data = open(a.out, 'rb').read()
    letters = sum(len(t) + len(b) for t, b in secs)
    print('key=%s · أقسام=%d · بعنوان=%d · بلا_عنوان=%d · حروف=%d · lzma=%d · sha256=%s' % (
        a.key, len(secs), sum(1 for t, b in secs if t), sum(1 for t, b in secs if not t),
        letters, len(data), hashlib.sha256(data).hexdigest()))
    return 0


if __name__ == '__main__':
    sys.exit(main())
