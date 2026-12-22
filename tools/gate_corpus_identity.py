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
import hashlib
import os
import sys
import tempfile
import zipfile

LOOSE = 'assets/vol/data/oi_lz/'
TREE = 'app/src/main/assets/vol/data/oi_lz'
DEF_FILES = 1006
DEF_BYTES = 298461154
DEF_IDENTITY = '9d2ccd901c5e0079069fd437c77a05ce1afc0a9c665c3e98a697badaa8cba05c'
# 2026-12-22 (عيب مقيس في الرن 50933923699): كان `dirname` تلات مرات — يعني اللوك بيتقرا من
# **أب** الريبو (`/corpus.lock`) مش من جذره. الملف مش موجود ⇒ from_lock() بترجّع None ⇒ البوابة
# تنزل بصمت على الثوابت المكتوبة بالإيد (DEF_IDENTITY) — يعني كانت بتقيس ثابت قديم مش اللوك
# اللي الخطوة ١٩ كتبته في نفس الرن. مسار الجذر = `dirname` مرتين من tools/.
LOCK = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'corpus.lock')


def from_lock():
    """يقرا tree.files/tree.bytes/tree.identity من corpus.lock — المصدر الواحد (DEC-2069)."""
    d = {}
    try:
        with open(LOCK, encoding='utf-8') as fh:
            for line in fh:
                line = line.strip()
                if '=' in line and not line.startswith('#'):
                    k, v = line.split('=', 1)
                    d[k.strip()] = v.strip()
    except OSError:
        return None
    try:
        return int(d['tree.files']), int(d['tree.bytes']), d['tree.identity']
    except (KeyError, ValueError):
        return None


def expected():
    """الهوية المتوقّعة — من corpus.lock بس. مفيش لوك ⇒ None (NOT_MEASURED) مش ثابت مكتوب بالإيد.

    2026-12-22 (عيب مقيس في الرن 50933923699): الدالة كانت بتنزل بصمت على DEF_* لما اللوك ما يتقريش،
    فالبوابة كانت بتقارن الشجرة بثابت قديم وتقول إن الـworkflow فيه رقم — وهو مش فيه رقم أصلًا.
    النزول الصامت على ثابت = بوابة بتقيس نفسها. دلوقتي: مفيش لوك ⇒ NOT_MEASURED بالاسم.
    """
    lk = from_lock()
    if lk:
        return lk
    if os.environ.get('EXPECTED_CORPUS_FILES') or os.environ.get('EXPECTED_CORPUS_IDENTITY'):
        f = int(os.environ.get('EXPECTED_CORPUS_FILES', DEF_FILES))
        b = int(os.environ.get('EXPECTED_CORPUS_BYTES', DEF_BYTES))
        i = os.environ.get('EXPECTED_CORPUS_IDENTITY', DEF_IDENTITY).strip()
        return f, b, i
    return None


def identity(rows):
    """sha256 على قايمة مرتّبة (اسم · حجم · sha256) — بتمسك تبديل محتوى بنفس الحجم."""
    payload = ''.join('%s\t%d\t%s\n' % r for r in sorted(rows)).encode('utf-8')
    return hashlib.sha256(payload).hexdigest()


def measure_tree(root):
    d = os.path.join(root, TREE)
    if not os.path.isdir(d):
        return None
    rows = []
    for name in sorted(os.listdir(d)):
        if not name.endswith('.lzma'):
            continue
        fp = os.path.join(d, name)
        h = hashlib.sha256()
        with open(fp, 'rb') as f:
            for chunk in iter(lambda: f.read(1 << 20), b''):
                h.update(chunk)
        rows.append((name, os.path.getsize(fp), h.hexdigest()))
    return len(rows), sum(r[1] for r in rows), identity(rows)


def measure_apk(path):
    with zipfile.ZipFile(path) as z:
        rows = [(i.filename.rsplit('/', 1)[1], i.file_size,
                 hashlib.sha256(z.read(i.filename)).hexdigest())
                for i in z.infolist()
                if i.filename.startswith(LOOSE) and i.filename.endswith('.lzma')]
    return len(rows), sum(r[1] for r in rows), identity(rows)


def verdict(got, want):
    if got is None:
        return 'NOT_MEASURED'
    return 'PASS' if got == want else 'FAIL'


def canary():
    ok = True
    want = (3, 30, identity([('x0.lzma', 10, hashlib.sha256(b'x'*10).hexdigest()), ('x1.lzma', 10, hashlib.sha256(b'x'*10).hexdigest()), ('x2.lzma', 10, hashlib.sha256(b'x'*10).hexdigest())]))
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
        # DEFECT-SAMESIZE: بايت واحد اتغيّر بنفس الحجم — لازم FAIL (الحجم لوحده مش بيمسكها)
        open(os.path.join(oi, 'x2.lzma'), 'wb').write(b'y' * 10)
        samesize = measure_tree(d) != want
        print(('PASS' if samesize else 'FAIL'), 'CANARY DEFECT-SAMESIZE — بايت اتغيّر بنفس الحجم ⇒ FAIL')
        ok &= samesize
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
    if want is None:
        print('NOT_MEASURED — مفيش corpus.lock عند %s (مفيش هوية تتقارن؛ الثوابت المكتوبة بالإيد اتشالت)' % LOCK)
        return 2
    apk = None
    if '--apk' in sys.argv:
        apk = sys.argv[sys.argv.index('--apk') + 1]
    got = measure_apk(apk) if apk else measure_tree(root)
    v = verdict(got, want)
    if v == 'NOT_MEASURED':
        print('NOT_MEASURED — مجلد الكوربس مش موجود تحت %s' % os.path.join(root, TREE))
        return 2
    print('CORPUS_IDENTITY lock=%d/%d/%s got=%s — %s'
          % (want[0], want[1], want[2][:12], '%d/%d/%s' % (got[0], got[1], got[2][:12]) if got else '-', v))
    if v == 'FAIL':
        print('::error::هوية الكوربس اتغيّرت — corpus.lock: %d ملف / %d بايت / %s · الشجرة: %d / %d / %s'
              % (want[0], want[1], want[2], got[0], got[1], got[2]))
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
