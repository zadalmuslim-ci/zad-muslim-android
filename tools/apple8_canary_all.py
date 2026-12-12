#!/usr/bin/env python3
"""مصفوفة الكاناري الكاملة: عطل واحد لكل **قاعدة فرعية**، مش عطل واحد لكل بوابة.

البوابة اللي بتعدّي على عطل مزروع في قاعدة فرعية بتتحسب **عميا** في القاعدة دي،
حتى لو كانت بتمسك عطل تاني. التشغيل: python3 tools/apple8_canary_all.py <root>
"""
import importlib.util
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("a8", os.path.join(HERE, "apple8.py"))
a8 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(a8)

A = a8.APP
CASES = [
    # (البوابة, القاعدة الفرعية, العملية, الملف, الحمولة)
    ("A1", "مسار ضغط خام بلا حد", "append", A + "/Books.kt",
     '\n@Composable\nprivate fun canaryPlainPress() { Box(Modifier.clickable(onClick = { })) { Text("كاناري") } }\n'),
    ("A1", "نداء Material خام بلا حد في التعريف", "append", A + "/Books.kt",
     '\n@Composable\nprivate fun canaryRawTextButton() { TextButton({ }) { Text("كاناري") } }\n'),
    ("A1", "حد مثبت أقل من ٤٤", "append", A + "/Books.kt",
     '\n@Composable\nprivate fun canarySmallPress() { Box(Modifier.heightIn(min = 30.dp).clickable(onClick = { })) { Text("كاناري") } }\n'),
    ("A2", "مقاس مكتوب بالإيد", "append", A + "/AdhkarScreen.kt",
     '\n@Composable\nprivate fun canaryHandSize() { Text("كاناري", fontSize = 13.sp) }\n'),
    ("A2", "توكن برّه السلّم", "append", A + "/DesignSpec.kt",
     '\nconst val CANARY_TOKEN_SP = 37\n'),
    ("A2", "مقاس نص أقل من الحد الأدنى المعلن (9sp < 12sp)", "append", A + "/Books.kt",
     '\n@Composable\nprivate fun canaryTooSmall() { Text("كاناري", fontSize = 9.sp) }\n'),
    ("A2", "تعريف Typography متشال (٢٣٢ موضع بيرجعوا لمقاسات Material)", "drop", A + "/ZadTypography.kt", None),
    ("A3", "شاشة باسمين", "append", A + "/Screens.kt",
     '\nval canaryTwoNames = ScreenDef("canary_two", "الاسم الأول", { "كاناري" }, search = ScreenSearch("canary", "الاسم التاني")) { Text("كاناري") }\n'),
    ("A3", "نص بكلمة ممنوعة من القاموس", "append", A + "/Books.kt",
     '\nval canaryBannedWord = "التنبيهات مقفولة"\n'),
    ("A4", "شاشة بلا فعل بطل", "append", A + "/Screens.kt",
     '\nval canaryNoHero = ScreenDef("canary_no_hero", "كاناري", { "كاناري" }) { Text("بلا فعل") }\n'),
    ("A4", "فعلين بيتنافسوا في نفس النطاق", "append", A + "/Screens.kt",
     '\nval canaryTwoCta = ScreenDef("canary_two_cta", "كاناري ٢", { "كاناري" }) { Column { ZadFilledButton({ }) { Text("أ") }; ZadFilledButton({ }) { Text("ب") } } }\n'),
    ("A4", "فعل بطل معلن مش موجود في كود الشاشة", "replace", "tools/HERO_ACTIONS.tsv",
     ("prayerWeek|read|", "prayerWeek|one:zzz_not_in_code|كاناري")),
    ("A5", "حالة فاضية بلا خطوة تالية", "append", A + "/Books.kt",
     '\n@Composable\nprivate fun canaryDeadEnd() { ZadListState(count = 0) { } }\n'),
    ("A5", "حالة خطأ بلا إعادة محاولة", "append", A + "/Books.kt",
     '\n@Composable\nprivate fun canaryNoRetry() { ZadStateView(ZadStateKind.ERROR, content = { Text("كاناري") }) }\n'),
    ("A5", "المكوّن المشترك بيمرّر action = null في EMPTY", "replace", A + "/ZadStates.kt",
     ("action = emptyAction ?: retry,", "action = null,")),
    ("A5", "هدف تنقّل مش مسجّل كشاشة (ضغطة بتروح لمكان فاضي)", "append", A + "/Books.kt",
     '\nfun canaryDeadTarget() { Nav.go("canary_no_such_screen", 0) }\n'),
    ("A6", "إذن عند الإقلاع", "append", A + "/AdhkarScreen.kt",
     '\n@Composable\nprivate fun canaryStartupPerm() { LaunchedEffect(Unit) { askNotif.launch("android.permission.POST_NOTIFICATIONS") } }\n'),
    ("A6", "طلب إذن بلا سبب عربي مكتوب", "append", A + "/AdhanPrefs.kt",
     '\nprivate fun canaryPermNoReason(perm: Any) { perm.launch("android.permission.POST_NOTIFICATIONS") }\n'),
    ("A7", "حركة لانهائية + مدة مكتوبة بالإيد", "append", A + "/AdhkarScreen.kt",
     '\n@Composable\nprivate fun canaryInfinite() { val t = rememberInfiniteTransition(); animateFloatAsState(1f, tween(999)) }\n'),
    ("A7", "قياس جهاز حقيقي: انتقال p95 = 180ms (لازم FAIL)", "replace", "RESULTS/motion.json",
     ('"device_measured": false', '"device_measured": true'), "fail",
     '"transitions": {}', '"transitions": {"screen": {"frames": 30, "p95_ms": 180.0, "max_ms": 220.0, "dropped": 4}}'),
    ("A7", "قياس جهاز حقيقي: انتقال p95 = 60ms (لازم PASS)", "replace", "RESULTS/motion.json",
     ('"device_measured": false', '"device_measured": true'), "pass",
     '"transitions": {}', '"transitions": {"screen": {"frames": 30, "p95_ms": 60.0, "max_ms": 90.0, "dropped": 0}}'),
    ("A8", "أيقونة بلا وصف", "append", A + "/AdhkarScreen.kt",
     '\n@Composable\nprivate fun canaryIcon() { IconV2(VIcon.HOME, Color.Red) }\n'),
    ("A8", "contentDescription = null", "append", A + "/AdhkarScreen.kt",
     '\n@Composable\nprivate fun canaryCdNull() { Box(Modifier.contentDescription = null) { Text("كاناري") } }\n'),
    ("A8", "نص بمقاس dp ثابت", "append", A + "/AdhkarScreen.kt",
     '\n@Composable\nprivate fun canaryFixedText() { Text("كاناري", fontSize = dpx(12f)) }\n'),
    ("A8", "سقف تكبير الأدوار ناقص", "replace", A + "/DesignSpec.kt",
     ("floatArrayOf(1.80f, 1.70f, 1.60f, 1.40f, 1.25f, 1.15f, 1.30f)", "floatArrayOf(1.80f, 1.70f)")),
]


