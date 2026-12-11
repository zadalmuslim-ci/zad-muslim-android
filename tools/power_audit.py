#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""قِيَم استهلاك الطاقة مقيسة من الشجرة — مصدر واحد للأرقام اللي في التقرير وللبوابة G77.

ليه ملف تاني غير AlarmPlan.kt؟ لأن الرقم اللي بيتكتب في تقرير وبيتقاس من نفس الكود اللي بيحسبه
مش دليل. هنا الأرقام بتستخرج من **نص الشجرة** (المانيفست + إعلان الصلوات + صفوف الخطة + مواضع
التسليح)، والبوابة بتقارنها ببعضها: صف بيقول «غير دقيق» ومصدره بينادي المسار الدقيق = فشل.

اللي بيقيسه:
  · عدد الإيقاظات في اليوم/الساعة/الأسبوع، ومفصولة دقيق/غير دقيق.
  · كل موضع بيسجّل منبّه، وبأي مسار، وكل قد إيه.
  · الصلاحيات والمكوّنات اللي بتوقّظ التطبيق، وفترة تحديث الودجت.
  · غياب أي شغل خلفي تاني: خدمات، JobScheduler، WorkManager، WakeLock، مؤقّتات.
  · مستويات compileSdk/targetSdk، وتوافق المنبّه الدقيق مع أندرويد ١٣+، وedge-to-edge.

الاستخدام:
    python3 tools/power_audit.py <tree>            # جدول مقروء
    python3 tools/power_audit.py <tree> --json     # نفس الأرقام للبرامج
