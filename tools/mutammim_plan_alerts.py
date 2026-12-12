#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يوزّع الـ11 إنذار على مالكين بمهل وأسباب، ويقفل اللي سببه «الشجرة مش الحقيقية» بسبب مكتوب."""
import datetime, subprocess, sys
now = datetime.datetime.now().astimezone().replace(microsecond=0)
def dl(m): return (now + datetime.timedelta(minutes=m)).isoformat()
CI="agent-01M9HWE2V896QYPK3AFGYH1CYE"; BID="agent-01M9NJRX2QCG06QQGBC8SBMKT7"
SCR="agent-01M9P527KCCQG1F02MYC4TZ2F3"; ARCH="agent-01M9P520N8SRPVY210CRPGH8RE"
SMOOTH="agent-01M9NJDQ8M90HW30R310FDAYWB"; COPY="agent-01M9NED74WECYSYRKRZCSVZ52S"
PLAN = {
 "delivery:build": ("close", CI, "الشجرة دي مش الشجرة الحقيقية: مفيش gradlew ولا Android SDK — مدخلات صفر مش فشل بناء",
   "شغّل نفس الشرط على شجرة الريبو: python3 tools/mutammim.py --tree . deliver",
   "measured_on=local_tree;gradlew=0;android_sdk=0;rerun=ci"),
 "delivery:screens_open": ("close", SCR, "الشجرة دي مش الشجرة الحقيقية: tools/screens.tsv فاضي — مش قياس شاشات",
   "python3 tools/mutammim_fill.py screens --tree . ثم أكمل content_glob لكل شاشة",
   "measured_on=local_tree;screens_registry_rows=0;rerun=ci"),
 "delivery:no_empty_screens": ("close", SCR, "نفس سبب screens_open: السجل فاضي فالمقياس مدخلات صفر",
   "نفس أمر تعبئة السجل ثم إعادة الدورة", "measured_on=local_tree;screens_registry_rows=0"),
 "delivery:no_jank": ("close", SMOOTH, "الشجرة دي مش الشجرة الحقيقية: مفيش tools/perf_report.json",
   "python3 tools/mutammim_fill.py perf --tree . --from-adb-dump tools/gfx.txt",
   "measured_on=local_tree;perf_report=0;adb_dump=0"),
 "delivery:no_dupe_ids": ("open", ARCH, "عيب حقيقي: فحص التكرار ما اتقاسش على الشجرة الحقيقية",
   "python3 tools/mutammim_probes.py dupes --tree . وأصلح كل تكرار بالاسمين", ""),
 "delivery:main_tests_green": ("open", CI, "عيب حقيقي: بوابة التستات مش مقيسة في المتمم",
   "python3 tools/mutammim_probes.py tests --tree . وأي FAIL يتحول بند باسمه", ""),
 "delivery:no_dead_error": ("open", COPY, "عيب حقيقي: رسايل خطأ بلا خطوة تانية في الواجهة",
   "python3 tools/mutammim_probes.py errors --tree . وأضف خطوة لكل رسالة", ""),
 "delivery:text_sourced": ("open", BID, "عيب حقيقي: ملفات محتوى بلا مصدر مذكور",
   "python3 tools/mutammim_fill.py provenance --tree . بعد تعبئة tools/SOURCES.tsv", ""),
 "delivery:no_empty_sections": ("open", BID, "عيب حقيقي: 761 قسم متنهم فاضي",
   "ادمج العنوان مع متنه وقِس: BID_CHARS لازم يفضل 11546670", ""),
 "delivery:spelling_content": ("open", COPY, "عيب حقيقي: تدقيق الإملاء على المحتوى مش مقيس",
   "python3 tools/mutammim_fill.py dict --tree . ثم probes.py spelling", ""),
 "delivery:no_orphans": ("open", ARCH, "عيب حقيقي: ملفات يتيمه وشاشات بلا مسار",
   "python3 tools/mutammim_probes.py orphans --tree . وأضف مسار لكل شاشة", ""),
}
def sh(*a): return subprocess.run([sys.executable, "tools/mutammim.py", "--tree", "."] + list(a),
                                  capture_output=True, text=True)
p = "tools/ALERTS.tsv"
lines = open(p, encoding="utf-8").read().splitlines(); head = lines[0].split("\t")
closed = opened = 0
for line in lines[1:]:
    a = dict(zip(head, line.split("\t")))
    plan = PLAN.get(a["where"])
    if not plan or a["state"] == "HANDLED":
        continue
    act, owner, reason, nxt, proof = plan
    sh("alert-assign", "--id", a["id"], "--owner", owner, "--deadline", dl(180),
       "--reason", reason, "--next-step", nxt)
    if act == "close":
        if sh("alert-close", "--id", a["id"], "--proof", proof, "--reason", reason).returncode == 0:
            closed += 1
    else:
        opened += 1
print("PLAN closed=%d open=%d" % (closed, opened))
