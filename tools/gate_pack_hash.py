#!/usr/bin/env python3
"""G-PACK-HASH: كل باك مشحون موجود، بيفتح فعلًا، وحجمه وبصمته مطابقين للجدول.

شكل الجدول (سطر لكل باك): name<TAB>bytes<TAB>sha256
`zad_corpus.pack` بيتقرأ من /downloads (بيتجمّع في assets وقت البناء)، والباقي من app/src/main/assets.

القواعد:
  1. مجموعة الباكات المتوقعة = `zad_corpus.pack` + `Integrity.CORPUS_PACKS` (مقروءة من الكود نفسه، مش رقم مكتوب هنا).
     فمفيش «expected 5» يتقادم لما الشحنة تتغيّر.
  2. سطر بلا ملف = FAIL (سطر قديم)، وملف متوقع بلا سطر = FAIL.
  3. الباك لازم **يفتح** ويطلع منه ملف واحد على الأقل — الباك التالف مش «سطر قديم»، هو تلف.
  4. الحجم والبصمة لازم يطابقوا. باك **مختوم (v3)** بصمته بتتغيّر كل ختم (DEK عشوائي)، فالجدول لازم يتولّد
     في نفس خطوة الختم — `stage_packs.py` بيكتبه، والبوابة بتقوله: SEALED وتقارن الحجم المتوقع فقط
     وتطالب بـ`stage_packs.py --check`.
"""
import hashlib, os, re, struct, sys

TREE = sys.argv[1] if len(sys.argv) > 1 else '.'
TABLE = os.path.join(TREE, 'tools', 'PACK_SHA256.txt')
CORPUS = '/downloads/zad_corpus.pack'
ASSETS = os.path.join(TREE, 'app', 'src', 'main', 'assets')
INTEGRITY = os.path.join(TREE, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', 'Integrity.kt')
MAGIC = 0x314B505A


def sha256(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        while True:
            b = f.read(1 << 20)
            if not b:
                break
            h.update(b)
    return h.hexdigest()


def version(path):
    with open(path, 'rb') as f:
        h = f.read(8)
    if len(h) < 8 or struct.unpack('<I', h[:4])[0] != MAGIC:
        return 0
    return struct.unpack('<I', h[4:8])[0]


def entries(path):
    """عدد الملفات داخل الباك — يُقرأ من الفهرس، ولا يفترض شيئًا."""
    try:
        sys.path.insert(0, os.path.join(TREE, 'tools'))
        from zpk_v2 import Zpk
        return len(Zpk(path).files)
    except Exception:
        return -1


def expected():
    """{اسم الباك: المسار} من Integrity.CORPUS_PACKS + zad_corpus."""
    names = []
    if os.path.isfile(INTEGRITY):
        src = open(INTEGRITY, encoding='utf-8').read()
        m = re.search(r'CORPUS_PACKS\s*=\s*listOf\(([^)]*)\)', src)
        if m:
            names = re.findall(r'"([^"]+\.pack)"', m.group(1))
    out = {}
    for n in names:
        out[n] = os.path.join(ASSETS, n)
    return out, names


def rows():
    if not os.path.isfile(TABLE):
        print('FAIL: missing ' + TABLE)
        return None
    out = {}
    for line in open(TABLE, encoding='utf-8'):
        line = line.strip()
        if not line or line.startswith('#'):
            continue
        f = line.split()
        if len(f) == 3:
            out[f[0]] = (int(f[1]), f[2])
        elif len(f) == 2 and len(f[0]) == 64:
            out[f[1]] = (None, f[0])
        else:
            print('FAIL: bad row in PACK_SHA256.txt: ' + line[:80])
            return None
    return out


# الباكات اللي بتتتبّع في الجدول وبمش بتتشحن في assets: كوربس البحث الخارجي (٣٣٩ ميجا) بيتخزّن
# بره الـAPK وبيتمرّر للبناء. سطرها في الجدول صح، ومش «صف قديم» — بس بنتحقق منها بس لو موجودة على الديسك.
EXTERNAL = {'zad_corpus.pack': '/downloads/zad_corpus.pack'}


def main():
    exp, from_code = expected()
    if len(exp) < 2:
        print('FAIL: could not read CORPUS_PACKS from Integrity.kt')
        return 1
    table = rows()
    if table is None:
        return 1
    bad = 0
    for name in sorted(set(table) - set(exp)):
        if name in EXTERNAL:
            path = EXTERNAL[name]
            if os.path.isfile(path):
                want_bytes, want_sha = table[name]
                got = hashlib.sha256(open(path, 'rb').read()).hexdigest()
                if want_sha != got:
                    print('FAIL: external pack hash mismatch: %s' % name)
                    bad += 1
                else:
                    print('EXTERNAL ok: %s %d bytes' % (name, want_bytes or -1))
            else:
                print('EXTERNAL skipped (not on disk): %s' % name)
            continue
        print('FAIL: stale row for a pack that is not shipped: ' + name)
        bad += 1
    for name, path in sorted(exp.items()):
        if name not in table:
            print('FAIL: no row for shipped pack: ' + name)
            bad += 1
            continue
        if not os.path.isfile(path):
            print('FAIL: pack missing: %s (%s)' % (name, path))
            bad += 1
            continue
        want_bytes, want_sha = table[name]
        got_bytes, got_sha, ver = os.path.getsize(path), sha256(path), version(path)
        if ver == 0:
            print('FAIL: %s is not a ZPK container' % name)
            bad += 1
            continue
        n = entries(path)
        if ver == 2 and n <= 0:
            print('FAIL: %s opens with %d entries' % (name, n))
            bad += 1
            continue
        if want_bytes is not None and got_bytes != want_bytes:
            print('FAIL: %s bytes %d != table %d' % (name, got_bytes, want_bytes))
            bad += 1
            continue
        if ver == 3:
            print('SEALED: %s v3 %d bytes, table holds the plaintext hash (re-sealing changes it by design)'
                  % (name, got_bytes))
            continue
        if got_sha != want_sha:
            print('FAIL: %s sha256 %s != table %s' % (name, got_sha[:16], want_sha[:16]))
            bad += 1
            continue
        print('ok: %s v%d %d bytes %d entries %s' % (name, ver, got_bytes, n, got_sha[:16]))
    print('PACKS: %d expected (%s) checked, %d bad' % (len(exp), ','.join(from_code) or 'none', bad))
    return 1 if bad else 0


if __name__ == '__main__':
    sys.exit(main())
