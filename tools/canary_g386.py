#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Canary G386 — يزرع غلطة في كتاب سليم ويتأكد إن بوابة تسوية الحروف بتحمرّ.

البوابة اللي ما بتحمرّش على غلطة مزروعة مش بوابة. الكاناري بيشتغل على **شجرة مصفّاة لكتاب واحد**
سليم (نسبة ٠٫٩٩–١٫٠١)، لأن الشجرة الكاملة محمرّة فعلًا بالعيب الحقيقي — والكاناري لازم يبدأ أخضر
عشان يثبت إن الأحمر جه من الغلطة اللي زرعها هو.

الخطوات:
  1. اختار كتاب نسبة حروفه ١٫٠٠±٠٫٠١، اعمل مجلد مؤقت بلينكات لمجلداته + books.json مصفّى.
  2. خط الأساس: البوابة لازم تقول ok=True. لو لأ ⇒ الكاناري يفشل بصراحة (مش بيكدب).
  3. اقطع ١٠٪ من حروف متن مجلد واحد وأعد ضغطه ⇒ البوابة لازم تقول ok=False **وتسمّي الكتاب**.
  4. رجّع المجلد الأصلي ⇒ البوابة لازم ترجع ok=True.
  5. صفر مجلدات ⇒ لازم MISSING (exit 2)، مش pass.

  python3 tools/canary_g386.py --root .
"""
import argparse
import json
import lzma
import os
import re
import shutil
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))


def run_gate(root, vol_dir, books_json):
    p = subprocess.run([sys.executable, os.path.join(HERE, 'gate_text_integrity.py'),
                        '--root', root, '--vol-dir', vol_dir, '--books-json', books_json],
                       capture_output=True, text=True)
    return p.returncode, p.stdout + p.stderr


def pick_clean(root, vol_dir, books_json):
    tsv = tempfile.mktemp(suffix='.tsv')
    subprocess.run([sys.executable, os.path.join(HERE, 'gate_text_integrity.py'), '--root', root,
                    '--vol-dir', vol_dir, '--books-json', books_json, '--tsv', tsv],
                   capture_output=True, text=True)
    best = None
    for ln in open(tsv, encoding='utf-8').read().splitlines()[1:]:
        q = ln.split('\t')
        if len(q) >= 7 and not q[6].startswith(('NO_SOURCE', 'PARTIAL_SOURCE', 'BIB_GUARD')):
            r = float(q[6].split('+')[0])
            if 0.99 <= r <= 1.01 and q[2] == '1':   # كتاب مجلد واحد: الزرع بيصيب المجلد الوحيد
                d = abs(r - 1.0)
                if best is None or d < best[0]:
                    best = (d, q[0], int(q[2]), r)
    os.unlink(tsv)
    return best


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    a = ap.parse_args()
    root = os.path.abspath(a.root)
    vol_dir = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')  # root مطلق ⇒ لينك سليم
    books_json = os.path.join(root, 'app/src/main/assets/oi_books.json')
    fails = 0

    # ٥) MISSING على صفر مجلدات
    empty = tempfile.mkdtemp()
    rc, out = run_gate(root, empty, books_json)
    ok = (rc == 2 and 'MISSING' in out)
    print('%s | صفر مجلد ⇒ MISSING و exit=2 (طلع exit=%d)' % ('PASS' if ok else 'FAIL', rc))
    fails += 0 if ok else 1
    shutil.rmtree(empty, ignore_errors=True)

    pick = pick_clean(root, vol_dir, books_json)
    if not pick:
        print('FAIL | مفيش كتاب سليم (٠٫٩٩–١٫٠١) لبناء كاناري عليه')
        return 1
    _d, key, nvols, ratio = pick
    print('الكتاب المختار: %s (%d مجلد · نسبة %.4f)' % (key, nvols, ratio))

    tmp = tempfile.mkdtemp()
    tvol = os.path.join(tmp, 'vols')
    os.makedirs(tvol)
    vols = [v for v in sorted(os.listdir(vol_dir)) if v.endswith('.lzma') and '_idx' not in v
            and re.sub(r'\d+$', '', v[:-5]) == key]
    for v in vols:
        os.symlink(os.path.join(vol_dir, v), os.path.join(tvol, v))
    books = json.load(open(books_json, encoding='utf-8'))
    sub = {'books': [b for b in books['books'] if b['key'] == key]}
    tbooks = os.path.join(tmp, 'books.json')
    json.dump(sub, open(tbooks, 'w', encoding='utf-8'), ensure_ascii=False)

    rc, out = run_gate(root, tvol, tbooks)
    ok = (rc == 0 and 'ok=True' in out)
    print('%s | خط الأساس أخضر قبل الزرع (exit=%d)' % ('PASS' if ok else 'FAIL', rc))
    if not ok:
        print(out)
        fails += 1

    # ٣) اقطع ١٠٪ من المتن
    target = vols[0]
    src = os.path.join(vol_dir, target)
    raw = lzma.decompress(open(src, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
    head = raw[:m.end()]
    arr = json.loads(raw[m.end():].rstrip().rstrip(';'))
    cut = 0
    total = sum(len(t or '') + len(b or '') for t, b in arr)
    target_cut = max(2000, int(total * 0.04))   # ٤٪ من حروف المجلد ⇒ ينزل تحت ٠٫٩٨
    remaining = target_cut
    for it in arr:
        if remaining <= 0:
            break
        for idx in (1, 0):            # المتن الأول، وبعده العنوان — كتب كتير نصها في العنوان
            b = it[idx] or ''
            if not b:
                continue
            take = min(len(b), remaining)
            it[idx] = b[:len(b) - take]
            cut += take
            remaining -= take
            if remaining <= 0:
                break
    blob = (head + json.dumps(arr, ensure_ascii=False) + ';').encode('utf-8')
    planted = os.path.join(tmp, 'planted.lzma')
    open(planted, 'wb').write(lzma.compress(blob, format=lzma.FORMAT_ALONE,
                                            filters=[{'id': lzma.FILTER_LZMA1, 'preset': 6, 'dict_size': 1 << 23}]))
    os.unlink(os.path.join(tvol, target))
    shutil.copy(planted, os.path.join(tvol, target))

    rc, out = run_gate(root, tvol, tbooks)
    ok = (rc == 1 and 'ok=False' in out and key in out and 'نقص' in out)
    print('%s | الغلطة المزروعة (قطع %d حرف) ⇒ ok=False والكتاب مسمّى (exit=%d)'
          % ('PASS' if ok else 'FAIL', cut, rc))
    if not ok:
        print(out)
    fails += 0 if ok else 1

    os.unlink(os.path.join(tvol, target))
    os.symlink(src, os.path.join(tvol, target))
    rc, out = run_gate(root, tvol, tbooks)
    ok = (rc == 0 and 'ok=True' in out)
    print('%s | بعد الرجوع العدادات رجعت زي ما كانت (exit=%d)' % ('PASS' if ok else 'FAIL', rc))
    fails += 0 if ok else 1

    shutil.rmtree(tmp, ignore_errors=True)
    print('%d/4 PASS' % (4 - fails))
    return 0 if fails == 0 else 1


if __name__ == '__main__':
    sys.exit(main())
