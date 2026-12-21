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


def canary():
    """بتزرع كل غلطة بتمسكها البوابة، وبتشترط كمان إن الشجرة السليمة بتعدّي."""
    import shutil, tempfile
    tmp = tempfile.mkdtemp(prefix='cc_canary_')
    fails = []

    def check(label, want, got):
        ok = want == got
        print('%s %s (متوقع %s · طلع %s)' % ('PASS' if ok else 'FAIL', label, want, got))
        if not ok:
            fails.append(label)

    try:
        os.makedirs(os.path.join(tmp, 'tools'))
        f = os.path.join(tmp, REL)
        check('١) ملف مش موجود', False, gate(tmp)[0])
        open(f, 'w', encoding='utf-8').write('a\t5\nb\t7\nc\t9\n')
        check('٢) ٣ عدّادات كلها موجبة', True, gate(tmp)[0])
        open(f, 'w', encoding='utf-8').write('a\t5\nb\t0\nc\t9\n')
        check('٣) عدّاد صفر', False, gate(tmp)[0])
        open(f, 'w', encoding='utf-8').write('a\t5\n')
        check('٤) عدّاد واحد بس', False, gate(tmp)[0])
        open(f, 'w', encoding='utf-8').write('a\tخمسة\nb\t7\nc\t9\n')
        check('٥) عدّاد مش رقم', False, gate(tmp)[0])
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    if fails:
        print('CANARY FAIL: %d حالة مش متمسكة' % len(fails))
        return 1
    print('CANARY OK — كل الحالات متمسكة')
    return 0


def main(argv):
    if '--canary' in argv:
        return canary()
    root = argv[argv.index('--tree') + 1] if '--tree' in argv else '.'
    ok, msg = gate(root)
    print(('PASS - ' if ok else 'FAIL - ') + 'G_CONTENT_COUNTS: ' + msg)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
