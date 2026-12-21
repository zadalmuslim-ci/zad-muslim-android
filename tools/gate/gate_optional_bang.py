#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G403 — `!!` على قيمة nullable في التست: NPE بدل فشل مسمّى.

العطل اللي بتمنعه (٧ صفوف NPE في السجل، ٤ ميثودز): `Tafsir.book("jalalayn")!!` و`KBank.manifest()!!`
و`progress.lastOrNull()!!`. الدالة بترجع `Book?`/`Manifest?` وترجع **null** لما البيانات المشحونة مش
موجودة، فالتست بيرمي `NullPointerException` **بلا اسم ملف وبلا سبب** — والمستخدم بيشوف كراش في التقرير
بدل «البيانات دي مش في الحزمة».

القاعدة: في `app/src/test`، ممنوع `!!` بعد `Tafsir.book(` · `KBank.manifest(` · `lastOrNull()` ·
`firstOrNull()` · `BookPack.` · `CorpusPath.`. البديل: `?: throw AssertionError("...")` أو
`Unmeasured.gate(...)`. الدين الموجود مسجّل في `tools/optional_bang_baseline.tsv` بسدّاد.

  python3 tools/gate/gate_optional_bang.py --tree .
  python3 tools/gate/gate_optional_bang.py --tree . --selftest   (أو --canary — نفس الشيء)
  python3 tools/gate/gate_optional_bang.py --tree . --write-baseline
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

NAME = "صفر !! على nullable في تستات المحتوى (NPE بدل فشل مسمّى)"
BASELINE = "tools/optional_bang_baseline.tsv"
BANG = re.compile(r'(?:Tafsir\.book\([^)]*\)|KBank\.manifest\(\)|lastOrNull\(\)|firstOrNull\(\)|BookPack\.[A-Za-z]+(?:\([^)]*\))?|CorpusPath\.[A-Za-z]+(?:\([^)]*\))?)\s*!!')


def read_baseline(tree: pathlib.Path):
    f = tree / BASELINE
    out = {}
    if f.is_file():
        for line in f.read_text(encoding="utf-8").splitlines():
            if not line.strip() or line.startswith("#"):
                continue
            p = line.split("\t")
            if len(p) >= 2:
                out[p[0]] = int(p[1])
    return out


def scan(tree: pathlib.Path):
    root = tree / "app/src/test"
    counts, total, ex = {}, 0, []
    if not root.is_dir():
        return counts, total, ex
    for p in sorted(root.rglob("*.kt")):
        rel = str(p.relative_to(tree))
        n = 0
        for i, line in enumerate(p.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            if line.lstrip().startswith(("//", "*", "/*")):
                continue
            if BANG.search(line):
                n += 1
                if len(ex) < 8:
                    ex.append("%s:%d %s" % (rel, i, line.strip()[:100]))
        if n:
            counts[rel] = n
            total += n
    return counts, total, ex


def measure(tree: pathlib.Path):
    root = tree / "app/src/test"
    if not root.is_dir():
        return False, "مفيش app/src/test — MISSING مش PASS"
    scanned = len(list(root.rglob("*.kt")))
    if scanned == 0:
        return False, "صفر ملف تست مفحوص — MISSING مش PASS"
    counts, total, ex = scan(tree)
    base = read_baseline(tree)
    problems = [(f, n, base.get(f, 0)) for f, n in sorted(counts.items()) if n > base.get(f, 0)]
    if problems:
        return False, "؛ ".join("%s: %d > %d" % (f.split("/")[-1], n, b) for f, n, b in problems[:4])
    return True, "scanned=%d files=%d bang_sites=%d baseline_sites=%d" % (scanned, len(counts), total, sum(base.values()))


def gate(root="."):
    return measure(pathlib.Path(root).resolve())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--canary", action="store_true", help="نفس --selftest (الاسم الموحّد للكاناري)")
    ap.add_argument("--write-baseline", action="store_true")
    a = ap.parse_args()
    tree = pathlib.Path(a.tree).resolve()

    if a.write_baseline:
        counts, total, _ = scan(tree)
        lines = ["# !! على nullable في التست — الدين المسجّل. السدّاد: العدد ما يزيدش.",
                 "# file\tcount\treason", "# يتنزّل صف كل ما `!!` يتحوّل لـ?: throw AssertionError أو Unmeasured."]
        for f, n in sorted(counts.items()):
            lines.append("%s\t%d\t%s" % (f, n, "لسه !! — يتحوّل لفشل مسمّى"))
        (tree / BASELINE).write_text("\n".join(lines) + "\n", encoding="utf-8")
        print("baseline written: files=%d sites=%d" % (len(counts), total))
        return 0

    if a.selftest or a.canary:
        tmp = pathlib.Path(tempfile.mkdtemp(prefix="g219-"))
        try:
            t = tmp / "app/src/test/java/com/zadmuslim/app2"
            t.mkdir(parents=True)
            (tmp / BASELINE).parent.mkdir(parents=True, exist_ok=True)
            (tmp / BASELINE).write_text("", encoding="utf-8")
            f = t / "A.kt"
            f.write_text('class A { fun x() { val b = Tafsir.book("jalalayn")!! } }\n', encoding="utf-8")
            ok1, _ = measure(tmp)
            f.write_text('class A { fun x() { val b = Tafsir.book("jalalayn") ?: throw AssertionError("jalalayn مش في الحزمة") } }\n', encoding="utf-8")
            ok2, _ = measure(tmp)
            empty = pathlib.Path(tempfile.mkdtemp(prefix="g219e-"))
            (empty / "app/src/test").mkdir(parents=True)
            ok3, m3 = measure(empty)
            shutil.rmtree(empty, ignore_errors=True)
            # 2026-12-21: الشجرة الفاضية لازم ترجع **FAIL/MISSING** مش PASS — ده ناموس البوابة
            # («صفر ملف تست مفحوص — MISSING مش PASS»). الكاناري القديم كان بيشترط ok3 صح،
            # فكان بيسقط على بوابة سليمة ويقول «الكاناري فشل» بدل ما يقول «البوابة غلط».
            empty_fails = (ok3 is False and "MISSING" in m3)
            good = (not ok1) and ok2 and empty_fails
            print("selftest: bang-caught=%s guarded-passes=%s empty-fails=%s" % (not ok1, ok2, empty_fails))
            print("verdict=" + ("PASS" if good else "FAIL"))
            return 0 if good else 1
        finally:
            shutil.rmtree(tmp, ignore_errors=True)

    ok, msg = measure(tree)
    print(msg)
    print("verdict=" + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
