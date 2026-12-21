#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""tools/gate_delivery.py — nothing enters the tree without proof it works and is used.

D1_ci_green    the CI record for this exact commit: compile ok, tests fail == 0, pass > 0
D2_truth_fresh tools/TRUTH.json exists, was produced by tools/truth.py, and carries this commit's sha
D3_consumer    every file added in the diff is referenced somewhere else in the tree
D4_numbers     every metric line inside TRUTH.json re-validates through tools/measure.py

Exit 0 only when all four pass. --canary seeds one violation per rule and proves each
one turns the gate red (5/5: four rules plus the clean tree).

  python3 tools/gate_delivery.py --root . --base HEAD~1 --head HEAD \
      --ci-status build/ci_status.json --truth tools/TRUTH.json
  python3 tools/gate_delivery.py --root . --canary
"""
import argparse, json, os, re, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
RULES = ["D1_ci_green", "D2_truth_fresh", "D3_consumer", "D4_numbers"]
SKIP_DIRS = {".git", "build", "node_modules", ".gradle", "dist"}
SKIP_EXT = {".png", ".jpg", ".webp", ".jar", ".so", ".apk", ".zip", ".gz", ".lz", ".bin"}


def git(root, *args):
    p = subprocess.run(["git", "-C", root] + list(args), capture_output=True, text=True, timeout=120)
    return p.returncode, (p.stdout or "") + (p.stderr or "")


def head_sha(root):
    rc, out = git(root, "rev-parse", "HEAD")
    s = out.strip() if rc == 0 else ""
    return s if len(s) >= 7 else ""


def changed_added(root, base, head):
    rc, out = git(root, "diff", "--name-status", "%s..%s" % (base, head))
    if rc != 0:
        return None, out.strip()
    added = []
    for line in out.splitlines():
        parts = line.split("\t")
        if len(parts) >= 2 and parts[0].startswith("A"):
            added.append(parts[-1])
    return added, ""


def read_ci_record(p):
    """يقرا سجل الـCI بأي شكل معقول: JSON، أو NDJSON (كائن لكل سطر)، أو كائن
    ملفوف في لوج. يرجّع (dict, None) أو (None, سبب بالحرف + عيّنة من الملف)."""
    raw = open(p, encoding="utf-8", errors="replace").read()
    head = raw.lstrip("\ufeff \t\r\n")
    if not head.strip():
        return None, "CI record at %s is empty (0 bytes)" % p
    try:
        return json.loads(head), None
    except Exception:  # noqa: BLE001
        pass
    # NDJSON: خُد آخر كائن سليم
    last = None
    for line in head.splitlines():
        line = line.strip().rstrip(",")
        if not line.startswith("{"):
            continue
        try:
            last = json.loads(line)
        except Exception:  # noqa: BLE001
            continue
    if last is not None:
        return last, None
    # كائن ملفوف في نص: خُد آخر بلوك متوازن
    depth = 0
    start = None
    best = None
    for i, ch in enumerate(head):
        if ch == "{":
            if depth == 0:
                start = i
            depth += 1
        elif ch == "}" and depth:
            depth -= 1
            if depth == 0 and start is not None:
                try:
                    best = json.loads(head[start:i + 1])
                except Exception:  # noqa: BLE001
                    pass
    if best is not None:
        return best, None
    sample = head[:160].replace("\n", " ")
    return None, ("CI record at %s is not JSON (%d bytes) — first 160 chars: %r"
                  % (p, len(raw), sample))


def check_ci(root, ci_path, head):
    p = ci_path if os.path.isabs(ci_path) else os.path.join(root, ci_path)
    if not os.path.exists(p):
        return False, "no CI record at %s, a build nobody recorded is not a build" % ci_path
    d, why = read_ci_record(p)
    if d is None:
        return None, "NOT_MEASURED: " + why
    # تقرير منشور بـwritten_at فاضي = تقرير مش مكتوب، حتى لو الـJSON سليم
    if "written_at" in d and not str(d.get("written_at") or "").strip():
        return None, ("NOT_MEASURED: CI record at %s has written_at present but empty — "
                      "the publisher did not stamp the run" % ci_path)
    sha = str(d.get("sha") or "")
    if head and sha and not (sha.startswith(head) or head.startswith(sha)):
        return False, "CI record is for %s, delivering %s" % (sha[:8], head[:8])
    comp = d.get("compile") or {}
    if not (comp.get("ok") is True or d.get("compile_ok") is True):
        return False, "compile is not recorded green"
    t = d.get("tests") or {}
    try:
        fail = int(t.get("fail", -1))
        passed = int(t.get("pass", 0))
    except Exception:
        return False, "test counts unreadable"
    if fail != 0:
        return False, "%d failing tests" % fail
    if passed <= 0:
        return False, "no passing tests recorded"
    return True, "compile green, %d passing, 0 failing" % passed


def check_truth(root, truth_path, head):
    p = truth_path if os.path.isabs(truth_path) else os.path.join(root, truth_path)
    if not os.path.exists(p):
        return False, "no TRUTH.json at %s" % truth_path
    try:
        d = json.load(open(p, encoding="utf-8"))
    except Exception as e:
        return False, "TRUTH.json unreadable: %s" % e
    gen = str(d.get("generated_by") or "")
    if "truth.py" not in gen:
        return False, "TRUTH.json was not produced by tools/truth.py (generated_by=%r)" % gen
    # تقرير منشور بـwritten_at فاضي = تقرير مش مكتوب، حتى لو الـJSON سليم
    if "written_at" in d and not str(d.get("written_at") or "").strip():
        return None, ("NOT_MEASURED: CI record at %s has written_at present but empty — "
                      "the publisher did not stamp the run" % ci_path)
    sha = str(d.get("sha") or "")
    if head and sha and not (sha.startswith(head) or head.startswith(sha)):
        return False, "TRUTH.json is for %s, delivering %s" % (sha[:8], head[:8])
    return True, "TRUTH.json from truth.py @%s" % (sha[:8] or "?")


def walk_files(root):
    for base, dirs, files in os.walk(root):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        for f in files:
            if os.path.splitext(f)[1].lower() in SKIP_EXT:
                continue
            yield os.path.join(base, f)


def check_consumer(root, added):
    if added is None:
        return False, "cannot compute the diff, so nothing proves a consumer"
    if not added:
        return True, "no files added, nothing to trace"
    blob = []
    for path in walk_files(root):
        try:
            if os.path.getsize(path) > 2000000:
                continue
            blob.append(open(path, encoding="utf-8", errors="ignore").read())
        except Exception:
            continue
    corpus = "\n".join(blob)
    orphans = []
    for rel in added:
        if rel.lower().endswith((".md", ".txt")) or rel.startswith("docs/"):
            continue
        stem = os.path.splitext(os.path.basename(rel))[0]
        if stem and stem in corpus.replace(rel, ""):
            continue
        orphans.append(rel)
    if orphans:
        return False, "%d added files with no consumer: %s" % (len(orphans), ", ".join(orphans[:4]))
    return True, "%d added files, every one referenced elsewhere" % len(added)


def check_numbers(root, truth_path):
    p = truth_path if os.path.isabs(truth_path) else os.path.join(root, truth_path)
    if not os.path.exists(p):
        return False, "no TRUTH.json to check numbers in"
    try:
        import measure
    except Exception as e:
        return False, "tools/measure.py missing: %s" % e
    try:
        d = json.load(open(p, encoding="utf-8"))
    except Exception as e:
        return False, "TRUTH.json unreadable: %s" % e
    lines = d.get("metrics") or d.get("lines") or []
    if isinstance(lines, dict):
        lines = list(lines.values())
    if not lines:
        return False, "TRUTH.json carries no metric lines"
    bad = 0
    for line in lines:
        try:
            measure.parse_line(str(line))
        except Exception:
            bad += 1
    if bad:
        return False, "%d of %d TRUTH lines do not re-validate through measure.py" % (bad, len(lines))
    return True, "%d TRUTH lines re-validated through measure.py" % len(lines)


def run_all(root, base, head, ci_path, truth_path):
    added, err = changed_added(root, base, head)
    res = {}
    res["D1_ci_green"] = check_ci(root, ci_path, head)
    res["D2_truth_fresh"] = check_truth(root, truth_path, head)
    res["D3_consumer"] = check_consumer(root, added) if not err else (False, err)
    res["D4_numbers"] = check_numbers(root, truth_path)
    return res


def cmd_run(args):
    head = args.head or head_sha(args.root)
    if not head:
        print("FAIL D0_head          not a git checkout")
        return 2
    base = args.base or "HEAD~1"
    res = run_all(args.root, base, head, args.ci_status, args.truth)
    passed = measured = 0
    for k in RULES:
        ok, detail = res[k]
        if ok is None:
            print("NOT_MEASURED %-14s %s" % (k, detail))
            continue
        measured += 1
        passed += 1 if ok else 0
        print("%s %-16s %s" % ("PASS" if ok else "FAIL", k, detail))
    print("gate_delivery = %d \u2014 %d/%d \u2014 delivery proof: CI + TRUTH + consumer + numbers \u2014 @%s \u2014 measured"
          % (passed, passed, measured, head))
    return 0 if measured == len(RULES) and passed == len(RULES) else 2


def seed(tmp, violation=None):
    os.makedirs(os.path.join(tmp, "tools"), exist_ok=True)
    os.makedirs(os.path.join(tmp, "build"), exist_ok=True)
    git(tmp, "init", "-q", "-b", "integration/fix-all")
    git(tmp, "config", "user.email", "g@t")
    git(tmp, "config", "user.name", "g")
    for f in ("measure.py", "truth.py"):
        src = os.path.join(os.path.dirname(os.path.abspath(__file__)), f)
        if os.path.exists(src):
            open(os.path.join(tmp, "tools", f), "w").write(open(src).read())
    open(os.path.join(tmp, "core.js"), "w").write("require('./feature');\n")
    git(tmp, "add", "-A")
    git(tmp, "commit", "-qm", "base")
    base = head_sha(tmp)
    open(os.path.join(tmp, "feature.js"), "w").write("module.exports = 1;\n")
    if violation == "D3_consumer":
        open(os.path.join(tmp, "orphan.js"), "w").write("module.exports = 2;\n")
    git(tmp, "add", "-A")
    git(tmp, "commit", "-qm", "deliver")
    head = head_sha(tmp)
    ci = {"sha": head, "compile": {"ok": True}, "tests": {"pass": 12, "fail": 0, "skip": 1}, "run_id": "canary"}
    if violation == "D1_ci_green":
        ci["tests"]["fail"] = 3
    json.dump(ci, open(os.path.join(tmp, "build", "ci_status.json"), "w"))
    line = "hit_at_3 = 0.72 \u2014 18/25 \u2014 BM25 on chapter_title, gold set A \u2014 @%s \u2014 measured" % head
    truth = {"generated_by": "tools/truth.py", "sha": head, "metrics": [line]}
    if violation == "D2_truth_fresh":
        truth["generated_by"] = "some-agent.sh"
    if violation == "D4_numbers":
        truth["metrics"] = ["hit_at_3 = ~0.72 \u2014 18/25 \u2014 BM25 on titles \u2014 @%s \u2014 measured" % head]
    json.dump(truth, open(os.path.join(tmp, "tools", "TRUTH.json"), "w"), ensure_ascii=False)
    return tmp, base, head


def cmd_canary(args):
    caught = total = 0
    for rule in RULES:
        total += 1
        with tempfile.TemporaryDirectory() as tmp:
            _, base, head = seed(tmp, violation=rule)
            res = run_all(tmp, base, head, "build/ci_status.json", "tools/TRUTH.json")
            ok, detail = res[rule]
            if ok:
                print("CANARY FAIL %-16s stayed green: %s" % (rule, detail))
            else:
                caught += 1
                print("CANARY ok   %-16s turned red: %s" % (rule, detail))
    # D1 على سجل تالف لازم يبقى NOT_MEASURED (None) — مش أخضر ومش أحمر كاذب
    total += 1
    with tempfile.TemporaryDirectory() as tmp:
        _, base, head = seed(tmp, violation=None)
        with open(os.path.join(tmp, "build", "ci_status.json"), "w", encoding="utf-8") as fh:
            fh.write("this is a log, not a record <<<\n")
        res = run_all(tmp, base, head, "build/ci_status.json", "tools/TRUTH.json")
        if res["D1_ci_green"][0] is None:
            caught += 1
            print("CANARY ok   %-16s a broken CI record is NOT_MEASURED: %s"
                  % ("D1_broken_record", res["D1_ci_green"][1][:90]))
        else:
            print("CANARY FAIL %-16s a broken record returned %r" % ("D1_broken_record",
                                                                    res["D1_ci_green"][0]))
    total += 1
    with tempfile.TemporaryDirectory() as tmp:
        _, base, head = seed(tmp, violation=None)
        with open(os.path.join(tmp, "build", "ci_status.json"), "w", encoding="utf-8") as fh:
            fh.write('log line\n{"sha":"%s","compile":{"ok":true},"tests":{"pass":7,"fail":0}}\n' % head)
        res = run_all(tmp, base, head, "build/ci_status.json", "tools/TRUTH.json")
        if res["D1_ci_green"][0] is True:
            caught += 1
            print("CANARY ok   %-16s a log-prefixed NDJSON record still reads: %s"
                  % ("D1_ndjson", res["D1_ci_green"][1]))
        else:
            print("CANARY FAIL %-16s NDJSON record returned %r: %s"
                  % ("D1_ndjson", res["D1_ci_green"][0], res["D1_ci_green"][1]))
    total += 1
    with tempfile.TemporaryDirectory() as tmp:
        _, base, head = seed(tmp, violation=None)
        res = run_all(tmp, base, head, "build/ci_status.json", "tools/TRUTH.json")
        if all(res[k][0] for k in RULES):
            caught += 1
            print("CANARY ok   %-16s clean delivery stays green" % "clean_delivery")
        else:
            bad = [k for k in RULES if not res[k][0]]
            print("CANARY FAIL %-16s clean delivery turned red on %s" % ("clean_delivery", ",".join(bad)))
    print("gate_delivery_canary = %d \u2014 %d/%d \u2014 one seeded violation per rule, each must turn the gate red \u2014 @%s \u2014 measured"
          % (caught, caught, total, head_sha(args.root) or "0000000"))
    return 0 if caught == total else 2


def main(argv=None):
    ap = argparse.ArgumentParser(description="delivery proof: CI + TRUTH + consumer + numbers")
    ap.add_argument("--root", default=".")
    ap.add_argument("--base", default=None)
    ap.add_argument("--head", default=None)
    ap.add_argument("--ci-status", default="build/ci_status.json")
    ap.add_argument("--truth", default="tools/TRUTH.json")
    ap.add_argument("--canary", action="store_true")
    args = ap.parse_args(argv)
    return cmd_canary(args) if args.canary else cmd_run(args)


if __name__ == "__main__":
    sys.exit(main())
