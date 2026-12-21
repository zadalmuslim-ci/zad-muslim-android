#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة: صفر أثر OpenITI في أي عنوان معروض.

  python3 gate_title_tokens.py --dir /tmp/parts3 [--canary]

كود الخروج: ٠ = صفر أثر (والكاناري مسك) · ١ = فيه أثر أو صفر عنوان مقيس أو كاناري فوّت.

2026-12-21: الكاناري القديم كان بيزوّد صفًا مزيّفًا في قايمة الأخطاء بإيده (`bad.append((CANARY, …))`)
ويحمرّ — يعني كان بيثبت إن السكربت بيعرف يطبع FAIL، مش إنه بيمسك أثرًا حقيقيًا. وبقى كمان
«صفر عنوان مقيس» FAIL: مجلد ما اتقراش مش نجاح.
"""
import argparse
import glob
import json
import lzma
import os
import re
import shutil
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
RESIDUE = re.compile(r'(PageV\d+P\d+|ms\d{2,}|\bAUT\b|\bAUTO\b|\bCHECK\b|NOTMATCH|PARATEXT|EDITOR|#META#|\$\s*\d+\s*-)')


def titles(path):
    """عناوين الجزء. ملف مش بالشكل المتوقع (بلا DB.oi[...] أو مش JSON) بيرجع None ويتعدّ
    في SKIPPED — البوابة ما ترميش استثناء على ملف تاني الشكل (استثناء = FAIL، مش انهيار)."""
    try:
        d = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    except Exception:
        return None
    m = re.search(r'DB\.oi\["[^"]+"\]=', d)
    if not m:
        return None
    try:
        i = d.index('[', m.end())
        return [t for t, b in json.JSONDecoder().raw_decode(d[i:])[0]]
    except Exception:
        return None


def verdict(dirpath):
    """(ok, msg) — الدالة اللي الكاناري بيقيسها."""
    files = sorted(glob.glob(os.path.join(dirpath, '**', '*.lzma'), recursive=True))
    if not files:
        return False, 'FAIL — صفر ملفات في %s' % dirpath
    n = 0
    bad = []
    skipped = 0
    for f in files:
        ts = titles(f)
        if ts is None:
            skipped += 1
            continue
        for t in ts:
            n += 1
            if RESIDUE.search(t or ''):
                bad.append((os.path.basename(f), (t or '')[:40]))
    msg = 'ملفات=%d\tعناوين=%d\tأثر=%d\tتخطّي_شكل=%d\t%s' % (
        len(files), n, len(bad), skipped, 'PASS' if (not bad and n) else 'FAIL')
    if n == 0:
        return False, msg + ' (صفر عنوان مقيس = مش نجاح)'
    return (not bad), msg


def canary():
    from canary_harness import run
    base = tempfile.mkdtemp(prefix='title-tokens-canary-')

    def mk(name, rows, raw=None):
        d = os.path.join(base, name)
        os.makedirs(d)
        if raw is not None:
            open(os.path.join(d, 'x.lzma'), 'wb').write(
                lzma.compress(raw.encode('utf-8'), format=lzma.FORMAT_ALONE))
        elif rows is not None:
            txt = 'DB.oi["k01"]=%s;' % json.dumps(rows, ensure_ascii=False)
            open(os.path.join(d, 'k0101.lzma'), 'wb').write(
                lzma.compress(txt.encode('utf-8'), format=lzma.FORMAT_ALONE))
        return d

    clean = mk('clean', [['باب الطهارة', 'متن'], ['باب الصلاة', 'متن']])
    residue = mk('residue', [['باب الطهارة', 'متن'], ['AUT باب الصلاة', 'متن']])
    garbage = mk('garbage', None, raw='not json at all')
    empty = mk('empty', None)
    try:
        return run('TITLE-TOKENS', [
            ("عناوين نضيفة ⇒ PASS", True, lambda: verdict(clean)),
            ("عنوان فيه أثر OpenITI (AUT) ⇒ FAIL", False, lambda: verdict(residue)),
            ("ملفات مش بالشكل ⇒ FAIL (صفر عنوان مقيس)", False, lambda: verdict(garbage)),
            ("مجلد فاضي ⇒ FAIL", False, lambda: verdict(empty)),
        ])
    finally:
        shutil.rmtree(base, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--dir')
    ap.add_argument('--canary', action='store_true')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.canary or a.selftest:
        print('== كاناري TITLE-TOKENS')
        return canary()
    if not a.dir:
        print('FAIL — لازم --dir (أو --canary)')
        return 1
    ok, msg = verdict(a.dir)
    print(msg)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
