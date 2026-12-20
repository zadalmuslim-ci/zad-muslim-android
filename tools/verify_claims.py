#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""VERIFIED_CLAIMS — كل رقم بيتبعت لازم يتعاد بنفس الأمر، وإلا يطلع من التقرير.

العطل اللي بيمنعه (2026-12-13): رقم اتقال مرة، وبعدها الكود اتغيّر والرقم فضل زي ما هو في التقرير.
السجل `VERIFIED_CLAIMS.tsv` بيمسك لكل رقم: قيمته · وحدته · **الأمر اللي بيطلّعه** · sha الشجرة · وقته.
الأداة بتعيد تشغيل كل أمر وتقارن:

  VERIFIED  الأمر طلع نفس القيمة
  STALE     الأمر طلع قيمة تانية — الرقم قدم، يتشال من التقرير وياخد قيمة جديدة
  FAIL      مفيش رقم اتطلّع (الأمر وقع أو النمط ما طابقش) — رقم بلا أداة = رقم مش موجود
  NOT_MINE  الرقم مش من شجرة الأدوات دي (مصدره وكيل تاني) — بيتطبع ومش بيتحسب
  EXTERNAL  مصدره ملف/سكربت بره الشجرة — مش قابل لإعادة التشغيل من هنا

بوابة حمرا أمرها بيرجع ١، والرقم اللي بنقيسه (كم موقع باقي) لسه مقيس منها — فالفشل هو غياب
الرقم مش كود الخروج.

  python3 tools/verify_claims.py --tree .
  python3 tools/verify_claims.py --tree . --write      # يحدّث value/status/sha/measured_at
  python3 tools/verify_claims.py --tree . --only C-G400
"""
import argparse
import datetime
import pathlib
import re
import subprocess
import sys

REG = "VERIFIED_CLAIMS.tsv"
COLS = ["claim_id", "claim", "value", "unit", "command", "extract", "sha", "measured_at", "status"]
SKIP = ("NOT_MINE", "EXTERNAL")


def read(tree):
    p = tree / REG
    if not p.is_file():
        return None
    rows = []
    for line in p.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) < len(COLS):
            parts += [""] * (len(COLS) - len(parts))
        rows.append(dict(zip(COLS, parts)))
    return rows


def sha(tree):
    r = subprocess.run(["git", "-C", str(tree), "rev-parse", "--short", "HEAD"],
                       capture_output=True, text=True)
    return r.stdout.strip() or "unknown"


def check(tree, row):
    pre = (row["status"] or "").strip()
    if pre in SKIP:
        return pre, row["value"]
    if not row["command"].strip():
        return "FAIL", "أمر فاضي — رقم بلا أداة"
    r = subprocess.run(row["command"], shell=True, cwd=str(tree), capture_output=True, text=True)
    out = (r.stdout or "") + (r.stderr or "")
    pat = row["extract"].strip()
    if pat:
        m = re.search(pat, out, re.M)
        if not m:
            tail = out.strip().splitlines()[-1][:110] if out.strip() else ""
            return "FAIL", "الأمر رجع %d والنمط %r ما طابقش: %s" % (r.returncode, pat, tail)
        got = m.group(1) if m.groups() else m.group(0)
    else:
        got = out.strip()
    got = got.strip()
    return ("VERIFIED" if got == row["value"].strip() else "STALE"), got


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--write", action="store_true")
    ap.add_argument("--only", default="")
    a = ap.parse_args()
    tree = pathlib.Path(a.tree).resolve()
    rows = read(tree)
    if rows is None:
        print("MISSING %s — سجل الأرقام نفسه مش موجود" % REG)
        return 2
    only = {x.strip() for x in a.only.split(",") if x.strip()}
    tally = {}
    head = sha(tree)
    now = datetime.datetime.now().astimezone().strftime("%Y-%m-%dT%H:%M:%S%z")
    mark = {"VERIFIED": "OK   ", "STALE": "STALE", "FAIL": "FAIL ", "NOT_MINE": "—    ", "EXTERNAL": "—    "}
    for row in rows:
        if only and row["claim_id"] not in only:
            continue
        status, got = check(tree, row)
        tally[status] = tally.get(status, 0) + 1
        print("%s %-26s %-14s %-8s %s" % (mark[status], row["claim_id"], row["value"][:14],
                                          row["unit"][:8], got[:90]))
        if a.write:
            row["status"] = status
            if status in ("VERIFIED", "STALE"):
                row["value"] = got
            row["measured_at"] = now
            row["sha"] = head
    order = ["VERIFIED", "STALE", "FAIL", "NOT_MINE", "EXTERNAL"]
    print(" · ".join("%s=%d" % (k, tally.get(k, 0)) for k in order if tally.get(k)))
    if a.write:
        lines = ["# VERIFIED_CLAIMS — رقم بيتبعت = رقم بيتعاد بنفس الأمر · " + " · ".join(COLS)]
        for row in rows:
            lines.append("\t".join(row[c].replace("\t", " ") for c in COLS))
        (tree / REG).write_text("\n".join(lines) + "\n", encoding="utf-8")
        print("كتب %s" % REG)
    bad = tally.get("STALE", 0) + tally.get("FAIL", 0)
    print("verdict=" + ("PASS" if bad == 0 else "FAIL"))
    return 0 if bad == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
