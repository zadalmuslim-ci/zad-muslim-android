#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""matrix_script_gate — بوابة على سكربت مصفوفة المحاكي نفسه.

السبب (2026-12-12): السكربت كان بياخد `IRC=$?` من `am instrument` و**مش بيستخدمه**، وآخر
أمر فيه بلوك پايثون بيرجع ٠. يعني المصفوفة كانت بتطبع `FAILED` والـjob بيبقى **أخضر** —
نفس عيب «أحمر بيبان أخضر»، بس على طبقة المحاكي. وبوابات على الجهاز من غير الزناد ده = ديكور.

الشيكات الخمسة:
  ١) كود خروج `am instrument` بيتقرا **وبيتستخدم** في شرط بيرجّع غير صفر.
  ٢) محلّل النتايج بيرجّع غير صفر لما فيه فشل (أو لما صفر تست اشتغل).
  ٣) المصفوفة بتتزنّد على `main` (مش فرع `wip` بس).
  ٤) `ZadLiveSweepTest` بيتشغّل بالاسم.
  ٥) مفيش `|| true` على سطر `am instrument`.

usage:
  python3 tools/matrix_script_gate.py <tree>
  python3 tools/matrix_script_gate.py <tree> --selftest   # كل عيب مزروع لازم يمسكه
"""
import os
import re
import sys

WF = ".github/workflows/emulator-matrix.yml"


def rd(p):
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def on_block(t):
    """نص بلوك `on:` لحد أول مفتاح من نفس المستوى."""
    m = re.search(r"(?m)^on:\s*$", t)
    if not m:
        m = re.search(r"(?m)^on:\s*\n", t)
    if not m:
        return ""
    out = []
    for line in t[m.end():].splitlines():
        if line and not line[0].isspace() and not line.startswith("#"):
            break
        out.append(line)
    return "\n".join(out)


def checks(t):
    """(اسم، True/False، تفصيل) لكل شرط."""
    out = []
    irc_read = re.search(r"IRC=\$\?", t) is not None
    irc_used = re.search(r'if\s+\[\s*"\$IRC"\s*!=\s*"?0"?\s*\]', t) is not None and \
        re.search(r'exit\s+1', t) is not None
    out.append(("instrument_exit_used", irc_read and irc_used,
                "IRC مقروء=%s · مستخدم في شرط يرجّع 1=%s" % (irc_read, irc_used)))

    parser_fails = re.search(r"sys\.exit\(1\)|raise SystemExit\(1\)", t) is not None
    out.append(("parser_fails_on_red", parser_fails,
                "محلّل النتايج بيرجّع 1 لما فيه فشل=%s" % parser_fails))

    on = on_block(t)
    triggers_main = bool(re.search(r"(?m)^\s*-\s*'?\"?main'?\"?\s*$", on)) or "main" in on
    out.append(("trigger_on_main", triggers_main, "بلوك on: فيه main=%s" % triggers_main))

    named = re.search(r"-e\s+class\s+\S*ZadLiveSweepTest", t) is not None
    out.append(("sweep_by_name", named, "ZadLiveSweepTest بالاسم=%s" % named))

    bad_true = re.search(r"am instrument[^\n]*\|\|\s*true", t) is not None
    out.append(("no_or_true_on_instrument", not bad_true, "|| true على instrument=%s" % bad_true))
    return out


def measure(root):
    p = os.path.join(root, WF)
    if not os.path.isfile(p):
        return None
    res = checks(rd(p))
    bad = [n for n, ok, _ in res if not ok]
    return res, bad


# عيوب مزروعة: كل واحد بيكسر شرط واحد بالظبط.
CANARY = [
    ("instrument_exit_used", 'IRC=$?', 'RC=$?', 'كود الخروج بيتقرا ومش بيتستخدم'),
    ("instrument_exit_used", 'if [ "$IRC" != "0" ] || [ "$SRC" != "0" ]; then', 'if false; then', 'شرط الكود الخروج اتشال'),
    ("parser_fails_on_red", 'sys.exit(1)', 'pass', 'المحلّل بيرجع صفر على الأحمر'),
    ("sweep_by_name", '-e class com.zadmuslim.app2.ZadLiveSweepTest', '-e class com.zadmuslim.app2.MotionPerfTest', 'بيشغّل غير الـsweep'),
    ("no_or_true_on_instrument", 'am instrument -w -r -e debug false', 'am instrument -w -r -e debug false || true', '|| true على instrument'),
]


def selftest(root):
    p = os.path.join(root, WF)
    t = rd(p)
    base = [n for n, ok, _ in checks(t) if not ok]
    rc = 0
    print("كاناري سكربت المصفوفة (الشجرة الحالية: %d شرط فاشل)\n" % len(base))
    for name, old, new, label in CANARY:
        if old not in t:
            print("  %-24s ⚠ النص الأصلي مش موجود — الكاناري مش قادر يزرع (%s)" % (name, label))
            rc = 1
            continue
        mutated = t.replace(old, new, 1)
        bad = [n for n, ok, _ in checks(mutated) if not ok]
        caught = len(bad) > len(base) or name in bad
        print("  %-24s %s (%s)" % (name, "PASS" if caught else "FAIL", label))
        if not caught:
            rc = 1
    return rc


def main(argv):
    if not argv:
        print(__doc__)
        return 2
    # 2026-12-12: `--selftest` لوحده كان بياخد "--selftest" كأنه مسار الشجرة (FileNotFound)، وأداة بوابتها
    # بتفشل لو اتنادت بالطريقة الطبيعية بتتقري كأنها ناجحة. الجذر الافتراضي '.' لو أول وسيط خيار.
    root = '.' if argv[0].startswith('-') else argv[0]
    if "--selftest" in argv:
        return selftest(root)
    m = measure(root)
    if not m:
        print("مفيش %s — القياس أعمى" % WF)
        return 1
    res, bad = m
    for name, ok, why in res:
        print("%-28s %-5s %s" % (name, "PASS" if ok else "FAIL", why))
    print("\n%d/%d شرط" % (len(res) - len(bad), len(res)))
    return 0 if not bad else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
