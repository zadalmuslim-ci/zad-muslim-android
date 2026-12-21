#!/usr/bin/env python3
"""إعادة توليد LICENSES.txt من الشجرة نفسها لازم تطلع نفس البصمة بالظبط.

السبب: `build_licenses.py` كان بيقرا من `/downloads/...` — ملفات مش موجودة في الشجرة،
يعني إعادة التوليد كانت مكسورة بصمت. التست ده بيثبت إن السكربت بيشتغل من الشجرة وحدها
وإن مخرجاته قابلة للتكرار: نفس المدخلات ⇒ نفس الـsha.

يشتغل من غير ما يلمس الشجرة: بينسخ المدخلات في مجلد مؤقت ويشغّل السكربت هناك.
"""
import hashlib, os, shutil, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OUT_REL = 'app/src/main/assets/LICENSES.txt'
INS = ['app/src/main/assets/oi_books.json', 'tools/LICENSES_BASE.txt', 'tools/library_editions.csv']


def sha(p):
    return hashlib.sha256(open(p, 'rb').read()).hexdigest()


def main():
    want = sha(os.path.join(ROOT, OUT_REL))
    tmp = tempfile.mkdtemp(prefix='licrepro-')
    try:
        for rel in INS:
            src = os.path.join(ROOT, rel)
            if not os.path.exists(src):
                continue
            dst = os.path.join(tmp, rel)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            shutil.copy2(src, dst)
        r = subprocess.run([sys.executable, os.path.join(HERE, 'build_licenses.py')],
                           cwd=tmp, capture_output=True, text=True)
        if r.returncode != 0:
            print('REPRO FAIL — السكربت فشل من الشجرة:\n' + (r.stderr or r.stdout)[-800:])
            return 1
        got = sha(os.path.join(tmp, OUT_REL))
        if got != want:
            print('REPRO FAIL — بصمة مختلفة\n  المتوقع %s\n  الناتج   %s' % (want, got))
            return 1
        print('REPRO PASS — نفس البصمة %s' % want)
        return 0
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


if __name__ == '__main__':
    sys.exit(main())
