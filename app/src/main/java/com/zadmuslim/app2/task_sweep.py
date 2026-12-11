#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""سجل مهام الأدوات (2026-12-10) — نفس فكرة `OpLedger` في التطبيق، على نفس الصيغة (TSV):

    B<TAB>معرّف<TAB>الاسم<TAB>وقت_البداية_ms
    E<TAB>معرّف<TAB>1|0<TAB>وقت_النهاية_ms

كل مهمة طويلة بتتكتب **قبل** ما تبدأ. المهمة اللي بتبدأ ومتقفلش (اتقتل العملية · timeout · Ctrl-C)
بتبان في `--sweep` كـ«مهجورة» وبتتقفل بسجل فاشل عشان ما تتكررش كل مرة.

    python3 tools/task_sweep.py --begin build -- ./gradlew assembleDebug
    python3 tools/task_sweep.py --sweep            # يطبع المفتوح والمهجور ويقفل المهجور
    python3 tools/task_sweep.py --sweep --json
    python3 tools/task_sweep.py --list             # كل السجل زي ما هو

خروج `--sweep` = 1 لو فيه مهام مهجورة أو مفتوحة، 0 لو مفيش. «مفيش سجل» ≠ «مفيش مهام»:
لو الملف مش موجود بيقول «غير مقيس» ويرجع 0 لأنه ما فيش مهمة اتبدت أصلًا في المسار ده.
"""
import json
import os
import subprocess
import sys
import time

LEDGER = os.path.join("RESULTS", "tasks.tsv")


def _path(root):
    return os.path.join(root, LEDGER)


def _lines(root):
    p = _path(root)
    if not os.path.isfile(p):
        return []
    with open(p, encoding="utf-8", errors="replace") as f:
        return [l.rstrip("\n") for l in f if l.strip()]


def _append(root, line):
    os.makedirs(os.path.join(root, "RESULTS"), exist_ok=True)
    p = _path(root)
    old = _lines(root)
    if len(old) >= 400:
        old = old[-399:]
    with open(p, "w", encoding="utf-8") as f:
        f.write("\n".join(old + [line]) + "\n")


def _open(root):
    out = {}
    for l in _lines(root):
        p = l.split("\t")
        if len(p) < 4:
            continue
        try:
            mid, ms = p[1], int(p[3])
        except ValueError:
            continue
        if p[0] == "B":
            out[mid] = (p[2], ms)
        else:
            out.pop(mid, None)
    return out


def sweep(root):
    t0 = time.time()
    op = _open(root)
    now = int(time.time() * 1000)
    abandoned, open_now = [], []
    for mid, (name, ms) in op.items():
        # اللي بدأ قبل ٢٤ ساعة ومقفلش: صاحبه مش شغال — مهجور.
        if now - ms > 24 * 3600 * 1000:
            abandoned.append({"id": mid, "name": name, "started_ms": ms})
            _append(root, "E\t%s\t0\t%d" % (mid, now))
        else:
            open_now.append({"id": mid, "name": name, "started_ms": ms})
    begun = sum(1 for l in _lines(root) if l.startswith("B\t"))
    return {"measured": os.path.isfile(_path(root)), "ledger": LEDGER, "begun": begun,
            "open": open_now, "abandoned": abandoned, "ms": int((time.time() - t0) * 1000)}


def main(argv):
    root = os.path.abspath(".")
    as_json = "--json" in argv
    if "--list" in argv:
        for l in _lines(root):
            print(l.replace("\t", " | "))
        return 0
    if "--sweep" in argv:
        s = sweep(root)
        if as_json:
            print(json.dumps(s, ensure_ascii=False, indent=1))
        elif not s["measured"]:
            print("غير مقيس: مفيش سجل مهام (%s) — ولا مهمة اتسجلت في المسار ده" % LEDGER)
        else:
            print("%s مهام الأدوات — بدأت=%d · مفتوحة=%d · مهجورة=%d · المسح=%d ms" % (
                "FAIL" if (s["abandoned"] or s["open"]) else "PASS", s["begun"], len(s["open"]), len(s["abandoned"]), s["ms"]))
            for a in s["abandoned"][:10]:
                print("  مهجورة: %s" % a["name"])
            for o in s["open"][:10]:
                print("  مفتوحة: %s" % o["name"])
        return 1 if (s["abandoned"] or s["open"]) else 0
    if "--begin" in argv:
        i = argv.index("--begin")
        name = argv[i + 1] if len(argv) > i + 1 else "?"
        mid = str(int(time.time() * 1000000))
        _append(root, "B\t%s\t%s\t%d" % (mid, name.replace("\t", " ")[:60], int(time.time() * 1000)))
        rest = argv[i + 2:]
        if rest and rest[0] == "--":
            rest = rest[1:]
        if not rest:
            print(mid)
            return 0
        rc = 1
        try:
            rc = subprocess.call(rest)
        finally:
            _append(root, "E\t%s\t%d\t%d" % (mid, 1 if rc == 0 else 0, int(time.time() * 1000)))
        return rc
    print(__doc__)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
