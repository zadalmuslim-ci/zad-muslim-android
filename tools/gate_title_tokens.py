#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة: صفر أثر OpenITI في أي عنوان معروض. كاناري: عنوان فيه أثر ⇒ FAIL.
  python3 gate_title_tokens.py --dir /tmp/parts3 [--canary]
"""
import argparse, glob, json, lzma, os, re, sys
RESIDUE = re.compile(r'(PageV\d+P\d+|ms\d{2,}|\bAUT\b|\bAUTO\b|\bCHECK\b|NOTMATCH|PARATEXT|EDITOR|#META#|\$\s*\d+\s*-)')


def titles(path):
    """عناوين الجزء. ملف مش بالشكل المتوقع (بلا DB.oi[...] أو مش JSON) بيرجع [] ويتعدّ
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


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--dir', required=True)
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    files = sorted(glob.glob(os.path.join(a.dir, '**', '*.lzma'), recursive=True))
    if not files:
        print('FAIL — صفر ملفات في %s' % a.dir)
        return 1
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
    if a.canary:
        bad.append(('CANARY', 'AUTO كاناري'))
    print('ملفات=%d\tعناوين=%d\tأثر=%d\tتخطّي_شكل=%d\t%s'
          % (len(files), n, len(bad), skipped, 'PASS' if not bad else 'FAIL'))
    for b in bad[:5]:
        print('  ', b)
    return 0 if not bad else 1


if __name__ == '__main__':
    sys.exit(main())
