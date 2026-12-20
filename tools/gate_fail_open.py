#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G340 — الحكم بيتهرّب: «مرفوض» مش «مش متقاس».

**ليه البوابة دي:** تلات مرات في ليلة واحدة، دالة قرار أمني كانت بترجّع **قيمة واحدة** للغياب
**وللرفض** مع بعض، واللي بيناديها بياخد الرفض ويفتكره غياب ويفتح:

  ١. `SignatureGuard.verify` — `actual()` بترجّع null للغياب وللرفض، والفرع كان بيحوّل أي null
     على مضيف JVM لـ«مش متقاس» ويعدّي ⇒ شهادة موجودة ومرفوضة كانت بتعدّي. (`f0b02bd`)
  ٢. `KeyRing.load` — نفس الشكل بالحرف، وكان بيفتح الـkeyring بالشهادة المتوقّعة. (`829cab9`)
  ٣. `Guard.verifyServed` — `Integrity.FILES[name] ?: return` ⇒ أي ملف بصمته في خريطة تانية
     بيتخدم ويتصلح بلا أي فحص. (`b6f0ed6`)

**اللي البوابة بتقيسه (وشكل مش معنى — مكتوب صريح):** إن الكود فيه الأنماط التلاتة دي:
  R1  فرع `== null` بيوصل لـ`notMeasured = true` أو `return true` **من غير** فصل الغياب عن الرفض
      (لازم يبان في نفس الفرع `signersPresent` أو أي دالة `absent/present`).
  R2  سؤال بصمة من خريطة واحدة بـ`Integrity.FILES[...] ?: return` بدل `Integrity.pin(...)`.
البوابة **بتفشل باسم المكان**، ومش بتعيد تنفيذ منطق التسجيل: بتقرا الملفات نفسها.

  python3 tools/gate_fail_open.py <tree>
  python3 tools/gate_fail_open.py --selftest
كود الخروج: ٠ = صفر أنماط · ١ = فيه نمط (والمكان مسمّى).
"""
import os
import re
import sys
import tempfile

# DENOM: ملفات .kt تحت app/src/main = 317 — G340 بتدور على نمط في الكود (null بيفتح · بصمة من خريطة واحدة)، مش بتعدّ أصول | else: الأصول المشحونة بتعدّها G76 وG302 وG86 وG193

APP = os.path.join('app', 'src', 'main')
NULLISH = re.compile(r'(==\s*null|null\s*==|isNullOrBlank\(\))')
OPEN_RESULT = re.compile(r'(notMeasured\s*=\s*true|return\s+true\b)')
DISCRIMINATOR = re.compile(r'(signersPresent|absent|isPresent|pin\s*\(|Integrity\.pin)')
ONE_MAP = re.compile(r'Integrity\.FILES\[[^\]]*\]\s*\?:')


def _kt(root):
    out = []
    for dirpath, _d, files in os.walk(os.path.join(root, APP)):
        for f in sorted(files):
            if f.endswith('.kt'):
                out.append(os.path.join(dirpath, f))
    return out


def scan(root):
    hits = []
    for p in _kt(root):
        lines = open(p, encoding='utf-8', errors='replace').read().split('\n')
        for i, l in enumerate(lines):
            if ONE_MAP.search(l):
                hits.append(('R2', p, i + 1, 'سؤال بصمة من خريطة واحدة بدل Integrity.pin', l.strip()[:90]))
                continue
            if NULLISH.search(l) and not l.strip().startswith('//') and not l.strip().startswith('*'):
                window = '\n'.join(lines[i:i + 3])
                if OPEN_RESULT.search(window) and not DISCRIMINATOR.search(window):
                    hits.append(('R1', p, i + 1, 'غياب ورفض بنفس القيمة ⇒ بينفتح', l.strip()[:90]))
    return hits


def gate(root):
    hits = scan(root)
    if not _kt(root):
        return None, 'مفيش مصادر كوتلن في الشجرة — غير مقيس'
    if not hits:
        return True, 'صفر أنماط: كل فرع «مش متقاس» بيفصل الغياب عن الرفض، وكل سؤال بصمة بيسأل كل الخرايط'
    names = ' · '.join('%s %s:%d (%s)' % (k, os.path.basename(p), ln, why) for (k, p, ln, why, _t) in hits[:6])
    return False, '%d نمط من عيلة «الحكم بيتهرّب»: %s' % (len(hits), names)


def selftest():
    ok = True
    with tempfile.TemporaryDirectory() as td:
        d = os.path.join(td, APP, 'java', 'x')
        os.makedirs(d)

        def write(txt):
            with open(os.path.join(d, 'A.kt'), 'w', encoding='utf-8') as fh:
                fh.write(txt)

        # كاناري ١: فرع null بيفتح من غير فصل ⇒ لازم تفشل
        write('fun verify(actualSha: String?): Boolean {\n'
              '    if (actualSha == null && onJvmHost()) {\n'
              '        notMeasured = true\n'
              '        return true\n'
              '    }\n'
              '    return false\n}\n')
        g, msg = gate(td)
        print('== R1 (null بيفتح): %s — %s' % ('CAUGHT' if not g else 'MISSED', msg))
        ok = ok and not g
        # كاناري ٢: بصمة من خريطة واحدة ⇒ لازم تفشل
        write('fun verifyServed(name: String) {\n'
              '    val exp = Integrity.FILES[name] ?: return\n'
              '    println(exp)\n}\n')
        g, msg = gate(td)
        print('== R2 (خريطة واحدة): %s — %s' % ('CAUGHT' if not g else 'MISSED', msg))
        ok = ok and not g
        # كاناري ٣: الشكل الصح ⇒ لازم تعدّي
        write('fun verify(actualSha: String?): Boolean {\n'
              '    if (actualSha == null && onJvmHost() && !signersPresent(ctx)) {\n'
              '        notMeasured = true\n'
              '        return true\n'
              '    }\n'
              '    return false\n}\n')
        g, msg = gate(td)
        print('== سليم: %s — %s' % ('PASS' if g else 'RED', msg))
        ok = ok and g
        # كاناري ٤: شجرة فاضية ⇒ غير مقيسة، مش PASS
        empty = os.path.join(td, 'empty')
        os.makedirs(os.path.join(empty, APP))
        g, msg = gate(empty)
        print('== شجرة فاضية: %s — %s' % ('CAUGHT' if not g else 'MISSED', msg))
        ok = ok and not g
    print('== النتيجة: %s' % ('كل الحالات صح' if ok else 'البوابة نفسها بايظة'))
    return 0 if ok else 1


if __name__ == '__main__':
    if '--selftest' in sys.argv:
        sys.exit(selftest())
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    good, why = gate(root)
    print(('PASS ' if good else ('N/A ' if good is None else 'FAIL ')) + why)
    sys.exit(0 if good else 1)
