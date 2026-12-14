#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة: الوركفلو لازم يكون صحيح **كنسق GitHub**، مش YAML صحيح بس.

ليه (مقاس · 2026-12-14): عدّلت ٨ وركفلوات، و`yaml.safe_load` قبلهم كلهم، وGitHub رفض ٤ منهم
بـ`startup_failure` — صفر جوب، صفر لوج، والفشل بيبان كأنه عطل في المشروع. السبب: حشرت خطوة
بين `- uses: actions/checkout@v4` وبلوك `with:` بتاعه، فبقى عندي خطوة فيها `run` و`with` مع بعض.
`yaml.safe_load` بيسأل «ده YAML صحيح؟» وGitHub بيسأل «ده workflow صحيح؟» — سؤالين مختلفين.

القاعدة: الخطوة إما `uses` (بـ`with`) أو `run` (بـ`env`/`shell`)، مش الاتنين.
الاستخدام: python3 tools/gate_workflow_semantics.py [tree] [--canary]
الخروج: 0 لو كل الوركفلوات سليمة · 1 لو فيه خطوة مستحيلة · 2 لو مش قادر يقيس.
"""
import glob
import os
import sys

RUN_KEYS = {"run"}
USES_KEYS = {"uses"}
# مفاتيح مسموحة مع `run` — أي حاجة تانية (with/uses) مستحيلة على خطوة `run`.
OK_WITH_RUN = {"name", "run", "env", "shell", "working-directory", "id", "if", "timeout-minutes",
               "continue-on-error", "uses-doc"}


def workflows(root):
    return sorted(glob.glob(os.path.join(root, ".github", "workflows", "*.yml")))


def scan(root):
    try:
        import yaml
    except ImportError:
        return None
    files = workflows(root)
    if not files:
        return None
    bad = []
    steps = 0
    for f in files:
        try:
            d = yaml.safe_load(open(f, encoding="utf-8")) or {}
        except Exception as e:
            bad.append((os.path.basename(f), "<yaml>", "YAML مش مقروء: %s" % str(e)[:60]))
            continue
        for jn, job in (d.get("jobs") or {}).items():
            if not isinstance(job, dict):
                continue
            for st in job.get("steps") or []:
                if not isinstance(st, dict):
                    continue
                steps += 1
                keys = set(st)
                if "run" in keys and "uses" in keys:
                    bad.append((os.path.basename(f), jn, "خطوة فيها run وuses: %s" % st.get("name")))
                if "run" in keys and "with" in keys:
                    bad.append((os.path.basename(f), jn, "خطوة فيها run وwith (GitHub بيرفض الملف كله): %s" % st.get("name")))
                if "uses" in keys and "run" in keys:
                    bad.append((os.path.basename(f), jn, "خطوة فيها uses وrun: %s" % st.get("name")))
    return files, steps, bad


def canary():
    import tempfile, shutil
    root = tempfile.mkdtemp(prefix="gatesem-")
    w = os.path.join(root, ".github", "workflows"); os.makedirs(w)
    cases = []

    def case(name, body, expect_fail):
        for f in glob.glob(os.path.join(w, "*.yml")):
            os.remove(f)
        open(os.path.join(w, "wf.yml"), "w", encoding="utf-8").write(body)
        got = scan(root)
        n = 0 if got is None else len(got[2])
        cases.append((name, (n > 0) == expect_fail, n))

    case("خطوة فيها run + with ⇒ لازم تمسك",
         "jobs:\n  a:\n    steps:\n      - uses: actions/checkout@v4\n      - name: x\n        run: echo hi\n        with:\n          fetch-depth: 1\n", True)
    case("خطوة فيها run + uses ⇒ لازم تمسك",
         "jobs:\n  a:\n    steps:\n      - name: x\n        run: echo hi\n        uses: actions/checkout@v4\n", True)
    case("خطوة run + env ⇒ لازم تعدّي (env مسموح)",
         "jobs:\n  a:\n    steps:\n      - name: x\n        run: echo hi\n        env:\n          A: b\n", False)
    case("checkout بـwith بعده خطوة run ⇒ لازم تعدّي",
         "jobs:\n  a:\n    steps:\n      - uses: actions/checkout@v4\n        with:\n          fetch-depth: 1\n      - name: y\n        run: echo ok\n", False)
    shutil.rmtree(root, ignore_errors=True)
    for name, ok, n in cases:
        print("  %-58s %s" % (name, "PASS" if ok else "FAIL (الكاناري نفسه غلط)"))
    return all(ok for _, ok, _ in cases)


def main(argv):
    flags = {a for a in argv[1:] if a.startswith("--")}
    args = [a for a in argv[1:] if not a.startswith("--")]
    root = args[0] if args else "."
    if "--canary" in flags:
        print("CANARY:")
        ok = canary()
        print("CANARY PASS" if ok else "CANARY FAIL")
        return 0 if ok else 1
    got = scan(root)
    if got is None:
        print("SCANNED=files=0 — مفيش وركفلوات أو pyyaml غايب (FAIL مش PASS)")
        return 2
    files, steps, bad = got
    print("SCANNED=files=%d steps=%d" % (len(files), steps))
    for f, jn, why in bad:
        print("IMPOSSIBLE-STEP\t%s\t%s\t%s" % (f, jn, why))
    print("VERDICT=%s" % ("FAIL" if bad else "PASS"))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