"""
import json
import os
import re
import sys

MAIN_SRC = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")
MANIFEST = os.path.join("app", "src", "main", "AndroidManifest.xml")
WIDGET_XML = os.path.join("app", "src", "main", "res", "xml", "widget_zad_info.xml")
BUILD_GRADLE = os.path.join("app", "build.gradle.kts")

# الشغل الخلفي التاني: أي واحد من دول موجود في الكود = استهلاك مش مبرر.
BANNED = (
    "PeriodicWorkRequest", "WorkManager", "JobScheduler", "JobService",
    "newWakeLock", "PARTIAL_WAKE_LOCK", "startForeground(", "startForegroundService(",
    "setRepeating(", "setInexactRepeating(", "setAlarmClock(",
    "java.util.Timer", "TimerTask", "scheduleAtFixedRate", "scheduleWithFixedDelay",
    # 2026-12-11: الممنوع هو الجدولة الدورية بأسمائها، مش اسم صنف Handler. `main.post { }` مرة واحدة
    # (رديفة TextToSpeech من خيط الـbinder للـmain) مش مؤقت ولا استهلاك في الخلفية.
    "postDelayed(", "sendMessageDelayed(", "sendMessageAtTime(", "postAtTime(", "HandlerThread",
)

# واجهات حديثة: (الرمز, أقل API) — لازم يكون جوّه دالة فيها فحص Build.VERSION.SDK_INT.
MODERN = (
    ("canScheduleExactAlarms", 31),
    ("createNotificationChannel", 26),
    ("NotificationChannel(", 26),
    ("isPowerSaveMode", 21),
    ("setExactAndAllowWhileIdle", 23),
    ("setAndAllowWhileIdle", 23),
)


def rd(p):
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def code_only(t):
    """التعليقات مش تنفيذ: تعليق بيقول «ممنوع WakeLock» مش مخالفة."""
    t = re.sub(r'/\*.*?\*/', '', t, flags=re.S)
    return "\n".join(re.sub(r'//.*$', '', l) for l in t.splitlines())


def strip_strings(t):
    t = re.sub(r'""".*?"""', '""', t, flags=re.S)
    return re.sub(r'"(?:[^"\\\n]|\\.)*"', '""', t)


def fun_blocks(t):
    """(اسم, جسم) لكل دالة — بمطابقة الأقواس، عشان فحص «الواجهة محمية بفحص إصدار» يبقى داخل الدالة."""
    out = []
    for m in re.finditer(r'fun\s+([A-Za-z_]\w*)\s*\(', t):
        i = t.find("{", m.end())
        if i < 0:
            continue
        depth = 0
        j = i
        while j < len(t):
            if t[j] == '{':
                depth += 1
            elif t[j] == '}':
                depth -= 1
                if depth == 0:
                    break
            j += 1
        out.append((m.group(1), t[i:j + 1]))
    return out


def kt_files(root):
    base = os.path.join(root, MAIN_SRC)
    if not os.path.isdir(base):
        return []
    return sorted(os.path.join(base, f) for f in os.listdir(base) if f.endswith(".kt"))


def facts(root):
    man = rd(os.path.join(root, MANIFEST))
    perms = re.findall(r'uses-permission[^>]*android:name="([^"]+)"', man)
    receivers = [m.group(1) for m in re.finditer(r'<receiver[^>]*android:name="([^"]+)"([^>]*)>', man)
                 if 'tools:node="remove"' not in m.group(2)]
    services = len(re.findall(r'<service', man))
    providers = len(re.findall(r'<provider', man))

    widget = rd(os.path.join(root, WIDGET_XML))
    period = re.search(r'updatePeriodMillis="(\d+)"', widget)
    widget_period = int(period.group(1)) if period else -1

    gradle = rd(os.path.join(root, BUILD_GRADLE))

    def gv(k):
        m = re.search(r'\b' + k + r'\s*=\s*(\d+)', gradle)
        return int(m.group(1)) if m else -1

    min_sdk = gv("minSdk")

    files = kt_files(root)
    sources = {os.path.basename(p): code_only(rd(p)) for p in files}
    sources_ns = {k: strip_strings(v) for k, v in sources.items()}

    prayers = re.search(r'val PRAYERS\s*=\s*listOf\(([^)]*)\)', sources.get("PrayerAlarms.kt", ""))
    prayer_count = len(re.findall(r'"[a-z]+"', prayers.group(1))) if prayers else 0

    # صفوف الخطة: صلاة كل ٢٤ ساعة، وتذكير الجمعة كل ١٦٨.
    plan = sources.get("BatteryAudit.kt", "")
    friday_h = re.search(r'Row\("friday",\s*([0-9.]+)', plan)
    friday_every = float(friday_h.group(1)) if friday_h else 0.0
    # مكتوب صريح `exact = false` على صف الجمعة = غير دقيق. غياب العلامة = دقيق (الافتراضي في Row).
    friday_exact = re.search(r'Row\("friday"[^)]*exact\s*=\s*false', plan) is None

    # مواضع التسليح: مين بينادي أي مسار.
    callers = {"exact": [], "inexact": []}
    for name, t in sources_ns.items():
        if name == "AlarmScheduler.kt":
            continue
        if "AlarmScheduler.scheduleOnce(" in t:
            callers["exact"].append(name)
        if "AlarmScheduler.scheduleInexact(" in t:
            callers["inexact"].append(name)
    others = [n for n, t in sources_ns.items()
              if n != "AlarmScheduler.kt" and ("AlarmManager." in t or "setExactAndAllowWhileIdle" in t
                                               or "setAndAllowWhileIdle" in t)]

    banned = []
    for name, t in sources_ns.items():
        for b in BANNED:
            if b in t:
                banned.append(name + ":" + b)

    # الواجهات الحديثة: كل واحدة لازم تكون داخل دالة فيها فحص إصدار، إلا لو الـAPI بتاعها
    # أقدم من minSdk أصلًا (ساعتها الفحص مالوش معنى، ووجود API أحد من minSdk مستحيل).
    modern = []
    for name, t in sources_ns.items():
        for sym, api in MODERN:
            if sym not in t or api <= min_sdk:
                continue
            guarded = any(sym in body and "Build.VERSION.SDK_INT" in body for _, body in fun_blocks(t))
            modern.append({"file": name, "symbol": sym, "api": api, "guarded": guarded})

    main_activity = sources.get("MainActivity.kt", "")
    per_day = prayer_count + (24.0 / friday_every if friday_every else 0.0)
    exact_per_day = prayer_count + ((24.0 / friday_every) if (friday_every and friday_exact) else 0.0)
    inexact_per_day = per_day - exact_per_day

    return {
        "prayers": prayer_count,
        "friday_every_hours": friday_every,
        "friday_exact": friday_exact,
        "per_day": round(per_day, 4),
        "exact_per_day": round(exact_per_day, 4),
        "inexact_per_day": round(inexact_per_day, 4),
        "per_hour": round(per_day / 24.0, 4),
        "exact_per_hour": round(exact_per_day / 24.0, 4),
        "per_week": round(per_day * 7.0, 2),
        "per_year": round(per_day * 365.0, 1),
        "callers_exact": sorted(callers["exact"]),
        "callers_inexact": sorted(callers["inexact"]),
        "alarm_outside_scheduler": sorted(others),
        "receivers": receivers,
        "services": services,
        "providers": providers,
        "permissions": sorted(p.rsplit(".", 1)[-1] for p in perms),
        "widget_period_ms": widget_period,
        "banned": sorted(banned),
        "modern_unguarded": [m for m in modern if not m["guarded"]],
        "modern_count": len(modern),
        "compile_sdk": gv("compileSdk"),
        "target_sdk": gv("targetSdk"),
        "min_sdk": min_sdk,
        "use_exact_alarm": any(p.endswith("USE_EXACT_ALARM") for p in perms),
        "schedule_exact_alarm_max_sdk": (re.search(r'SCHEDULE_EXACT_ALARM"[^>]*maxSdkVersion="(\d+)"', man) or [None, None])[1],
        "edge_to_edge": "enableEdgeToEdge(" in main_activity and "windowInsetsPadding(WindowInsets.safeDrawing)" in main_activity,
    }


def audit(root):
    """بنود البوابة G77: (اسم, ok, القيمة المقيسة)."""
    f = facts(root)
    out = []
    out.append(("energy_exact_only_prayers",
                f["prayers"] > 0 and f["exact_per_day"] == float(f["prayers"]),
                "%s إيقاظ دقيق/يوم مقابل %s صلوات (تذكير الجمعة %s)"
                % (f["exact_per_day"], f["prayers"], "دقيق" if f["friday_exact"] else "غير دقيق")))
    out.append(("energy_daily_cap", f["per_day"] <= 6.0, "%s إيقاظ/يوم، السقف ٦" % f["per_day"]))
    out.append(("energy_no_other_background", not f["banned"], "ممنوعات موجودة: %s" % (f["banned"][:4] or "لا شيء")))
    out.append(("energy_one_scheduler", not f["alarm_outside_scheduler"],
                "تسليح خارج AlarmScheduler: %s" % (f["alarm_outside_scheduler"][:4] or "لا شيء")))
    out.append(("energy_no_service", f["services"] == 0 and f["providers"] == 0,
                "خدمات=%d مزوّدات=%d" % (f["services"], f["providers"])))
    bad_perm = [p for p in f["permissions"] if p in ("WAKE_LOCK", "INTERNET") or p.startswith("FOREGROUND_SERVICE")]
    out.append(("energy_no_wakelock_permission", not bad_perm, "صلاحيات ممنوعة: %s" % (bad_perm or "لا شيء")))
    out.append(("energy_widget_no_timer", f["widget_period_ms"] == 0,
                "updatePeriodMillis=%d" % f["widget_period_ms"]))
    out.append(("energy_modern_apis_guarded", not f["modern_unguarded"],
                "%d واجهة حديثة، غير محمية: %s" % (f["modern_count"], f["modern_unguarded"][:3] or "لا شيء")))
    out.append(("compat_sdk_levels", f["compile_sdk"] == 36 and f["target_sdk"] == 36 and f["min_sdk"] == 24,
                "compileSdk=%d targetSdk=%d minSdk=%d" % (f["compile_sdk"], f["target_sdk"], f["min_sdk"])))
    out.append(("compat_exact_alarm_permission", f["use_exact_alarm"] and f["schedule_exact_alarm_max_sdk"] == "32",
                "USE_EXACT_ALARM=%s SCHEDULE_EXACT_ALARM maxSdkVersion=%s"
                % (f["use_exact_alarm"], f["schedule_exact_alarm_max_sdk"])))
    out.append(("compat_edge_to_edge", f["edge_to_edge"],
                "enableEdgeToEdge + بطانة safeDrawing على الجذر" if f["edge_to_edge"] else "edge-to-edge مش متعامل معاه"))
    return out


def render(f):
    rows = [
        ("الصلوات المجدولة", "%d" % f["prayers"]),
        ("إيقاظات/يوم", "%s  (دقيق %s · غير دقيق %s)" % (f["per_day"], f["exact_per_day"], f["inexact_per_day"])),
        ("إيقاظات/ساعة", "%s  (دقيق %s)" % (f["per_hour"], f["exact_per_hour"])),
        ("إيقاظات/أسبوع", "%s" % f["per_week"]),
        ("إيقاظات/سنة", "%s" % f["per_year"]),
        ("مين بيسجّل — دقيق", " · ".join(f["callers_exact"]) or "لا شيء"),
        ("مين بيسجّل — غير دقيق", " · ".join(f["callers_inexact"]) or "لا شيء"),
        ("تذكير الجمعة", "كل %s ساعة · %s" % (f["friday_every_hours"], "دقيق" if f["friday_exact"] else "غير دقيق")),
        ("تسليح خارج AlarmScheduler", " · ".join(f["alarm_outside_scheduler"]) or "لا شيء"),
        ("مستقبلات معلنة", " · ".join(f["receivers"]) or "لا شيء"),
        ("خدمات/مزوّدات", "%d / %d" % (f["services"], f["providers"])),
        ("صلاحيات", " · ".join(f["permissions"])),
        ("فترة تحديث الودجت", "%d ms" % f["widget_period_ms"]),
        ("شغل خلفي ممنوع", " · ".join(f["banned"]) or "لا شيء"),
        ("واجهات حديثة محمية", "%d كلها محمية" % f["modern_count"] if not f["modern_unguarded"]
            else "%d، غير محمي: %s" % (f["modern_count"], f["modern_unguarded"])),
        ("compileSdk/targetSdk/minSdk", "%d / %d / %d" % (f["compile_sdk"], f["target_sdk"], f["min_sdk"])),
        ("USE_EXACT_ALARM / SCHEDULE maxSdk", "%s / %s" % (f["use_exact_alarm"], f["schedule_exact_alarm_max_sdk"])),
        ("edge-to-edge", "نعم" if f["edge_to_edge"] else "لا"),
    ]
    w = max(len(k) for k, _ in rows)
    lines = ["%-*s  %s" % (w, k, v) for k, v in rows]
    return "\n".join(lines)


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(2)
    tree = sys.argv[1]
    f = facts(tree)
    if "--json" in sys.argv:
        print(json.dumps({"facts": f, "audit": [{"name": n, "ok": o, "value": v} for n, o, v in audit(tree)]},
                         ensure_ascii=False, indent=2))
    else:
        print(render(f))
        print()
        for n, ok, v in audit(tree):
            print(("PASS " if ok else "FAIL ") + n + " — " + v)
    sys.exit(0 if all(o for _, o, _ in audit(tree)) else 1)
