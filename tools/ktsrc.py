#!/usr/bin/env python3
# © زاد المسلم · 2026
"""قراءة كود Kotlin بلا تعليقات — دالة واحدة لكل عدّاد في المشروع.

السبب المقيس (2026-12-12): `ScreenDef("azkar")` مكتوب **جوّه تعليق** في `Screens.kt:215`، فعدّاد ساذج قرا
**١٠٦ شاشة** بدل **١٠٥**. ونفس الفخ اتكرر في `NavTargetsTest`. أي عدّاد بيعدّ أسطر كود لازم يشيل التعليقات الأول،
وإلا الرقم بيزيد بمجرد إن حد كتب مثال في تعليق.

نفس دلالات `code()` في `DesignRulesTest`: تشيل تعليقات الكتل، وتشيل كل ما بعد `//` (برّه النصوص)، وتشيل
سطور `import `.
"""
import re


def code(text: str) -> str:
    """الكود بلا تعليقات ولا import — النص اللي أي عدّاد لازم يقراه."""
    t = re.sub(r'/\*.*?\*/', ' ', text, flags=re.S)
    out = []
    for line in t.splitlines():
        if line.lstrip().startswith('import '):
            continue
        out.append(_strip_line_comment(line))
    return '\n'.join(out)


def _strip_line_comment(line: str) -> str:
    in_str = False
    i = 0
    while i < len(line):
        c = line[i]
        if c == '"' and (i == 0 or line[i - 1] != '\\'):
            in_str = not in_str
        elif not in_str and c == '/' and i + 1 < len(line) and line[i + 1] == '/':
            return line[:i]
        i += 1
    return line


def read(path: str) -> str:
    """يقرا ملف وي رجّع الكود بلا تعليقات."""
    with open(path, encoding='utf-8', errors='replace') as f:
        return code(f.read())


def selftest() -> int:
    """كاناري: ماركر جوّه تعليق ما يتعدّش، وماركر في الكود يتعدّ."""
    src = 'val a = ScreenDef("real")\n// ScreenDef("in_comment")\n/* ScreenDef("in_block") */\n'
    n = len(re.findall(r'ScreenDef\("([^"]+)"', code(src)))
    ids = re.findall(r'ScreenDef\("([^"]+)"', code(src))
    ok = n == 1 and ids == ['real']
    print("ktsrc selftest: counted=%d ids=%s → %s" % (n, ids, "PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == '__main__':
    import sys
    sys.exit(selftest())
