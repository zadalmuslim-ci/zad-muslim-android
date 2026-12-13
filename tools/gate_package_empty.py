#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G228 — بوابة «صفر كتلة عرض فاضية» على **كل** ملفات data/oi_lz، مش على كتب الـwork.

ليه موجودة
----------
`content_build.py gate` بيقيس بس الكتب اللي في `manifest.tsv` بتاع مجلد العمل. الكتب اللي دخلت
الشجرة قبل وجود البوابة (أو بأداة تانية) مكانش في حاجة بتقيسها: مقيس ٢٠٢٦-١٢-١٣ — ٢٥٨ صفًا
(عنوان وجسم فاضيين) في `ola01` و`olf10`، والحزمة كلها كانت بتعدّي بلا اعتراض.

الحكم بنفس تعريف البوابة الرسمية بالحرف (content_build.py:136):
    not (title or '').strip() and not (body or '').strip()
والمقام بيتطبع دايمًا: صفر ملفات أو صفر صفوف = MISSING (فشل)، مش نجاح.

الاستخدام:
  gate_package_empty.py [--tree DIR] [--canary]
"""
import argparse
import json
import lzma
import os
import re
import sys
import tempfile

KEYRE = re.compile(r'DB\.oi\["([^"]+)"\]\s*=\s*\[')


def balanced(txt, start):
    depth = 0
    ins = False
    esc = False
    for i in range(start, len(txt)):
        c = txt[i]
        if ins:
            if esc:
                esc = False
            elif c == '\\':
                esc = True
            elif c == '"':
                ins = False
        else:
            if c == '"':
                ins = True
            elif c == '[':
                depth += 1
            elif c == ']':
                depth -= 1
                if depth == 0:
                    return txt[start:i + 1]
    return None


def rows_of(path):
    raw = lzma.open(path).read().decode('utf-8', 'replace')
    out = []
    for m in KEYRE.finditer(raw):
        arr = balanced(raw, raw.index('[', m.end() - 1))
        if arr:
            out += json.loads(arr)
    return out


def scan(oi_dir):
    files = sorted(f for f in os.listdir(oi_dir)
                   if f.endswith('.lzma') and not f.endswith('_idx.lzma'))
    rows = 0
    bad = []
    for f in files:
        p = os.path.join(oi_dir, f)
        n = 0
        for row in rows_of(p):
            a = row[0] if len(row) > 0 else ''
            b = row[1] if len(row) > 1 else ''
            rows += 1
            if not (a or '').strip() and not (b or '').strip():
                n += 1
        if n:
            bad.append((f, n))
    return files, rows, bad


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('tree_pos', nargs='?', default=None)
    ap.add_argument('--tree', default=os.environ.get('ZAD_TREE') or '.')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    if a.tree_pos:
        a.tree = a.tree_pos
    if a.canary:
        tmp = tempfile.mkdtemp(prefix='g228-')
        try:
            good = os.path.join(tmp, 'ok01.lzma')
            js = 'DB.oi=window.DB.oi||{};DB.oi["ok1"]=[["باب","نص سليم"],["باب٢","نص"]];'
            open(good, 'wb').write(lzma.compress(js.encode('utf-8'), format=lzma.FORMAT_ALONE))
            files, rows, bad = scan(tmp)
            if bad or not files or not rows:
                print('G228 canary: نظيف ما عدّاش (files=%d rows=%d bad=%s)' % (len(files), rows, bad))
                return 1
            print('G228 canary step1: ملف نظيف ⇒ files=%d rows=%d empty=0 PASS' % (len(files), rows))
            bad_file = os.path.join(tmp, 'bad01.lzma')
            js2 = 'DB.oi=window.DB.oi||{};DB.oi["bad1"]=[["باب","نص"],["",""]];'
            open(bad_file, 'wb').write(lzma.compress(js2.encode('utf-8'), format=lzma.FORMAT_ALONE))
            files, rows, bad = scan(tmp)
            if not bad:
                print('G228 canary: زرعت صفًا فاضيًا والبوابة ما حمرّتش ⇒ البوابة مش بتقيس')
                return 1
            print('G228 canary step2: زرعت صفًا (عنوان+جسم فاضيين) ⇒ files=%d rows=%d empty=%d في %s FAIL'
                  % (len(files), rows, sum(n for _, n in bad), [f for f, _ in bad]))
            empty = os.path.join(tmp, 'empty')
            os.makedirs(empty)
            files, rows, bad = scan(empty)
            if not files or not rows:
                print('G228 canary step3: مجلد فاضي ⇒ files=%d rows=%d MISSING FAIL' % (len(files), rows))
                return 0
            return 1
        finally:
            import shutil
            shutil.rmtree(tmp, ignore_errors=True)
    oi = os.path.join(a.tree, 'app/src/main/assets/vol/data/oi_lz')
    files, rows, bad = scan(oi)
    if not files or not rows:
        print('G228 FAIL: MISSING — files=%d rows=%d (صفر مدخلات مش نجاح)' % (len(files), rows))
        return 1
    if bad:
        print('G228 FAIL: files=%d rows=%d empty=%d' % (len(files), rows, sum(n for _, n in bad)))
        for f, n in bad[:12]:
            print('  %s: %d' % (f, n))
        return 1
    print('G228 ok: files=%d rows=%d empty=0' % (len(files), rows))
    return 0


if __name__ == '__main__':
    sys.exit(main())
