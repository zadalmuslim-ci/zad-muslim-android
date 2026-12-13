#!/usr/bin/env python3
# © زاد المسلم · 2026
"""AE1: نص حالة التنبيه مصدره رمز واحد — التستات ما بتقيسش الكلام العربي.

**ليه بوابة (عيب حصل فعلًا 2026-12-13):** كلمة «ممنوعة» في `PrayerAlarms.status()` اتغيّرت مرتين في
يوم واحد (6cf588f ثم 85b96e8)، وكل مرة تست بيسقط لأنه بيقيس النص. العلاج: الحالة رمز
(`NotifyState`)، والنص العربي في دالة واحدة (`notifyStateText`)، والتستات تقيس الرمز.

القاعدة اللي بتتقاس:
  ١) `notifyStateText` موجودة في PrayerAlarms.kt.
  ٢) جُمَل الحالة العربية مش موجودة في أي دالة تانية في الملف.
  ٣) مفيش تست بيقيس نص الحالة بـ`contains("الإشعارات …")`.

usage:
  python3 tools/gate/gate_status_symbol.py <tree>
  python3 tools/gate/gate_status_symbol.py --selftest
"""
import os
import re
import sys
import tempfile

NAME = "نص حالة التنبيه من رمز واحد — التستات ما بتقيسش الكلام"
GATE_ID = "G236"
AUTO_REGISTER = False

SRC = "app/src/main/java/com/zadmuslim/app2/PrayerAlarms.kt"
TEXT_FN = "notifyStateText"
PHRASES = ("الإشعارات ممنوعة", "الإشعارات شغالة")
TEST_DIR = "app/src/test"

CANARY = {
    "AE1": ("__files__", [
        (SRC, "package p\nobject PrayerAlarms {\n"
              "    fun notifyStateText(state: Int): String = when (state) {\n"
              "        0 -> \"الإشعارات شغالة\"\n        1 -> \"الإشعارات ممنوعة — إشعار الأذان مش هيظهر\"\n"
              "        else -> \"قناة مقفولة\"\n    }\n"
              "    fun status(): String = \"منبّهات الصلاة: \" + notifyStateText(1)\n}\n"),
        ("app/src/test/java/pkg/PlantedWordTest.kt",
         "package pkg\nclass PlantedWordTest {\n"
         "    fun f() { assertTrue(PrayerAlarms.status().contains(\"الإشعارات ممنوعة\")) }\n}\n"),
    ]),
}


def _read(p):
    try:
        return open(p, encoding="utf-8").read()
    except OSError:
        return None


def _bodies(text):
    """(اسم الدالة، جسمها) — بالأقواس لو الجسم بلوك، أو بالسطر لو تعبير (`= ...`)."""
    out = []
    for m in re.finditer(r'\bfun\s+(?:<[^>]*>\s*)?(\w+)\s*\(', text):
        # نقفّي أقواس قايمة الباراميترز
        i = text.find("(", m.end() - 1)
        if i < 0:
            continue
        depth = 0
        j = i
        while j < len(text):
            if text[j] == "(":
                depth += 1
            elif text[j] == ")":
                depth -= 1
                if depth == 0:
                    break
            j += 1
        if j >= len(text):
            continue
        k = j + 1
        # نعدّي أي نوع رجوع أو where لحد أول { أو =
        eol = text.find("\n", k)
        brace = text.find("{", k)
        eq = text.find("=", k)
        if eq >= 0 and (eol < 0 or eq < eol) and (brace < 0 or eq < brace):
            body = text[eq:eol if eol > 0 else len(text)]
            out.append((m.group(1), body))
            continue
        if brace < 0:
            continue
        depth = 0
        for q in range(brace, len(text)):
            if text[q] == "{":
                depth += 1
            elif text[q] == "}":
                depth -= 1
                if depth == 0:
                    out.append((m.group(1), text[brace:q + 1]))
                    break
    return out


def run(root):
    src = _read(os.path.join(root, SRC))
    if src is None:
        return False, "المصدر مش موجود: " + SRC
    bodies = _bodies(src)
    if not any(n == TEXT_FN for n, _ in bodies):
        return False, "%s مش موجودة في %s — النص لازم يطلع من دالة واحدة" % (TEXT_FN, SRC)
    leaks = []
    for name, body in bodies:
        if name == TEXT_FN:
            continue
        for ph in PHRASES:
            if ph in body:
                leaks.append("%s() فيها «%s»" % (name, ph))
    if leaks:
        return False, "نص الحالة مكتوب برّه %s: %s" % (TEXT_FN, " · ".join(leaks[:4]))
    bad = []
    for dirpath, _, files in os.walk(os.path.join(root, TEST_DIR)):
        for f in files:
            if not f.endswith(".kt"):
                continue
            t = _read(os.path.join(dirpath, f)) or ""
            for i, line in enumerate(t.splitlines(), 1):
                if "contains(" in line and any(ph in line for ph in PHRASES):
                    bad.append("%s:%d" % (os.path.relpath(os.path.join(dirpath, f), root), i))
    if bad:
        return False, "تست بيقيس نص الحالة بالحرف (المفروض يقيس NotifyState): " + ", ".join(bad[:5])
    measured = len(bodies)
    if measured == 0:
        return False, "صفر دوال مقيسة — بوابة بلا مدخلات مش بوابة"
    return True, "نص الحالة من %s بس · %d دالة مقيسة · صفر تست بيقيس الكلام" % (TEXT_FN, measured)


def main():
    args = [a for a in sys.argv[1:]]
    if "--selftest" in args:
        tmp = tempfile.mkdtemp()
        root = os.path.join(tmp, "tree")
        os.makedirs(os.path.join(root, "app/src/main/java/com/zadmuslim/app2"))
        os.makedirs(os.path.join(root, "app/src/test/java/pkg"))
        for rel, body in CANARY["AE1"][1]:
            p = os.path.join(root, rel)
            os.makedirs(os.path.dirname(p), exist_ok=True)
            open(p, "w", encoding="utf-8").write(body)
        ok_planted, msg_planted = run(root)
        print(("PASS" if not ok_planted else "FAIL") + "  سالب · كلمة مزروعة في تست ⇒ "
              + ("FAIL" if not ok_planted else "PASS") + " — " + msg_planted)
        # نشيل التست المزروع: لازم ترجع خضرا
        os.remove(os.path.join(root, "app/src/test/java/pkg/PlantedWordTest.kt"))
        ok_clean, msg_clean = run(root)
        print(("PASS" if ok_clean else "FAIL") + "  موجب · شجرة نضيفة ⇒ "
              + ("PASS" if ok_clean else "FAIL") + " — " + msg_clean)
        # نكسر الدالة الواحدة: النص يرجع لجوّه status()
        open(os.path.join(root, SRC), "w", encoding="utf-8").write(
            "package p\nobject PrayerAlarms {\n"
            "    fun status(): String = \"الإشعارات ممنوعة — إشعار الأذان مش هيظهر\"\n}\n")
        ok_leak, msg_leak = run(root)
        print(("PASS" if not ok_leak else "FAIL") + "  سالب · النص بره الدالة الواحدة ⇒ "
              + ("FAIL" if not ok_leak else "PASS") + " — " + msg_leak)
        sys.exit(0 if (not ok_planted and ok_clean and not ok_leak) else 1)
    root = args[0] if args else "."
    ok, msg = run(root)
    print(("PASS " if ok else "FAIL ") + NAME + " — " + msg)
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
