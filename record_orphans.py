#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يسجّل نتيجة تدقيق الأيتام في tools/ORPHANS.tsv (بحالة وسبب وحجم ودليل)."""
import io
import json
import os

d = json.load(open('/tmp/orphan_final.json'))
orph = d['orphans']

# الحالات: no-reader (أصل مشحون وصفر قارئ) · license-notice (إشعار رخصة لازم يفضل) · build-artifact (أداة/توثيق اتشحن غلط)
LICENSE = ('LICENSES.txt', 'data/HADITH_LICENSE.txt', 'fonts/LICENSE-', 'fonts/OFL-')
ARTIFACT = ('v7_names.tsv', 'vol/manifest.json', 'data/dropped_empty.tsv', 'vol/data/HIDDEN.tsv')
FALSE_POSITIVE = ('fatawa_plain.manifest', 'oi_new6.manifest')   # بتتقرا في Packs.kt عبر name.replace(".pack",".manifest")

KT_N = 253
rows = []
for p, s in sorted(orph, key=lambda x: -x[1]):
    if p in FALSE_POSITIVE:
        continue
    base = os.path.basename(p)
    if any(p == x or p.startswith(x) for x in LICENSE):
        state = 'license-notice'
        reason = ('إشعار رخصة مشحون بالقصد ومفيش كود بيقراه: %d B. لازم يفضل في الـAPK — الرخصة بتتطلب وجود النص مع الأصل.' % s)
    elif p in ARTIFACT:
        state = 'build-artifact'
        reason = ('ملف أدوات/توثيق اتشحن جوّه الأصول ومفيش كود بيقراه: %d B · صفر مسار كوتلن بيشاور عليه.' % s)
    else:
        state = 'no-reader'
        reason = ('أصل مشحون وصفر قارئ كوتلن: %d B · بحثت عن الاسم بلا امتداد وعن المسار في %d ملف كوتلن '
                  '(بلا Integrity.kt لأنه جدول بصمات مش قارئ) → صفر مسار مطابق.' % (s, KT_N))
    rows.append('%s\t%s\t%s' % (p, state, reason))

path = 'tools/ORPHANS.tsv'
cur = io.open(path, encoding='utf-8').read()
if 'تدقيق ٢٠٢٦-١٢-١٢' not in cur:
    cur += ('# --- تدقيق ٢٠٢٦-١٢-١٢: كل أصل مشحون في app/src/main/assets مالوش قارئ كوتلن ---\n'
            '# الحالة: no-reader = صفر قارئ (الملف بياخد حجم في الـAPK بلا فايدة) · license-notice = إشعار رخصة لازم يفضل\n'
            '#         build-artifact = ملف أدوات/توثيق اتشحن في الأصول غلط\n'
            '# العمود التالت: الحجم + دليل البحث. القرار (تشيل/تسيب) مش هنا — ده قرار main.\n')
    cur += '\n'.join(rows) + '\n'
    io.open(path, 'w', encoding='utf-8').write(cur)
print('ORPHANS.tsv: +%d صف' % len(rows))
from collections import Counter
print(Counter(r.split('\t')[1] for r in rows))
