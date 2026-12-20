#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""ينشر إثبات استرجاع النسخة في `RESULTS/backup_restore.json` اللي بوابة G622 بتقراه.

الملف جاي من `BackupRestoreProofTest` على جهاز/محاكي (بيكتبه في مجلد التطبيق الخارجي)،
وبيتسحب بالـ`adb pull`. المولّد ده بيفحص الشكل قبل ما يكتب: ٧ أقسام، كل قسم `before` و`after`،
`before > 0` (صفر = MISSING مش نجاح)، و`before == after`. أي مخالفة ⇒ rc=1 ومفيش كتابة.

الاستخدام:
    tools/backup_restore_publish.py <backup_restore.json> [--device]
"""
import datetime
import json
import os
import sys

SECTIONS = ("reading", "hifz", "khatma", "prayer", "settings", "notes", "readers", "userdata")


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 2
    src = argv[1]
    device = "--device" in argv
    try:
        d = json.load(open(src, encoding="utf-8"))
    except BaseException as e:
        print("FAIL: الملف مش JSON صالح (%s): %s" % (e.__class__.__name__, src))
        return 1
    missing = [k for k in SECTIONS if k not in d]
    if missing:
        print("FAIL: أقسام مش مقاسة: " + " · ".join(missing))
        return 1
    zero = [k for k in SECTIONS if not (isinstance(d[k], dict) and d[k].get("before"))]
    if zero:
        print("FAIL: أقسام بعدّ صفر قبل التصدير (صفر = MISSING مش نجاح): " + " · ".join(zero))
        return 1
    drift = ["%s %s→%s" % (k, d[k]["before"], d[k].get("after")) for k in SECTIONS
             if d[k].get("before") != d[k].get("after")]
    if drift:
        print("FAIL: أقسام ما رجعتش زي ما كانت: " + " · ".join(drift))
        return 1
    out = {"measured_at": datetime.datetime.now().strftime("%Y-%m-%dT%H:%M:%S"),
           "source": os.path.basename(src),
           "device_measured": device,
           "sections": len(SECTIONS)}
    out.update({k: {"before": d[k]["before"], "after": d[k]["after"]} for k in SECTIONS})
    os.makedirs("RESULTS", exist_ok=True)
    open(os.path.join("RESULTS", "backup_restore.json"), "w", encoding="utf-8").write(
        json.dumps(out, ensure_ascii=False, indent=2) + "\n")
    print("WROTE RESULTS/backup_restore.json · أقسام=%d · جهاز=%s" % (len(SECTIONS), device))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
