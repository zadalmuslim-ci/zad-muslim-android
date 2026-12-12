#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة «الفهرس جوّه الـAPK» — تفشل البناء لو المستخدم هيفتح البحث ويلاقيه مكسور.

بتفتح الـAPK نفسه (مش الشجرة)، تدوّر على `assets/oi_search.idx.gz`، تفكّه، وتقرا رأس الفهرس:
MAGIC `ZSI1` · نسخة ١ · عدد الأقسام · عدد المصطلحات. أي واحدة غلط ⇒ exit 1.

السبب: ٢٠٢٦-١٢-١٢ اتشحن APK فيه الشاشة بتقول «الفهرس لسه ما اتبناش» و«ملف البيانات مش مقروء»،
لأن الأصل مش في الـAPK خالص. الفحص على الشجرة مش كفاية — مكان الضياع هو التغليف.
"""
import argparse, gzip, hashlib, io, struct, sys, zipfile

MAGIC = 0x5A534931  # "ZSI1"
ENTRY = 'assets/oi_search.idx.gz'
MIN_RAW = 1 << 20        # ١ ميجا على الأقل مفكوك
MIN_DOCS = 100_000
MIN_TERMS = 10_000


def die(msg):
    print('::error::' + msg)
    print('SEARCH-INDEX-IN-APK: FAIL — ' + msg)
    sys.exit(1)


def check(gz_bytes, where):
    if len(gz_bytes) < 1024:
        die('%s: الأصل %d بايت بس' % (where, len(gz_bytes)))
    try:
        raw = gzip.decompress(gz_bytes)
    except Exception as e:
        die('%s: فك الضغط فشل (%s)' % (where, e.__class__.__name__))
    if len(raw) < MIN_RAW:
        die('%s: المفكوك %d بايت، أقل من %d' % (where, len(raw), MIN_RAW))
    magic, ver, docs, terms = struct.unpack('>iiii', raw[:16])
    if magic != MAGIC:
        die('%s: الرأس مش ZSI1 (طلع 0x%08X)' % (where, magic & 0xFFFFFFFF))
    if ver != 1:
        die('%s: نسخة الفهرس %d مش 1' % (where, ver))
    if docs < MIN_DOCS:
        die('%s: أقسام %d، أقل من %d' % (where, docs, MIN_DOCS))
    if terms < MIN_TERMS:
        die('%s: مصطلحات %d، أقل من %d' % (where, terms, MIN_TERMS))
    print('SEARCH-INDEX-IN-APK: OK — %s · gz=%d · raw=%d · docs=%d · terms=%d · md5(gz)=%s · md5(raw)=%s'
          % (where, len(gz_bytes), len(raw), docs, terms,
             hashlib.md5(gz_bytes).hexdigest(), hashlib.md5(raw).hexdigest()))
    return docs, terms


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--apk', help='ملف الـAPK النهائي')
    ap.add_argument('--assets', help='مجلد الأصول (فحص قبل التجميع)')
    a = ap.parse_args()
    if a.apk:
        try:
            z = zipfile.ZipFile(a.apk)
        except Exception as e:
            die('مش قادر أفتح الـAPK: %s' % e)
        names = z.namelist()
        hit = [n for n in names if n == ENTRY or n.endswith('/oi_search.idx.gz')]
        if not hit:
            near = [n for n in names if 'oi_search' in n][:3]
            die('%s مش جوّه الـAPK (قريب: %s)' % (ENTRY, near or 'مفيش'))
        check(z.read(hit[0]), hit[0])
        return
    if a.assets:
        p = a.assets.rstrip('/') + '/oi_search.idx.gz'
        try:
            b = open(p, 'rb').read()
        except Exception as e:
            die('%s مش موجود (%s)' % (p, e.__class__.__name__))
        check(b, p)
        return
    die('لازم --apk أو --assets')


if __name__ == '__main__':
    main()
