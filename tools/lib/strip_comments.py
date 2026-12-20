#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""شيل التعليقات من نص مصدري قبل أي فحص بـregex.

السبب المقيس (تلات مرات في ليلة واحدة):
- `G238` كانت بتقبض على **نص الكاناري بتاعها** جوّه `gates.py`.
- `verify.yml` كان بيقرا اسم أداة من تعليق (رن `49208890070`).
- `apk-only.yml` كانت نسخة قديمة من نفس الفحص وقرت `tools/x.py` · `tools/numbers.py`
  · `tools/gate_screens_snap_complete.py` من تعليقات، وماتت قبل أي بناء (رن `49212996121`).

القاعدة: **التعليق مش كود.** أي فحص بيقرا ملف مصدري لازم يمرّر النص من هنا الأول.

الاستعمال:
    from strip_comments import strip
    code = strip(text, lang="kt")     # kt · py · yml · js · auto
أو من الشِّل:
    python3 tools/lib/strip_comments.py tools/gates.py
"""
import re
import sys

# الحالات اللي بتخلي `#` أو `//` جزءًا من نص مش تعليق.
_TRIPLE = {'py': ('"""', "'''"), 'kt': ('"""',), 'js': ('`',)}


def strip(text, lang='auto'):
    """يرجّع النص بلا تعليقات، مع الحفاظ على أسطر جديدة بنفس العدد.

    بيحترم: النص المفرد `'...'` والمزدوج `"..."`، والكتل الثلاثية `\"\"\"...\"\"\"` في
    بايثون وكوتلن، والـbacktick في JS، والـescape بـbackslash.
    """
    if lang == 'auto':
        lang = _guess(text)
    triples = _TRIPLE.get(lang, ())
    out = []
    i, n = 0, len(text)
    quote = None          # علامة النص المفتوح حاليًا
    triple = None         # علامة الكتلة الثلاثية المفتوحة
    line_has_code = False  # مش محتاجينه للتصحيح بس مفيد لو احتجناه بعدين
    while i < n:
        ch = text[i]
        two = text[i:i + 2]

        if triple:
            if text.startswith(triple, i):
                out.append(triple)
                i += len(triple)
                triple = None
                continue
            out.append(ch)
            i += 1
            continue

        if quote:
            out.append(ch)
            if ch == '\\' and i + 1 < n:
                out.append(text[i + 1])
                i += 2
                continue
            if ch == quote:
                quote = None
            i += 1
            continue

        # مش جوّه نص: ندور على بداية نص أو تعليق
        for t in triples:
            if text.startswith(t, i):
                triple = t
                out.append(t)
                i += len(t)
                break
        else:
            if ch in ('"', "'"):
                quote = ch
                out.append(ch)
                i += 1
                continue
            if ch == '#' and lang in ('py', 'yml', 'sh'):
                while i < n and text[i] != '\n':
                    i += 1
                continue
            if two == '//' and lang in ('kt', 'js'):
                while i < n and text[i] != '\n':
                    i += 1
                continue
            if two == '/*' and lang in ('kt', 'js'):
                end = text.find('*/', i + 2)
                i = n if end < 0 else end + 2
                continue
            out.append(ch)
            i += 1
            continue
        continue
    return ''.join(out)


def _guess(text):
    if re.search(r'^\s*(def |import |from )', text, re.M):
        return 'py'
    if re.search(r'^\s*(fun |val |object |class )', text, re.M):
        return 'kt'
    if re.search(r'^\s*[A-Za-z_][\w-]*:\s', text, re.M) and '{{' not in text:
        return 'yml'
    return 'py'


def selftest():
    ok = True

    def check(name, got, want):
        nonlocal ok
        if got != want:
            ok = False
            print('FAIL %s\n  got  %r\n  want %r' % (name, got, want))

    # الاتجاه الأول: تعليق بيشبه النداء ⇒ ما يقبضش عليه
    src = 'x = 1  # tools/x.py مش موجود\n'
    check('py-comment', 'tools/x.py' in strip(src, 'py'), False)
    src = 'val a = 1 // tools/x.py\n'
    check('kt-comment', 'tools/x.py' in strip(src, 'kt'), False)
    src = '# tools/x.py\nname: x\n'
    check('yml-comment', 'tools/x.py' in strip(src, 'yml'), False)
    src = 'val a = 1 /* tools/x.py */\n'
    check('kt-block', 'tools/x.py' in strip(src, 'kt'), False)

    # الاتجاه التاني: النداء الحقيقي ⇒ لازم يقبض عليه
    check('py-real', 'tools/x.py' in strip('open("tools/x.py")\n', 'py'), True)
    check('kt-real', 'tools/x.py' in strip('val p = "tools/x.py"\n', 'kt'), True)

    # `#` جوّه نص مش تعليق
    check('hash-in-string', 'a#b' in strip('s = "a#b"\n', 'py'), True)
    # الكتلة الثلاثية بتفضل زي ما هي
    check('triple-kept', 'tools/x.py' in strip('s = """tools/x.py"""\n', 'py'), True)
    # عدد الأسطر ثابت
    check('lines', strip('a = 1  # c\nb = 2\n', 'py').count('\n'), 2)

    print('SELFTEST %s' % ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


def main():
    args = sys.argv[1:]
    if not args:
        print(__doc__)
        return 0
    if args[0] == '--selftest':
        return selftest()
    lang = 'auto'
    paths = []
    k = 0
    while k < len(args):
        if args[k] == '--lang':
            lang = args[k + 1]
            k += 2
            continue
        paths.append(args[k])
        k += 1
    for p in paths:
        sys.stdout.write(strip(open(p, encoding='utf-8', errors='replace').read(), lang))
    return 0


if __name__ == '__main__':
    sys.exit(main())
