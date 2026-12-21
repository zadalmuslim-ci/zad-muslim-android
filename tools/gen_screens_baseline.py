#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يعيد توليد `tools/SCREENS_BASELINE.tsv` **بعمود حالة** — من غير ما يمسح تاريخ أي شاشة.

قاعدة 2026-12-12 (قرار الأب): مفيش سطر بيتشال من سجل قياس — بيتعلّم. فالجدول المجمّد (634 id من
`GEN_ENTRIES` على ffa958b) بيفضل زي ما هو، وبيتضاف عليه:

  · **status**: `ACTIVE` = الـid لسه بيتفتح (في `GEN_ENTRIES` أو شاشة يدوية أو `ScreenSpec`)،
    `REMOVED` = الـid مش في الشجرة خلاص.
  · **removed_reason**: السبب بالنص من `tools/SCREENS_REMOVED.tsv`.
  · **removed_ref**: سطر السبب في `tools/SCREENS_REMOVED.tsv` (`tools/SCREENS_REMOVED.tsv:<n>`).

سطر `REMOVED` بلا سبب مكتوب = خطأ (الأداة بتفشل)، عشان الإزالة ما تبقاش صامتة.
وسطر في سجل الإزالة لشاشة مش في الجدول بيتضاف للجدول كـ`REMOVED` (مش بيتشال من السجل).

    python3 tools/gen_screens_baseline.py <tree>          # قراءة فقط (افتراضي)
    python3 tools/gen_screens_baseline.py <tree> --write  # كتابة البيسلاين
"""
import glob
import os
import re
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ktsrc

BASE = os.path.join("tools", "SCREENS_BASELINE.tsv")
REMOVED = os.path.join("tools", "SCREENS_REMOVED.tsv")
AP = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")

HEADER_NOTE = ("# أعمدة 2026-12-12: الاسم\tالـprobe\tالحالة (ACTIVE|REMOVED)\tسبب الإزالة\tسطر السبب — "
               "السطور ما بتتشالش، بتتعلّم. التوليد: tools/gen_screens_baseline.py")


def stamp(root):
    """سطر الختم: من أي كوميت اتولّدت اللقطة، وأي معرّف اتضاف بعدها مش هنا.

    السبب (main، ٢١ ديسمبر ٢٠٢٦): السجل اتقرا كأنه الحاضر، و`tarbiya` فضل `REMOVED` وهو شغّال —
    لقطة بلا تاريخ بتدّي انطباع كاذب. الختم بيخلّي حدود الوثيقة مقروءة.
    """
    import subprocess, datetime
    try:
        sha = subprocess.check_output(["git", "-C", root, "rev-parse", "--short", "HEAD"],
                                      stderr=subprocess.DEVNULL).decode().strip()
    except Exception:
        sha = "unknown"
    day = datetime.date.today().isoformat()
    return "# اللقطة دي من %s يوم %s — أي معرّف اتضاف بعد كده مش هنا" % (sha, day)


def read_base(root):
    p = os.path.join(root, BASE)
    head, rows = [], []
    for line in open(p, encoding="utf-8").read().split("\n"):
        if not line.strip():
            continue
        if line.startswith("#"):
            head.append(line)
            continue
        f = line.split("\t")
        rows.append((f[0].strip(), f[1].strip() if len(f) > 1 else "-"))
    return head, rows


def read_removed(root):
    p = os.path.join(root, REMOVED)
    out = {}
    for i, line in enumerate(open(p, encoding="utf-8").read().split("\n"), 1):
        if not line.strip() or line.startswith("#"):
            continue
        f = line.split("\t")
        out[f[0].strip()] = (f[1].strip() if len(f) > 1 else "", i)
    return out


def live_ids(root):
    gen = ktsrc.read(os.path.join(root, AP, "Gen713.kt"))
    ids = set(re.findall(r'GenEntry\("([^"]+)"', gen))
    screens = ktsrc.read(os.path.join(root, AP, "Screens.kt"))
    ids |= set(re.findall(r'ScreenDef\(\s*"([A-Za-z0-9_]+)"', screens))
    ids |= set(re.findall(r'SpecRegistry\.of\(\s*"([A-Za-z0-9_]+)"', screens))
    for p in glob.glob(os.path.join(root, AP, "*.kt")):
        t = ktsrc.read(p)
        ids |= set(re.findall(r'ScreenSpec\(\s*\n?\s*id\s*=\s*"([A-Za-z0-9_]+)"', t))
    return ids


def main(argv):
    root = os.path.abspath(argv[1] if len(argv) > 1 and not argv[1].startswith("-") else ".")
    # 2026-12-12: كان `--dry` هو اللي بيمنع الكتابة ⇒ التشغيل العادي بيكتب. الفعل الخطير محتاج كلمة صريحة.
    write = "--write" in argv
    dry = not write
    head, rows = read_base(root)
    removed = read_removed(root)
    live = live_ids(root)

    seen = {i for i, _ in rows}
    added = 0
    for i in sorted(removed):
        if i not in seen:
            rows.append((i, "-"))
            added += 1

    out = [l for l in head if not l.startswith("# أعمدة 2026-12-12") and not l.startswith("# اللقطة دي من")] + [HEADER_NOTE, stamp(root)]
    active = 0
    unmarked = []
    for i, probe in rows:
        if i in live:
            out.append("%s\t%s\tACTIVE\t-\t-" % (i, probe))
            active += 1
        else:
            reason, line = removed.get(i, ("", 0))
            if not reason:
                unmarked.append(i)
                reason = ""
            out.append("%s\t%s\tREMOVED\t%s\t%s" % (
                i, probe, reason, "%s:%d" % (REMOVED.replace(os.sep, "/"), line) if line else "-"))
    total = len(rows)
    print("rows=%d (الأصل %d + %d من سجل الإزالة) · ACTIVE=%d · REMOVED=%d"
          % (total, total - added, added, active, total - active))
    if unmarked:
        print("FAIL: سطور REMOVED بلا سبب: " + " ".join(unmarked[:10]))
        return 1
    if dry:
        print("# DRY — مفيش كتابة. للكتابة: --write")
        return 0
    with open(os.path.join(root, BASE), "w", encoding="utf-8") as f:
        f.write("\n".join(out) + "\n")
    print("اتكتب %s" % BASE)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
