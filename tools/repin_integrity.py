#!/usr/bin/env python3
"""يعيد تثبيت بصمات Integrity.kt للملفات اللي اتغيّرت — الخريطتين مع بعض.

`add_pack_pins.py` بيحدّث `VOL_FILES` لملفات vol، لكن `FILES` بيثبّت نفس الملفات بمسار
`vol/...` كامل. فلو الملف اتغيّر، الخريطة التانية تفضل قديمة وG117 بيفشل.

الاستخدام: python3 tools/repin_integrity.py <tree> <file>...
  <file> = مسار نسبي لجذر assets، مثال: vol/data/oi_lz/arb4001.lzma
"""
import hashlib, os, re, sys

ASSETS = 'app/src/main/assets'
INTEGRITY = 'app/src/main/java/com/zadmuslim/app2/Integrity.kt'

def sha(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()

def main():
    root, names = sys.argv[1], sys.argv[2:]
    ip = os.path.join(root, INTEGRITY)
    src = open(ip, encoding='utf-8').read()
    changed = 0
    for n in names:
        full = os.path.join(root, ASSETS, n)
        h, z = sha(full), os.path.getsize(full)
        keys = [n]
        if n.startswith('vol/'):
            keys.append(n[len('vol/'):])
        for k in keys:
            pat = re.compile(r'("%s" to Pair\(")([0-9a-f]{64})(", )(\d+)L\)' % re.escape(k))
            src, cnt = pat.subn(lambda m: m.group(1) + h + m.group(3) + str(z) + 'L)', src)
            changed += cnt
            if cnt == 0:
                print('تحذير: %s مش مثبّت في Integrity.kt' % k)
    open(ip, 'w', encoding='utf-8').write(src)
    print('سطور اتحدّثت=%d لـ%d ملف' % (changed, len(names)))

if __name__ == '__main__':
    main()
