#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة: إذن وقت التشغيل يتطلب في لحظته، مش عند أول فتح.
بتفشل لو POST_NOTIFICATIONS اتبعت من جوه LaunchedEffect(Unit) (أول تركيب للتطبيق).
Usage: python3 zad_perm_gate.py <tree>
"""
import os, re, sys

PERMS = ["POST_NOTIFICATIONS", "USE_EXACT_ALARM", "SCHEDULE_EXACT_ALARM",
         "RECEIVE_BOOT_COMPLETED", "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_MEDIA_PLAYBACK"]

def main():
    tree = sys.argv[1] if len(sys.argv) > 1 else "."
    man = open(os.path.join(tree, "app/src/main/AndroidManifest.xml"), encoding="utf-8").read()
    print("== المعلن في المانيفست ==")
    for p in PERMS:
        print("  %-34s %s" % (p, "معلن" if ("android.permission." + p) in man else "غايب"))

    app = os.path.join(tree, "app/src/main")
    launches, first_open = [], []
    for root, _, files in os.walk(app):
        for f in files:
            if not f.endswith(".kt"): continue
            p = os.path.join(root, f); lines = open(p, encoding="utf-8", errors="replace").read().splitlines()
            for i, line in enumerate(lines):
                if re.search(r"\.launch\(\s*\"?android\.permission|\.launch\(NotificationGate\.PERMISSION", line):
                    launches.append((f, i + 1, line.strip()[:80]))
                    # جوه LaunchedEffect(Unit)؟
                    depth = 0
                    for j in range(i - 1, max(0, i - 25), -1):
                        if "LaunchedEffect(Unit)" in lines[j]: depth = 1; break
                        if re.match(r"^\s*(fun |@Composable)", lines[j]): break
                    if depth: first_open.append((f, i + 1))
    print("== طلبات إذن وقت تشغيل ==")
    for f, ln, s in launches: print("  %s:%d  %s" % (f, ln, s))
    print("== النتيجة ==")
    print("  طلبات عند أول فتح: %d (المسموح 0)" % len(first_open))
    if first_open:
        for f, ln in first_open: print("  FAIL %s:%d بيتطلب من LaunchedEffect(Unit) — قبل أي نية من المستخدم" % (f, ln))
        return 1
    print("PASS"); return 0

sys.exit(main())
