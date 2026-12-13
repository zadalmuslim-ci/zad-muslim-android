#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G210 — سقف انتظار الواجهة: مصدر واحد + سدّاد (ratchet).

العطل اللي بتمنعه: كل تست بيكتب سقف انتظاره بإيده. كان في ٩٣ موضع، واللي تحت ٣٠ ثانية بيفشل على رانر
CI محمّل بـ"Condition still not satisfied" وهو بيسأل سؤالًا سليم.

القاعدة: سقف الانتظار في تستات الواجهة مصدره `UiWait.CAP_MS`. أي رقم مكتوب بإيده تحت الأرضية
(`FLOOR_MS = 30000`) لازم يكون مسجّل في `tools/ui_wait_baseline.tsv` بعدد، والبوابة بتفشل لو العدد
**زاد** — السدّاد بيمنع عطل جديد من أول يوم، وبيسمح بتنزيل الدين الموجود بالتدريج.
سطر عليه `// UiWait: short by design` معفي (استنى الغياب مش الحضور، والشرط نفسه هو اللي بيفصل).

الاستخدام:
  python3 tools/gate/gate_ui_wait.py --tree .
  python3 tools/gate/gate_ui_wait.py --tree . --selftest
  python3 tools/gate/gate_ui_wait.py --tree . --write-baseline
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

FLOOR_MS = 30_000
WAIT = re.compile(r"waitUntil\(\s*([0-9][0-9_]*)\s*L?\s*\)")
EXEMPT = "UiWait: short by design"
BASELINE = "tools/ui_wait_baseline.tsv"


def read_baseline(tree: pathlib.Path):
    f = tree / BASELINE
    out = {}
    if not f.is_file():
        return out
    for line in f.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) >= 2:
            out[parts[0]] = int(parts[1])
    return out


def scan(tree: pathlib.Path):
    counts, total, scanned = {}, 0, 0
    root = tree / "app/src/test"
    if not root.is_dir():
        return counts, total, scanned
    for p in sorted(root.rglob("*.kt")):
        scanned += 1
        rel = str(p.relative_to(tree))
        n = 0
        for line in p.read_text(encoding="utf-8", errors="replace").splitlines():
            if EXEMPT in line or line.lstrip().startswith(("//", "*", "/*")):
                continue
            for m in WAIT.finditer(line):
                if int(m.group(1).replace("_", "")) < FLOOR_MS:
                    n += 1
        if n:
            counts[rel] = n
            total += n
    return counts, total, scanned


def verdict(tree: pathlib.Path):
    counts, total, scanned = scan(tree)
    base = read_baseline(tree)
    problems = [(f, n, base.get(f, 0)) for f, n in sorted(counts.items()) if n > base.get(f, 0)]
    # 2026-12-13 (main): صفر ملف **مفحوص** = FAIL (المسار غلط أو الشجرة ناقصة) — بوابة على صفر
    # مدخلات مش بوابة. أما صفر **مخالفة** مع ملفات مفحوصة فده PASS حقيقي.
    if scanned == 0:
        problems = problems + [("<scanned=0>", 0, 0)]
    return counts, total, problems, base, scanned


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--write-baseline", action="store_true")
    a = ap.parse_args()
    tree = pathlib.Path(a.tree).resolve()

    if a.write_baseline:
        counts, total = scan(tree)
        lines = ["# سقف انتظار الواجهة — الدين المسجّل تحت الأرضية %d مللي. السدّاد: العدد ما يزيدش." % FLOOR_MS,
                 "# file\tcount\treason",
                 "# يتنزّل صف واحد كل ما تست يتحوّل لـUiWait.CAP_MS. الملف ده ما يتكبرش."]
        for f, n in sorted(counts.items()):
            lines.append("%s\t%d\t%s" % (f, n, "لسه برقمه — يتحوّل لـUiWait.CAP_MS"))
        (tree / BASELINE).write_text("\n".join(lines) + "\n", encoding="utf-8")
        print("baseline written: files=%d sites=%d" % (len(counts), total))
        return 0

    if a.selftest:
        tmp = pathlib.Path(tempfile.mkdtemp(prefix="gate-g201-"))
        try:
            (tmp / BASELINE).parent.mkdir(parents=True, exist_ok=True)
            (tmp / BASELINE).write_text("app/src/test/A.kt\t1\treason\n", encoding="utf-8")
            t = tmp / "app/src/test"
            t.mkdir(parents=True)
            (t / "A.kt").write_text('class A { fun f() { rule.waitUntil(2000) { true } } }\n', encoding="utf-8")
            _, _, p1, _ = verdict(tmp)
            ok_known = not p1
            (t / "B.kt").write_text('class B { fun f() { rule.waitUntil(5000) { true } } }\n', encoding="utf-8")
            _, _, p2, _ = verdict(tmp)
            caught = len(p2) == 1
            (t / "B.kt").write_text('class B { fun f() { rule.waitUntil(5000) { !x } } } // %s\n' % EXEMPT, encoding="utf-8")
            _, _, p3, _ = verdict(tmp)
            exempt_ok = not p3
            (t / "B.kt").write_text('class B { fun f() { rule.waitUntil(UiWait.CAP_MS) { true } } }\n', encoding="utf-8")
            _, _, p4, _ = verdict(tmp)
            cap_ok = not p4
            ok = ok_known and caught and exempt_ok and cap_ok
            print("selftest: known-debt=%s new-violation-caught=%s exempt=%s cap=%s"
                  % (ok_known, caught, exempt_ok, cap_ok))
            print("verdict=" + ("PASS" if ok else "FAIL"))
            return 0 if ok else 1
        finally:
            shutil.rmtree(tmp, ignore_errors=True)

    counts, total, problems, base, scanned = verdict(tree)
    for f, n, b in problems:
        print("FAIL %s: %d sites under %dms, baseline %d" % (f, n, FLOOR_MS, b))
    print("scanned=%d files_with_sites=%d sites_under_floor=%d baseline_sites=%d"
          % (scanned, len(counts), total, sum(base.values())))
    if scanned == 0:
        print("FAIL صفر ملف مقيس — المسار غلط أو الشجرة ناقصة")
    print("verdict=" + ("PASS" if not problems else "FAIL"))
    return 0 if not problems else 1


if __name__ == "__main__":
    sys.exit(main())