def planted(view, op, rel, payload, extra=None):
    v = dict(view)
    if op == "append":
        v[rel] = v[rel] + payload
    elif op == "replace":
        old, new = payload
        assert old in v[rel], "مش لاقي النص المطلوب استبداله في " + rel
        v[rel] = v[rel].replace(old, new, 1)
        if extra:
            o2, n2 = extra
            assert o2 in v[rel], "مش لاقي النص التاني في " + rel
            v[rel] = v[rel].replace(o2, n2, 1)
    elif op == "drop":
        v.pop(rel, None)
    return v


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    view = a8.load(root)
    clean = {gid: fn(view) for gid, name, fn in a8.GATES}
    print("%-3s %-52s %-14s %s" % ("#", "القاعدة الفرعية", "نظيف", "بعد زرع العطل"))
    blind = []
    for case in CASES:
        gid, label, op, rel, payload = case[:5]
        expect = case[5] if len(case) > 5 else "fail"
        extra = (case[6], case[7]) if len(case) > 7 else None
        v = planted(view, op, rel, payload, extra)
        verdict, summary, stats, bad = dict((g[0], g[2]) for g in a8.GATES)[gid](v)
        c0 = clean[gid][2]["violations"] if "violations" in clean[gid][2] else clean[gid][0] == "FAIL"
        n0 = len(clean[gid][3])
        n1 = len(bad)
        if expect == "pass":
            caught = (verdict == "PASS")
        else:
            caught = (verdict == "FAIL") or (n1 > n0)
        print("%-3s %-52s %-14s %s" % (gid, label[:52], "%s (%d)" % (clean[gid][0], n0),
                                       "%s (%d) %s" % (verdict, n1, "مسك ✓" if caught else "عدّى ✗ عميا")))
        if not caught:
            blind.append((gid, label))
    print()
    print("قواعد فرعية مزروعة: %d · مسكوها: %d · عدّت عميا: %d" % (len(CASES), len(CASES) - len(blind), len(blind)))
    for gid, label in blind:
        print("  ✗ عميا: %s — %s" % (gid, label))


if __name__ == "__main__":
    main()
