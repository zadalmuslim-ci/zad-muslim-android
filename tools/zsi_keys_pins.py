#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بصمة `zsi_keys.tsv` — الملف مولّد في كل بناء، ومش بيتشحن في الشجرة.

**المشكلة اللي بتحلها (مقاسة):** المولّد كتب `app/src/main/assets/zsi_keys.tsv` بـ**28,834 بايت**
في رن `49213798900` (سطر 461 من اللوج)، والبصمة المثبتة في `Integrity.kt` وفي `content_manifest.txt`
كانت لسه على **19,834 / 68d7a91b**. يعني الـAPK بيشحن جدول بصمته مش مطابقة ليه، والتطبيق بيعلن
«ملف بيانات» غلط من أول إقلاع. ونفس العيب في `keys.bin`: اللي بيغيّر الملف لازم يثبّت بصمته.

**ثلاثة أوضاع، وكل الـworkflows بتنادي السكربت ده بدل ما تكرّر الكود:**

    python3 tools/zsi_keys_pins.py --gate      # بعد checkout: يفشل لو الملف في الشجرة (مولّد، مش مشحون)
    python3 tools/zsi_keys_pins.py --generate  # يولّده (zsi_openable) ثم يثبّت بصمته
    python3 tools/zsi_keys_pins.py --repin     # يثبّت بصمة ملف موجود (بعد cache أو توليد)

`--repin` بيمشي على التلاتة بالترتيب: بصمة الملف في `Integrity.kt`، سطره في `content_manifest.txt`،
وبصمة المانيفست نفسه في `Integrity.kt` (المانيفست يتبع الملف، وبصمته تتبع المانيفست).
على شجرة متماسكة `--repin` = no-op و`git diff` فاضي.
"""
import argparse
import hashlib
import os
import re
import subprocess
import sys

ASSET = 'app/src/main/assets/zsi_keys.tsv'
INTEGRITY = 'app/src/main/java/com/zadmuslim/app2/Integrity.kt'
MANIFEST = 'app/src/main/assets/content_manifest.txt'


def die(msg):
    print('::error::' + msg)
    sys.exit(1)


def gate():
    if os.path.exists(ASSET):
        die('%s موجود في الشجرة — مولّد بـtools/zsi_openable.py وبيتولّد في البناء، ومش بيتشحن. '
            'شيله: git rm %s' % (ASSET, ASSET))
    print('ZSI_KEYS_NOT_COMMITTED=OK')


def generate():
    if not os.path.exists('tools/zsi_openable.py'):
        die('tools/zsi_openable.py مش موجود — مفيش مولّد')
    r = subprocess.run([sys.executable, 'tools/zsi_openable.py', '--tree', '.', '--out', ASSET],
                       capture_output=True, text=True)
    sys.stdout.write(r.stdout)
    sys.stderr.write(r.stderr)
    if r.returncode != 0:
        die('توليد zsi_keys.tsv فشل (exit %d)' % r.returncode)
    if not os.path.getsize(ASSET):
        die('zsi_keys.tsv اتولّد فاضي')


def repin():
    if not os.path.exists(ASSET) or not os.path.getsize(ASSET):
        die('%s مش موجود — التوليد ولا الـcache رجّعوه' % ASSET)
    h = hashlib.sha256(open(ASSET, 'rb').read()).hexdigest()
    size = os.path.getsize(ASSET)
    print('ZSI_KEYS_TSV=%s %d' % (h, size))

    t = open(INTEGRITY, encoding='utf-8').read()
    new, n = re.subn(r'"zsi_keys\.tsv" to Pair\("[0-9a-f]{64}", \d+L\)',
                     '"zsi_keys.tsv" to Pair("%s", %dL)' % (h, size), t)
    if n == 0:
        # 2026-12-14: الشجرة مابقتش تثبّت الملف ده — `sync_pins` بيبني البصمات من ملفات موجودة، والملف
        # مولّد في البناء. فغياب البصمة هو الحالة الصح، مش خطأ. لو رجعت البصمة يومًا، الاتنين فوق بيحدّثوها.
        print('PIN_ABSENT zsi_keys.tsv — الشجرة مش بتثبّته (مولّد في البناء)، مفيش بصمة تتحدّث')
        print('ZSI_KEYS_TSV=%s %d' % (h, size))
        return
    if n != 1:
        die('بصمة zsi_keys.tsv مكرّرة في Integrity.kt (%d)' % n)

    mt = open(MANIFEST, encoding='utf-8').read()
    mt2, mn = re.subn(r'(?m)^[0-9a-f]{64}([ \t]+\*?(?:data/)?zsi_keys\.tsv[ \t]*)$', h + r'\1', mt)
    if mn == 0:
        print('MANIFEST_LINE_ABSENT zsi_keys.tsv — المانيفست مش بيسطّره، مفيش سطر يتحدّث')
        return
    if mn != 1:
        die('سطر zsi_keys.tsv مكرّر في content_manifest.txt (%d)' % mn)
    if mt2 != mt:
        open(MANIFEST, 'w', encoding='utf-8').write(mt2)

    mb = mt2.encode('utf-8')
    mh = hashlib.sha256(mb).hexdigest()
    new2, n2 = re.subn(r'"content_manifest\.txt" to Pair\("[0-9a-f]{64}", \d+L\)',
                       '"content_manifest.txt" to Pair("%s", %dL)' % (mh, len(mb)), new)
    if n2 != 1:
        die('بصمة content_manifest.txt مش موجودة في Integrity.kt (%d)' % n2)
    if new2 != t:
        open(INTEGRITY, 'w', encoding='utf-8').write(new2)

    print('repinned zsi_keys.tsv -> %s %d' % (h, size))
    print('repinned content_manifest -> %s %d' % (mh, len(mb)))

    # الحارس: البصمة في dex لازم تساوي الملف المشحون، وإلا الرن يفشل هنا مش عند المستخدم.
    if h not in open(INTEGRITY, encoding='utf-8').read():
        die('بصمة zsi_keys.tsv ما وصلتش لـIntegrity.kt')
    mh_now = hashlib.sha256(open(MANIFEST, 'rb').read()).hexdigest()
    if mh_now not in open(INTEGRITY, encoding='utf-8').read():
        die('بصمة content_manifest ما تبعتش الـre-pin — الـAPK هيعلن ملف بيانات غلط')
    print('CONTENT_MANIFEST_SHA=' + mh_now)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--gate', action='store_true')
    ap.add_argument('--generate', action='store_true')
    ap.add_argument('--repin', action='store_true')
    a = ap.parse_args()
    if not (a.gate or a.generate or a.repin):
        ap.error('حدّد --gate أو --generate أو --repin')
    if a.gate:
        gate()
    if a.generate:
        generate()
        repin()
    if a.repin:
        repin()
    return 0


if __name__ == '__main__':
    sys.exit(main())
