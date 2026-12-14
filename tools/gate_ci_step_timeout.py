#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة: أي خطوة في أي وركفلو بتشغّل `python3` لازم يكون ليها `timeout-minutes` صريح.

ليه (2026-12-14، مقيس): في يوم واحد اتعلّق ٤ رنات — `mutammim.yml` (الخطوة 5، 13د20ث بلا
بايت واحد في `mutammim_cycle.txt`)، والكاناري `49237811149` (الخطوة 5 بلا حركة)،
و`gate-selftest` قبلهم. **العيب المشترك إن مفيش سقف على الخطوة**: الـ`timeout-minutes`
الموجود كله على مستوى الجوب، فالجوب بياخد ٢٠–١٨٠ دقيقة على خطوة واحدة واقفة.
البوابة دي بتمنع الجديد؛ القديم مسجّل في baseline وبند في التقرير.

الاستخدام:
  python3 tools/gate_ci_step_timeout.py [tree] [--canary] [--strict-stale]
  python3 tools/gate_ci_step_timeout.py [tree] --write-baseline

الخروج: 0 لو مفيش خطوة جديدة بلا سقف · 1 لو فيه · 2 لو مفيش وركفلوات مقروءة (FAIL مش PASS).
"""
import glob
import os
import re
from collections import Counter
import subprocess
import sys

BASELINE = os.path.join("tools", "ci_step_timeout_baseline.tsv")
UNBUF_BASELINE = os.path.join("tools", "ci_python_unbuffered_baseline.tsv")
MARK = "python3"


def workflows(root):
    return sorted(glob.glob(os.path.join(root, ".github", "workflows", "*.yml")))


def _scan_yaml(files):
    """الفحص الحقيقي: pyyaml. بيرجّع (steps, python_steps, offenders) أو None لو pyyaml غايب."""
    try:
        import yaml
    except ImportError:
        return None
    steps = python_steps = 0
    offenders = []
    for f in files:
        try:
            doc = yaml.safe_load(open(f, encoding="utf-8")) or {}
        except Exception as e:  # وركفلو مش مقروء = مش قايس، والفشل بيطلع فوق
            raise RuntimeError("%s: %s" % (os.path.basename(f), e))
        for job_name, job in (doc.get("jobs") or {}).items():
            if not isinstance(job, dict):
                continue
            for st in job.get("steps") or []:
                if not isinstance(st, dict):
                    continue
                steps += 1
                if MARK not in str(st.get("run") or ""):
                    continue
                python_steps += 1
                if "timeout-minutes" not in st:
                    label = str(st.get("name") or "").strip()
                    if not label:  # خطوة بلا اسم: الاسم الفاضي بيلخبط المفاتيح
                        label = " ".join(str(st.get("run") or "").split())[:60]
                    offenders.append((os.path.basename(f), str(job_name), label))
    return steps, python_steps, offenders


def _scan_lines(files):
    """بديل لو pyyaml غايب: بارسر سطري بيحترم الـindent. أقل دقة، وبيعلن عن نفسه في SCANNED."""
    steps = python_steps = 0
    offenders = []
    for f in files:
        lines = open(f, encoding="utf-8").read().split("\n")
        cur = None  # (indent, name, has_timeout, has_python)
        def flush():
            nonlocal steps, python_steps
            if cur and cur[3]:
                steps += 1
                python_steps += 1
                if not cur[2]:
                    offenders.append((os.path.basename(f), "", cur[1]))
        for line in lines:
            s = line.strip()
            if not s or s.startswith("#"):
                continue
            indent = len(line) - len(line.lstrip())
            if s.startswith("- ") and indent >= 4:
                flush()
                cur = [indent, s[2:].strip()[:60], False, False]
                s = s[2:].strip()
                line_body = s
            else:
                line_body = s
            if cur is None:
                continue
            if indent <= cur[0] and not s.startswith("- ") and ":" in s and indent < cur[0]:
                flush()
                cur = None
                continue
            if s.startswith("timeout-minutes:"):
                cur[2] = True
            if MARK in line_body:
                cur[3] = True
        flush()
    return steps, python_steps, offenders


def scan(root):
    files = workflows(root)
    if not files:
        return None
    for fn, label in ((_scan_yaml, "yaml"), (_scan_lines, "lines")):
        try:
            got = fn(files)
        except RuntimeError:
            raise
        if got is not None:
            return label, files, got
    return None


def scan_unbuffered(files):
    """قاعدة تانية على نفس الخطوات: `python3` بلا `-u` ومخرجاته على `tee` = لوج أعمى.

    2026-12-14 (باتش المتمم، مقيس): `python3 tools/mutammim.py cycle | tee mutammim_cycle.txt`
    بلا `-u` بيكتب مخرجاته في بلوك، فالملف يفضل **صفر بايت** لحد ما العملية تخلص. أنا استنتجت
    «الخطوة ماعملتش حاجة في ١٢ دقيقة» من ملف فاضي، والملف كان هيفضل فاضي حتى لو الدورة خلصت
    في ثانية. الصنف السادس من أصناف البلع: **بافر الـpipe بيدّي «صفر مخرجات» على شغل شغّال.**
    """
    try:
        import yaml
    except ImportError:
        return None
    out = []
    for f in files:
        try:
            doc = yaml.safe_load(open(f, encoding="utf-8")) or {}
        except Exception:
            continue
        for job_name, job in (doc.get("jobs") or {}).items():
            if not isinstance(job, dict):
                continue
            for st in job.get("steps") or []:
                if not isinstance(st, dict):
                    continue
                run = str(st.get("run") or "")
                # 2026-12-14 (تصحيح من main): البوابة لازم تعدّ اللي هي بتسمّيه. اسمها
                # `python3 … | tee`، فالمقام لازم يكون **python3 في نفس pipeline الـtee** —
                # مش أي `run` فيه python3 وtee في مكانين مختلفين (ده كان بيطلّع ٣٨ بدل ٢١).
                if not re.search(r"python3\b[^\n|]*\|[^\n]*\btee\b", run):
                    continue
                if "python3 -u" in run or "python3 -u " in run:
                    continue
                if re.search(r"python3\s+-(?!u)\w", run):  # فلاج تاني مش -u
                    continue
                label = str(st.get("name") or "").strip() or " ".join(run.split())[:60]
                out.append((os.path.basename(f), str(job_name), label))
    return out


def load_baseline(root, name=None):
    p = os.path.join(root, name or BASELINE)
    if not os.path.exists(p):
        return set()
    out = set()
    for line in open(p, encoding="utf-8").read().split("\n"):
        if line.strip() and not line.startswith("#"):
            out.add(line.rstrip("\n"))
    return out


def key(t):
    return "%s\t%s\t%s" % (t[0], t[1], t[2])


def measure(root):
    """المقياس الوحيد اللي البوابة بتحكم بيه — بيرجّع dict أو None."""
    got = scan(root)
    if got is None:
        return None
    label, files, (steps, python_steps, offenders) = got
    base = load_baseline(root)
    keys = [key(t) for t in offenders]
    # عدّاد مش set: خطوتين بنفس الاسم في نفس الجوب كانوا بيتحسبوا واحدة، والـbaseline
    # كان بيطلع 169 مقابل 171 مخالفة وNEW=0 — رقمين متناقضين في نفس السطر.
    have, want = Counter(keys), Counter(base)
    new, stale = [], []
    for k in have:
        for _ in range(max(0, have[k] - want.get(k, 0))):
            new.append(k)
    for k in want:
        for _ in range(max(0, want[k] - have.get(k, 0))):
            stale.append(k)
    ub = scan_unbuffered(files) or []
    ub_keys = [key(t) for t in ub]
    ub_base = load_baseline(root, UNBUF_BASELINE)
    uh, uw = Counter(ub_keys), Counter(ub_base)
    ub_new, ub_stale = [], []
    for k in uh:
        for _ in range(max(0, uh[k] - uw.get(k, 0))):
            ub_new.append(k)
    for k in uw:
        for _ in range(max(0, uw[k] - uh.get(k, 0))):
            ub_stale.append(k)
    return {
        "unbuf": ub_keys,
        "unbuf_new": sorted(ub_new),
        "unbuf_stale": sorted(ub_stale),
        "unbuf_baseline": sum(uw.values()),
        "parser": label,
        "files": len(files),
        "steps": steps,
        "python_steps": python_steps,
        "offenders": keys,
        "distinct": len(have),
        "new": sorted(new),
        "stale": sorted(stale),
        "baseline": len(base),
        "baseline_lines": sum(want.values()),
    }


def canary():
    import shutil
    import tempfile

    root = tempfile.mkdtemp(prefix="gatestep-")
    w = os.path.join(root, ".github", "workflows")
    os.makedirs(w)
    cases = []

    def case(name, body, expect_new):
        for f in glob.glob(os.path.join(w, "*.yml")):
            os.remove(f)
        open(os.path.join(w, "wf.yml"), "w").write(body)
        m = measure(root)
        got = (m is not None and (len(m["new"]) > 0 or len(m["unbuf_new"]) > 0))
        cases.append((name, got == expect_new, m))

    case("python3 بلا سقف ⇒ لازم تمسك",
         "jobs:\n  a:\n    steps:\n      - name: s\n        run: python3 tools/x.py\n", True)
    case("python3 بسقف ⇒ لازم تعدّي",
         "jobs:\n  a:\n    steps:\n      - name: s\n        timeout-minutes: 5\n        run: python3 tools/x.py\n", False)
    case("سقف على الجوب بس ⇒ لازم تمسك (ده بالظبط العيب)",
         "jobs:\n  a:\n    timeout-minutes: 90\n    steps:\n      - name: s\n        run: |\n          set -euo pipefail\n          python3 tools/x.py\n", True)
    case("خطوة بلا python3 ⇒ مش شغلنا",
         "jobs:\n  a:\n    steps:\n      - name: s\n        run: echo hi\n", False)
    case("python3 في اسم الخطوة بس، والـrun بلا python3 ⇒ ماتمسكش",
         "jobs:\n  a:\n    steps:\n      - name: python3 helper\n        run: echo hi\n", False)
    case("python3 | tee بلا -u ⇒ لازم تمسك (بافر = لوج أعمى)",
         "jobs:\n  a:\n    steps:\n      - name: s\n        timeout-minutes: 9\n        run: python3 tools/x.py cycle | tee out.txt\n", True)
    case("python3 -u | tee ⇒ لازم تعدّي",
         "jobs:\n  a:\n    steps:\n      - name: s\n        timeout-minutes: 9\n        run: python3 -u tools/x.py cycle | tee out.txt\n", False)
    shutil.rmtree(root, ignore_errors=True)
    bad = [c for c in cases if not c[1]]
    for name, ok, m in cases:
        print("  %-58s %s" % (name, "PASS" if ok else "FAIL (الكاناري نفسه غلط)"))
    return not bad


def main(argv):
    args = [a for a in argv[1:] if not a.startswith("--")]
    flags = {a for a in argv[1:] if a.startswith("--")}
    root = args[0] if args else "."

    if "--canary" in flags:
        print("CANARY:")
        if not canary():
            print("CANARY FAIL")
            return 1
        print("CANARY PASS")
        if "--canary-only" in flags:
            return 0

    m = measure(root)
    if m is None:
        print("SCANNED=files=0 — صفر وركفلوات مقروءة تحت %s/.github/workflows (FAIL مش PASS)" % root)
        return 2
    print("SCANNED=files=%d steps=%d python_steps=%d parser=%s"
          % (m["files"], m["steps"], m["python_steps"], m["parser"]))
    print("BASELINE=%d OFFENDERS=%d distinct=%d NEW=%d STALE=%d"
          % (m["baseline_lines"], len(m["offenders"]), m["distinct"], len(m["new"]), len(m["stale"])))
    print("UNBUFFERED=%d BASELINE=%d NEW=%d STALE=%d"
          % (len(m["unbuf"]), m["unbuf_baseline"], len(m["unbuf_new"]), len(m["unbuf_stale"])))
    for k in m["unbuf_new"]:
        print("UNBUF-NEW\t" + k.replace("\t", " · "))
    for k in m["new"]:
        print("NEW\t" + k.replace("\t", " · "))
    for k in m["stale"][:20]:
        print("STALE\t" + k.replace("\t", " · "))

    if "--write-baseline" in flags:
        untracked = subprocess.run(["git", "ls-files", "--others", "--exclude-standard"],
                                   capture_output=True, text=True).stdout.split()
        if untracked:
            print("--write-baseline مرفوض: فيه %d ملف untracked — أسماءهم:" % len(untracked))
            for u in untracked[:40]:
                print("  " + u)
            return 1
        p = os.path.join(root, BASELINE)
        with open(p, "w", encoding="utf-8") as fh:
            fh.write("# خطوات python3 بلا timeout-minutes — دَين قديم مسجّل، البوابة بتمنع الجديد بس.\n")
            fh.write("# كل سطر: ملف · جوب · اسم الخطوة. امسح السطر لما تضيف السقف.\n")
            for k in sorted(m["offenders"]):
                fh.write(k + "\n")
        print("BASELINE_WRITTEN=%d lines, %d distinct keys -> %s"
              % (len(m["offenders"]), m["distinct"], p))
        q = os.path.join(root, UNBUF_BASELINE)
        with open(q, "w", encoding="utf-8") as fh:
            fh.write("# خطوات python3 بلا -u ومخرجها على tee — لوج أعمى (بافر). دَين قديم مسجّل.\n")
            fh.write("# كل سطر: ملف · جوب · اسم الخطوة. امسح السطر لما تضيف -u.\n")
            for k in sorted(m["unbuf"]):
                fh.write(k + "\n")
        print("UNBUF_BASELINE_WRITTEN=%d lines -> %s" % (len(m["unbuf"]), q))
        return 0

    fail = (bool(m["new"]) or bool(m["unbuf_new"])
            or ("--strict-stale" in flags and bool(m["stale"] or m["unbuf_stale"])))
    print("VERDICT=%s" % ("FAIL" if fail else "PASS"))
    return 1 if fail else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
