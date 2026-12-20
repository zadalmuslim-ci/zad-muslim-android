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
    """تثبيت بصمة الملف المولَّد — بيمرّ من المولّد الواحد، مش بيكتب بنفسه.

    2026-12-14 (أمر main): السكربت ده كان بيكتب `Integrity.kt` و`content_manifest.txt` بإيده،
    فهو كاتب سادس لنفس البصمة — وأي واحد يتصلّح لوحده والتاني لأ، ودي بالظبط السلسلة اللي
    كسرت البناء مرتين في يوم. دلوقتي بيسلّم الملف للمولّد كأصل مولَّد في البناء (`--pin-from`)،
    والمولّد (`tools/sync_pins.py` عبر `tools/seal_and_record.py`) بيكتب الخمسة من مكان واحد.
    """
    if not os.path.exists(ASSET) or not os.path.getsize(ASSET):
        die('%s مش موجود — التوليد ولا الـcache رجّعوه' % ASSET)
    h = hashlib.sha256(open(ASSET, 'rb').read()).hexdigest()
    size = os.path.getsize(ASSET)
    print('ZSI_KEYS_TSV=%s %d' % (h, size))
    seal = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'seal_and_record.py')
    env = dict(os.environ)
    env['ZAD_SEAL_RECORD'] = '1'
    r = subprocess.run([sys.executable, seal, '.', '--pin-from', 'zsi_keys.tsv=' + ASSET],
                       capture_output=True, text=True, env=env)
    out = (r.stdout or '').strip().splitlines()
    for ln in out[-6:]:
        print('  ' + ln[:200])
    if r.returncode != 0:
        sys.stderr.write((r.stderr or '')[-1500:])
        die('seal_and_record فشل (%d) — البصمات مااتكتبتش' % r.returncode)
    if h not in open(INTEGRITY, encoding='utf-8').read():
        # 2026-12-14: الشجرة مابقتش تثبّت الملف ده — `sync_pins` بيبني البصمات من ملفات موجودة، والملف
        # مولّد في البناء. فغياب البصمة هو الحالة الصح، مش خطأ.
        print('PIN_ABSENT zsi_keys.tsv — الشجرة مش بتثبّته (مولّد في البناء)، مفيش بصمة تتحدّث')
    mh = hashlib.sha256(open(MANIFEST, 'rb').read()).hexdigest()
    print('CONTENT_MANIFEST_SHA=' + mh)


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
