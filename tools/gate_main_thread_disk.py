#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_main_thread_disk.py — قرص على الخيط الرئيسي، مقيس بـStrictMode مش بتحليل ساكن.

ليه (قرار main ٢١ ديسمبر ٢٠٢٦): `G22` كانت بتعدّ ١٨ نداء `CryptoStore.write(` خارج `writer.execute`
وتعتبرهم عيبًا. القياس الحقيقي: الكتابة متسلسلة تحت `synchronized(seqLock(key))`، فخطر التلف مأمون؛
الخطر الباقي **قرص على الـmain thread** = jank أو ANR. وده مش بيتقاس بعدّ نداءات: لامدا جوّه
`Modifier.clickable` بتنده من الـUI والفحص الساكن أعمى عنها.

`ZadApp` في وضع الـdebug بيسجّل كل مخالفة StrictMode بمسار الاستدعاء في
`<filesDir>/diag/strictmode.log`. البوابة بتقرا الملف ده:

  · الملف مش موجود            ⇒ FAIL (غياب الدليل مش نجاح — ده اللي ضيّعنا قبل كده)
  · فيه مخالفات               ⇒ FAIL بالملف والسطر
  · موجود وفاضي               ⇒ PASS (صفر قرص على الخيط الرئيسي)

    python3 tools/gate_main_thread_disk.py <strictmode.log>
    python3 tools/gate_main_thread_disk.py --canary
"""
import os
import re
import sys

GID = 'MAIN_THREAD_DISK'
FRAME = re.compile(r'at ([\w.$]+)\(([\w]+\.kt):(\d+)\)')


def parse(path):
    """يرجّع (عدد المخالفات, [(ملف, سطر, دالة)]) — أول إطار في حزمة التطبيق لكل مخالفة."""
    try:
        text = open(path, encoding='utf-8', errors='replace').read()
    except OSError:
        return None
    blocks = [b for b in text.split('---') if b.strip()]
    out = []
    for b in blocks:
        for m in FRAME.finditer(b):
            if 'zadmuslim' in m.group(1):
                out.append((m.group(2), int(m.group(3)), m.group(1)))
                break
    return len(blocks), out


def canary():
    import tempfile
    ok = True
    with tempfile.TemporaryDirectory() as d:
        p = os.path.join(d, 'strictmode.log')

        def run(label, content, want):
            nonlocal ok
            if content is None:
                if os.path.exists(p):
                    os.remove(p)
            else:
                open(p, 'w', encoding='utf-8').write(content)
            rc = main([p])
            good = (rc == want)
            ok = ok and good
            print('CANARY %s %-16s rc=%d متوقع=%d %s' % (GID, label, rc, want, 'OK' if good else 'FAIL — اتجاه غلط'))

        run('مفيش ملف', None, 1)
        run('ملف فاضي', '', 0)
        run('مخالفة واحدة',
            'at com.zadmuslim.app2.MushafViewPrefs.setTone(MushafViewPrefs.kt:23)\nat android.os.Looper.loop(Looper.java:1)\n---\n', 1)
        # سالب مهم: إطار بره حزمة التطبيق (مكتبة) مش مخالفة تطبيق.
        run('إطار مكتبة بس', 'at androidx.core.Foo.bar(Foo.kt:9)\n---\n', 1)
    print('CANARY %s %s' % (GID, 'OK' if ok else 'FAIL'))
    return 0 if ok else 1


def coverage(path):
    """عدد الشاشات اللي التست عدّى عليها فعلًا — «0 مخالفة» لوحدها مش دليل."""
    if not path or not os.path.isfile(path):
        return 0, []
    ids = []
    for ln in open(path, encoding='utf-8', errors='replace'):
        if ln.startswith('SCREEN_COVERED '):
            ids.append(ln.split(None, 1)[1].strip())
    return len(set(ids)), sorted(set(ids))


def main(argv):
    args = [a for a in argv if not a.startswith('--')]
    if '--canary' in argv:
        return canary()
    cov = ''
    want = 0
    for i, a in enumerate(argv):
        if a == '--coverage' and i + 1 < len(argv):
            cov = argv[i + 1]
        if a == '--screens' and i + 1 < len(argv):
            want = int(argv[i + 1])
    if not args:
        print('%s FAIL — مفيش مسار ملف StrictMode. شغّل رن debug وحدّد الملف.' % GID)
        return 1
    res = parse(args[0])
    if res is None:
        print('%s FAIL — مفيش ملف مخالفات StrictMode (%s). غياب الدليل مش نجاح.' % (GID, args[0]))
        return 1
    n, sites = res
    got, ids = coverage(cov)
    # 2026-12-21 (main): الرقمين لازم يتقالوا مع بعض. «0 مخالفة · 6 من 15 شاشة» حاجة تانية خالص
    # من «0 مخالفة · 15 من 15». رقم واحد من غير التاني بيبقى دعاية.
    cover_line = 'تغطية: %d من %d شاشة' % (got, want) if want else 'تغطية: %d شاشة' % got
    if not cov:
        cover_line += ' (مفيش ملف تغطية — التست مابلّغش عن أي شاشة)'
    if n:
        print('%s FAIL — %d مخالفة قرص على الخيط الرئيسي · %d موقع · %s' % (GID, n, len(sites), cover_line))
        for f, ln, fn in sites[:20]:
            print('   %s:%d  %s' % (f, ln, fn))
        return 1
    print('%s PASS — صفر مخالفة (الملف موجود وفاضي) · %s' % (GID, cover_line))
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
