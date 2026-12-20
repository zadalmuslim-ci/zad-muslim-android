#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G_CONTENT_COUNTS — `tools/content_counts.tsv` موجود ومش صفر، واللي بيحرسه الحقيقي تست القارئ.

**تاريخ:** الإصدار الأول (2026-12-14) كان بيشغّل `tools/gen_content_counts.py --check`. المولّد ده
**اتشال** في دورة عائلة أ التالتة وحلّ محله `ContentCountsTest` — تست JVM بيعدّ بقارئ التطبيق نفسه
(`Hisn.chapters()` و`SurahMap.parse`) وبيولّد الملف بأمر `-Dzad.writeContentCounts=1`.
**والحارس الحقيقي على «الملف متأخر» بقى هو التست نفسه** (مساواة صارمة، وبيفشل بالاسم لو مفتاح غايب)،
وبيشتغل في كل شريحة.

البوابة دي بتحرس اللي ينفع يتقاس من غير gradle: الملف موجود، فيه ٣ عدّادات على الأقل، ومفيش عدّاد صفر
(صفر = قياس بايظ، مش محتوى ناقص).
"""
import os
import sys

REL = os.path.join('tools', 'content_counts.tsv')


def gate(root='.'):
    p = os.path.join(root, REL)
    if not os.path.exists(p):
        return False, 'مفيش tools/content_counts.tsv — التستات بتقارن بملف مش موجود'
    rows = []
    for line in open(p, encoding='utf-8'):
        if not line.strip() or line.startswith('#'):
            continue
        parts = line.split('\t')
        if len(parts) < 2:
            continue
        v = parts[1].strip()
        if not v.isdigit():
            return False, 'عدّاد مش رقم: ' + line.strip()[:60]
        rows.append((parts[0].strip(), int(v)))
    if len(rows) < 3:
        return False, 'الملف فيه %d عدّاد بس — مش قايس حاجة' % len(rows)
    zeros = [k for k, v in rows if v == 0]
    if zeros:
        return False, 'عدّادات صفر: ' + ', '.join(zeros[:4]) + ' — صفر قياس بايظ مش محتوى ناقص'
    return True, '%d عدّاد · كلها أكبر من صفر · الحارس على التأخّر: ContentCountsTest' % len(rows)


def main(argv):
    root = argv[argv.index('--tree') + 1] if '--tree' in argv else '.'
    ok, msg = gate(root)
    print(('PASS - ' if ok else 'FAIL - ') + 'G_CONTENT_COUNTS: ' + msg)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
