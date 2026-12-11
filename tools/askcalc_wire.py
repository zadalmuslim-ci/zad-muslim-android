#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""توصيل محرك الأسئلة المحسوب بالشجرة — أربع إضافات، كلها idempotent، ومفيش سطر بيتشال.

    python3 tools/askcalc_wire.py <tree>

١) ScreenDef("askCalc", …) في Screens.kt بعد سطر ScreenDef("answer", …).
٢) "askCalc" في خريطة behaviour جوه BehaviorCoverageTest.kt.
٣) تست السلوك askCalcComputesACountAndRefusesTheUnknown في UiTest.kt.
٤) بوابة G75 في gates.py (بتضيف سطر الاستيراد والتسجيل قبل بلوك __main__، برقم فاضي).

كل خطوة بتقول «موجود» لو كانت متعملة، فالسكربت ينفع يتشغّل أكتر من مرة. لو ملقاش نقطة الربط
بيرفض ويقول السطر اللي ناقص، ومبيكتبش حاجة ناقصة.
"""
import os
import re
import sys

TEST_NAME = "askCalcComputesACountAndRefusesTheUnknown"

UI_TEST = '''    /** askCalc: سؤال محسوب — الرقم من عدّ على النص المشحون، واللي مش مفهوم بيقول «مش قادر أحسب ده». */
    @Test fun %s() {
        openHome("askCalc")
        rule.onNodeWithTag("ask_calc_field").performTextInput("كم آية في القرآن")
        rule.onNodeWithTag("ask_calc_go").performClick()
        rule.waitUntil(30_000) { rule.onAllNodesWithTag("ask_calc_number").fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasText("٦٢٣٦", substring = true)).assertExists()
        rule.onNodeWithTag("ask_calc_field").performTextClearance()
        rule.onNodeWithTag("ask_calc_field").performTextInput("ايه الكلام ده")
        rule.onNodeWithTag("ask_calc_go").performClick()
        rule.waitUntil(30_000) { rule.onAllNodesWithTag("ask_calc_no").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("ask_calc_no").assertExists()
    }

''' % TEST_NAME


def _close_paren(s, open_at):
    """موضع القوس القاتل اللي بيقفل اللي عند open_at — بيتخطى النصوص الحرفية."""
    depth = 0
    i = open_at
    quote = None
    while i < len(s):
        c = s[i]
        if quote is not None:
            if c == "\\":
                i += 2
                continue
            if c == quote:
                quote = None
        elif c in "\"'":
            quote = c
        elif c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                return i
        i += 1
    fail("قوس مش مقفول في BehaviorCoverageTest.kt")


def rd(p):
    return open(p, encoding="utf-8").read()


def wr(p, s):
    open(p, "w", encoding="utf-8").write(s)


def fail(msg):
    print("REFUSED: " + msg)
    sys.exit(1)


def screen_def(root):
    p = os.path.join(root, "app/src/main/java/com/zadmuslim/app2/Screens.kt")
    s = rd(p)
    if 'ScreenDef("askCalc"' in s:
        return "ScreenDef: موجود"
    m = re.search(r"(?m)^([ \t]*)ScreenDef\(\"answer\",.*\},?\n", s)
    if not m:
        fail('مش لاقي سطر ScreenDef("answer" في Screens.kt — مش هخمّن مكان')
    line = m.group(1) + 'ScreenDef("askCalc", "اسأل التطبيق — محسوب", { "اسأل التطبيق" }) { AskComputedScreen() },\n'
    wr(p, s[:m.end()] + line + s[m.end():])
    return "ScreenDef: اتضاف"


def behaviour(root):
    p = os.path.join(root, "app/src/test/java/com/zadmuslim/app2/BehaviorCoverageTest.kt")
    s = rd(p)
    if '"askCalc"' in s:
        return "behaviour: موجود"
    i = s.index("private val behaviour = mapOf(")
    j = _close_paren(s, s.index("(", i))
    block = s[i:j].rstrip()
    sep = "" if block.endswith(",") else ","
    entry = sep + '\n        "askCalc" to "%s"\n    ' % TEST_NAME
    wr(p, s[:j] + entry + s[j:])
    return "behaviour: اتضاف"


def ui_test(root):
    p = os.path.join(root, "app/src/test/java/com/zadmuslim/app2/UiTest.kt")
    s = rd(p)
    if "fun " + TEST_NAME + "(" in s:
        return "UiTest: موجود"
    anchor = "    @Test fun juzMapReachesJuz30() {"
    if anchor in s:
        wr(p, s.replace(anchor, UI_TEST + anchor, 1))
        return "UiTest: اتضاف قبل juzMapReachesJuz30"
    k = s.rindex("\n}")
    wr(p, s[:k] + "\n" + UI_TEST + s[k:])
    return "UiTest: اتضاف في آخر الكلاس"


def gate(root):
    p = os.path.join(root, "tools/gates.py")
    s = rd(p)
    if "gate_qask" in s:
        return "gates: موجود"
    used = set(int(x) for x in re.findall(r'"G(\d+)"', s))
    num = max(used) + 1 if used else 71
    at = s.find('if __name__ == "__main__":')
    if at < 0:
        fail("مش لاقي بلوك __main__ في gates.py")
    block = ('import gate_qask as _gqask\n'
             'GATES.append(("G%d", "محرك الأسئلة المحسوب: ٤ أنواع و٤٠ سؤالًا مطبَّعة بـSearchNorm", _gqask.G75))\n\n' % num)
    wr(p, s[:at] + block + s[at:])
    return "gates: اتضاف G%d" % num


def main():
    if len(sys.argv) != 2:
        print(__doc__)
        sys.exit(2)
    root = sys.argv[1]
    for fn in (screen_def, behaviour, ui_test, gate):
        print(fn(root))


if __name__ == "__main__":
    main()
