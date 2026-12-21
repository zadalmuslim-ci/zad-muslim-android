#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_corpus_identity.py — هوية الكوربس مقابل **ثابت بره الشجرة**، مش مقابل بصمة ولّدتها الشجرة.

ليه (٢١ ديسمبر ٢٠٢٦، main): لو CI ولّد البصمات بـ`sync_pins.py` وبعدين فحص إن البصمة مطابقة للشجرة،
الفحص ده بيقيس نفسه — هينجح دايمًا ولو الشجرة اتغيّرت. فالهوية هنا رقمين مكتوبين في الـworkflow نفسه
(`EXPECTED_CORPUS_FILES` · `EXPECTED_CORPUS_BYTES`) والبوابة بتقارن بيهم. أي تغيير في الكوربس
بيخلي الرن يحمرّ لحد ما حد يغيّر الرقم بقرار — مش بتغيّر نفسها.

  python3 tools/gate_corpus_identity.py                       # الشجرة
  python3 tools/gate_corpus_identity.py --apk PATH            # جوّه الـAPK
  python3 tools/gate_corpus_identity.py --canary              # CLEAN · DEFECT · NOISE

rc: 0 = PASS · 1 = FAIL · 2 = NOT_MEASURED
"""
import os
import sys
import tempfile
import zipfile

LOOSE = 'assets/vol/data/oi_lz/'
TREE = 'app/src/main/assets/vol/data/oi_lz'
DEF_FILES = 1028
DEF_BYTES = 304770112


def expected():
    f = int(os.environ.get('EXPECTED_CORPUS_FILES', DEF_FILES))
    b = int(os.environ.get('EXPECTED_CORPUS_BYTES', DEF_BYTES))
    return f, b


def measure_tree(root):
    d = os.path.join(root, TREE)
    if not os.path.isdir(d):
        return None
    n = s = 0
    for name in os.listdir(d):
        if not name.endswith('.lzma'):
            continue
        n += 1
        s += os.path.getsize(os.path.join(d, name))
    return n, s


def measure_apk(path):
    with zipfile.ZipFile(path) as z:
        infos = [i for i in z.infolist() if i.filename.startswith(LOOSE)]
    return len(infos), sum(i.file_size for i in infos)


def verdict(got, want):
    if got is None:
        return 'NOT_MEASURED'
    return 'PASS' if got == want else 'FAIL'


def canary():
    ok = True
    want = (3, 30)
    with tempfile.TemporaryDirectory() as d:
        oi = os.path.join(d, TREE)
        os.makedirs(oi)
        # CLEAN: ٣ ملفات / ٣٠ بايت
        for i, n in enumerate((10, 10, 10)):
            open(os.path.join(oi, 'x%d.lzma' % i), 'wb').write(b'x' * n)
        clean = measure_tree(d) == want
        print(('PASS' if clean else 'FAIL'), 'CANARY CLEAN — شجرة مطابقة للثابت ⇒ PASS')
        ok &= clean
        # DEFECT: بايت واحد زيادة
        open(os.path.join(oi, 'x2.lzma'), 'wb').write(b'x' * 11)
        defect = measure_tree(d) != want
        print(('PASS' if defect else 'FAIL'), 'CANARY DEFECT — بايت زيادة ⇒ FAIL')
        ok &= defect
        # NOISE: ملف بره oi_lz اتضاف — لازم يفضل PASS
        open(os.path.join(oi, 'x2.lzma'), 'wb').write(b'x' * 10)
        os.makedirs(os.path.join(d, 'app/src/main/assets/other'))
        open(os.path.join(d, 'app/src/main/assets/other/noise.txt'), 'w').write('n' * 500)
        noise = measure_tree(d) == want
        print(('PASS' if noise else 'FAIL'), 'CANARY NOISE — ملف بره oi_lz ⇒ لسه PASS')
        ok &= noise
    return ok


def main():
    root = '.'
    for i, a in enumerate(sys.argv[1:]):
        if a == '--root' and i + 2 <= len(sys.argv) - 1:
            root = sys.argv[i + 2]
    if '--canary' in sys.argv:
        return 0 if canary() else 1
    want = expected()
    apk = None
    if '--apk' in sys.argv:
        apk = sys.argv[sys.argv.index('--apk') + 1]
    got = measure_apk(apk) if apk else measure_tree(root)
    v = verdict(got, want)
    if v == 'NOT_MEASURED':
        print('NOT_MEASURED — مجلد الكوربس مش موجود تحت %s' % os.path.join(root, TREE))
        return 2
    print('CORPUS_IDENTITY want=%d/%d got=%s — %s' % (want[0], want[1], '%d/%d' % got if got else '-', v))
    if v == 'FAIL':
        print('::error::هوية الكوربس اتغيّرت — الثابت في الـworkflow: %d ملف / %d بايت · الشجرة: %d / %d'
              % (want[0], want[1], got[0], got[1]))
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
