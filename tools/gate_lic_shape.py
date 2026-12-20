#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة شكل الـlic ووجود المصدر.

تطبع ثلاثة أرقام في كل تشغيل: shape_ok · exists · no_source.
  shape_ok   الـid مذكور بصيغة OpenITI سليمة (بلا بادئة مكرّرة وبلا امتداد غير نصي)
  exists     الـid موجود فعلاً في مستودع OpenITI (يُفحص بـ--online؛ بلا الفحص يُطبع غير مقيس)
  no_source  الـlic لا يذكر ملف مصدر (كتب مبنية داخليًا) — يُطبع بالاسم كل تشغيل

لا تُقرأ «FAIL 0» على أنها «كله تمام»: الشكل مش الوجود.
"""
import json, re, sys, os, math
from concurrent.futures import ThreadPoolExecutor

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, 'app/src/main/assets/oi_books.json')
PAT = re.compile(r'الملف:\s*([A-Za-z0-9_.\-]+)')
BADEXT = re.compile(r'\.(mARkdown|completed|sh|md|json|yml|yaml|py|zip|gz|bz2|xz)$', re.I)
SHAPE = re.compile(r'^(\d{4})[A-Z][A-Za-z]*\.([A-Za-z0-9]+)\.([A-Za-z0-9_\-]+)$')
RAW = 'https://raw.githubusercontent.com/OpenITI/%04dAH/master/data/%s/%s.%s/%s'


def load():
    d = json.load(open(SRC, encoding='utf-8'))
    return d['books'] if isinstance(d, dict) and 'books' in d else d


def doubled(i):
    p = i.split('.')
    return len(p) >= 5 and p[0] == p[2] and p[1] == p[3]


def url_of(i):
    m = SHAPE.match(i)
    if not m:
        return None
    year, work, tail = int(m.group(1)), m.group(2), m.group(3)
    author = i.split('.')[0]
    bucket = int(math.ceil(year / 25.0) * 25)
    return RAW % (bucket, author, author, work, i)


def head(u):
    import urllib.request, urllib.error
    req = urllib.request.Request(u, method='HEAD')
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            return r.status
    except urllib.error.HTTPError as e:
        return e.code
    except Exception as e:
        return type(e).__name__


def main():
    online = '--online' in sys.argv
    books = load()
    shape_bad, no_source, ok = [], [], []
    for b in books:
        key = b.get('key') or b.get('id') or '?'
        m = PAT.search(b.get('lic') or '')
        if not m:
            no_source.append((key, 'لا يذكر «الملف:»')); continue
        i = m.group(1).rstrip('.')
        if doubled(i):
            shape_bad.append((key, 'DOUBLED', i)); continue
        if BADEXT.search(i):
            shape_bad.append((key, 'BADEXT', i)); continue
        if not SHAPE.match(i):
            no_source.append((key, i)); continue
        if not re.search(r'-ara\d+$', i):
            shape_bad.append((key, 'NOVER', i)); continue
        ok.append((key, i))

    missing = []
    if online:
        urls = {i: url_of(i) for _, i in ok}
        with ThreadPoolExecutor(max_workers=16) as ex:
            res = dict(zip(urls, ex.map(head, urls.values())))
        for key, i in ok:
            if res.get(i) != 200:
                missing.append((key, i, res.get(i)))

    print('gate_lic_shape: %d كتاب · shape_ok %d · exists %s · no_source %d'
          % (len(books), len(ok), (len(ok) - len(missing)) if online else 'غير مقيس(--online)', len(no_source)))
    for k, t, i in shape_bad:
        print('  FAIL %-8s %-8s %s' % (k, t, i))
    if online:
        for k, i, c in missing:
            print('  MISSING %-10s %-4s %s' % (k, c, i))
    print('  — بلا مصدر (يُطبع كل تشغيل): ' + ' · '.join('%s(%s)' % (k, i) for k, i in no_source))
    print('RESULT: ' + ('FAIL' if (shape_bad or missing) else 'PASS'))
    return 1 if (shape_bad or missing) else 0


if __name__ == '__main__':
    sys.exit(main())
