#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""corpus_sections.py — المصدر الوحيد لخريطة «قسم → باب» في الكوربس.

ليه (٢١ ديسمبر ٢٠٢٦، أمر main): `gold_map` كان بيعيد اشتقاق الخريطة بكوده الخاص، فطلع بترقيم
أبواب تاني غير اللي في الدمب — ٥ صفوف من ١٣ بيشاوروا على افتتاحية الكتاب. الحل: دالة واحدة،
المولّد وأي أداة تانية بيستوردوها. لو اتنين اشتقّوا، بيختلفوا.
"""
import lzma
import os
import re


def dec(path):
    b = open(path, 'rb').read()
    try:
        return lzma.decompress(b, format=lzma.FORMAT_ALONE)
    except Exception:
        return lzma.decompress(b, format=lzma.FORMAT_XZ)


def jsn(t):
    m = re.search(r'\]\s*=\s*(\[.*\])\s*;?\s*$', t, re.S)
    if not m:
        return None
    try:
        return json.loads(m.group(1))
    except Exception:
        return None


import json  # noqa: E402  (بعد jsn عشان ترتيب القراءة)


def by_key(D):
    """مفتاح الكتاب → ملفات أجزائه، مرتّبة."""
    import collections
    d = collections.defaultdict(list)
    for f in sorted(os.listdir(D)):
        if f.endswith('.lzma') and not f.endswith('_idx.lzma'):
            d[re.sub(r'\d\d\.lzma$', '', f)].append(f)
    return d


def section_chapters(key, byk, D):
    """(arr, volof, s2c): أقسام الكتاب، الجزء لكل قسم، ورقم القسم → chapter_id."""
    arr = []
    volof = []
    for f in sorted(byk.get(key, [])):
        a = jsn(dec(os.path.join(D, f)).decode('utf-8', 'replace'))
        if not a:
            continue
        arr.extend(a)
        volof.extend([f[:-5]] * len(a))
    idp = os.path.join(D, key + '_idx.lzma')
    idx = jsn(dec(idp).decode('utf-8', 'replace')) if os.path.exists(idp) else None
    s2c = {}
    if idx:
        off = 0
        for u in idx:
            secs = u.get('secs') or []
            cid = '%s:%s' % (key, u.get('id', off))
            for j in range(off, min(off + len(secs), len(arr))):
                s2c[j] = cid
            off += len(secs)
    return arr, volof, s2c
