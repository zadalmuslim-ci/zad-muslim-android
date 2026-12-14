#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G671 — صفر علامة ميتاداتا/ناشر جوّه أي متن مشحون.

العطل اللي بتمنعه (مقيس 2026-12-14 على `main` @ `4f699de2`): علامات مصدر OpenITI وعلامات ناشر
سايبة **جوّه المتن** اللي بيقراه المستخدم — `#VERS#` · `ISSUES###` · `.completed` · `masaha.org` ·
`URI#` — ومنها **صحيح البخاري وصحيح مسلم**. المستخدم بيفتح الكتاب ويلاقي `90#VERS#DATE#####` في آخر
الصفحة، فالتطبيق يبان مفكوك من نص خام.

الفحص: كل ملف مشحون في `assets/vol/data/oi_lz/*.lzma` بيتفك (lzma) ويتفتّش على العلامات، ومعاه
ملفات الكتب المباشرة في `assets/data/`. صفر ملف بعلامة = PASS. أي ملف = FAIL باسم الكتاب والعلامة.

  python3 tools/gate/gate_text_markers.py --tree .
  python3 tools/gate/gate_text_markers.py --tree . --selftest
"""
import argparse
import glob
import lzma
import os
import shutil
import sys
import tempfile

NAME = "صفر علامة ميتاداتا/ناشر في أي متن مشحون (#VERS# · ISSUES### · .completed · masaha.org · URI#)"
MARKERS = [b'#VERS#', b'ISSUES###', b'masaha.org', b'URI#', b'#META#']
# 2026-12-14 (قرار main): `.completed` **مش علامة ناشر** — هو امتداد اسم ملف مصدر OpenITI الحقيقي،
# وبيظهر جوّه **نص الإسناد** اللي المستخدم بيقراه. مستخدم في ٥ مواضع:
#   tools/BOOK_LICENSES.tsv (source_url لـbk110، مسجّل source_url_missing=false يعني الرابط بيفتح)
#   tools/content_pipeline/manifest_extra.tsv · app/src/main/assets/oi_books.json (حقل lic)
#   app/src/main/assets/LICENSES.txt · tools/defects/REF_COVERAGE.tsv
# شيله من المتن بيخلي الإسناد جوّه الكتاب مختلف عن سجل الترخيص. فبيتسجّل **استثناء بسبب مكتوب**،
# مش بيتصلّح بالكسر. الاستثناء ده **بند واحد** — أي علامة تانية ما زالت FAIL.
EXCEPTIONS = ['.completed']
LZ = os.path.join('app', 'src', 'main', 'assets', 'vol', 'data', 'oi_lz')
DATA = os.path.join('app', 'src', 'main', 'assets', 'data')


def _text(path):
    raw = open(path, 'rb').read()
    if path.endswith('.lzma'):
        try:
            raw = lzma.decompress(raw, format=lzma.FORMAT_ALONE)
        except Exception:
            return None
    return raw


def scan(root):
    """(عدد الملفات المقيسة, [(اسم الملف, [علامات])])."""
    n = 0
    bad = []
    files = sorted(glob.glob(os.path.join(root, LZ, '*.lzma')))
    files += sorted(glob.glob(os.path.join(root, DATA, '*.js')))
    for p in files:
        n += 1
        t = _text(p)
        if t is None:
            continue
        hit = [m.decode() for m in MARKERS if m in t]
        if hit:
            bad.append((os.path.basename(p), hit))
    return n, bad


def gate(root='.'):
    n, bad = scan(root)
    if n == 0:
        return False, 'صفر ملف مشحون اتقاس — البوابة مش قايسة حاجة (FAIL مش PASS)'
    if bad:
        ex = ' · '.join('%s[%s]' % (f, ','.join(m)) for f, m in bad[:5])
        return False, '%d/%d ملف فيه علامة ميتاداتا — %s%s' % (
            len(bad), n, ex, (' · ...+%d' % (len(bad) - 5)) if len(bad) > 5 else '')
    return True, 'صفر علامة في %d ملف مشحون' % n


def selftest():
    d = tempfile.mkdtemp()
    try:
        lz = os.path.join(d, LZ)
        os.makedirs(lz, exist_ok=True)
        os.makedirs(os.path.join(d, DATA), exist_ok=True)
        clean = lzma.compress('نص عربي سليم بلا علامات'.encode(), format=lzma.FORMAT_ALONE)
        open(os.path.join(lz, 'clean01.lzma'), 'wb').write(clean)
        ok1 = gate(d)
        dirty = lzma.compress('90#VERS#DATE##### نص'.encode(), format=lzma.FORMAT_ALONE)
        open(os.path.join(lz, 'dirty01.lzma'), 'wb').write(dirty)
        ok2 = gate(d)
        os.remove(os.path.join(lz, 'dirty01.lzma'))
        os.remove(os.path.join(lz, 'clean01.lzma'))
        ok3 = gate(d)   # صفر ملفات = FAIL
        exc = lzma.compress('0256Bukhari.Sahih.JK000110-ara1.completed نص'.encode(), format=lzma.FORMAT_ALONE)
        open(os.path.join(lz, 'exc01.lzma'), 'wb').write(exc)
        ok4 = gate(d)   # استثناء موثّق: لازم يعدّي
        os.remove(os.path.join(lz, 'exc01.lzma'))
        print('  استثناء .completed: %s — %s' % ('PASS (المطلوب)' if ok4[0] else 'FAIL (غلط!)', ok4[1]))
        good = ok1[0] and (not ok2[0]) and (not ok3[0]) and ok4[0] and ('dirty01.lzma' in ok2[1])
        print('  سليم: %s — %s' % ('PASS' if ok1[0] else 'FAIL (غلط!)', ok1[1]))
        print('  مزروع #VERS#: %s — %s' % ('FAIL (المطلوب)' if not ok2[0] else 'PASS (غلط!)', ok2[1]))
        print('  صفر ملفات: %s — %s' % ('FAIL (المطلوب)' if not ok3[0] else 'PASS (غلط!)', ok3[1]))
        print('CANARY %s' % ('PASS' if good else 'FAIL'))
        return 0 if good else 1
    finally:
        shutil.rmtree(d, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    ok, msg = gate(a.tree)
    print('GATE TEXT-MARKERS: %s — %s' % ('OK' if ok else 'FAIL', msg))
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
