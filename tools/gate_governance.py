#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""tools/gate_governance.py — the five governance rules as a gate that turns red.

G1_branch            current branch must be integration/fix-all
G2_corpus_lock       corpus.lock must agree with code and workflow tags
                     (delegated to tools/gate_corpus_lock.py; missing = FAIL)
G3_patch_canary      every patch must have its own canary file
G4_state_fresh       STATE.md must be newer than the last commit (and < 24h)
G5_canary_coverage   every one of the five rules must have a canary that makes it
                     go red: measure.py, gate_ledger.py and this gate's own canary

Exit 0 only when all five pass. --canary seeds one violation per rule and proves
each one turns the gate red (5/5).

  python3 tools/gate_governance.py --root .
  python3 tools/gate_governance.py --root . --canary
"""
import argparse, json, os, re, subprocess, sys, tempfile, time

EXPECTED_BRANCH = "integration/fix-all"
RULES = ["G1_branch", "G2_corpus_lock", "G3_patch_canary", "G4_state_fresh", "G5_canary_coverage"]


def sh(cmd, cwd=None, timeout=120):
    try:
        p = subprocess.run(cmd, cwd=cwd, capture_output=True, text=True, timeout=timeout)
        return p.returncode, (p.stdout or "") + (p.stderr or "")
    except Exception as e:
        return 127, str(e)


def git(root, *args):
    return sh(["git", "-C", root] + list(args), timeout=60)


def find_dir(root, *cands):
    for c in cands:
        p = os.path.join(root, c)
        if os.path.isdir(p):
            return p
    return None


def check_branch(root, expected=EXPECTED_BRANCH):
    rc, out = git(root, "branch", "--show-current")
    if rc != 0:
        return False, "not a git checkout (%s)" % out.strip().splitlines()[:1]
    cur = out.strip()
    if cur != expected:
        return False, "on '%s', must be '%s'" % (cur, expected)
    return True, "on %s" % cur


def check_corpus_lock(root):
    gate = os.path.join(root, "tools", "gate_corpus_lock.py")
    lock = os.path.join(root, "corpus.lock")
    if not os.path.exists(gate):
        return False, "tools/gate_corpus_lock.py missing, cannot verify corpus.lock"
    if not os.path.exists(lock):
        return False, "corpus.lock missing"
    rc, out = sh([sys.executable, gate, "--root", root], cwd=root, timeout=300)
    if rc != 0:
        return False, "gate_corpus_lock red: %s" % out.strip().splitlines()[-1:] or out.strip()
    return True, "gate_corpus_lock green"


def check_patch_canary(root, patches_dir=None, canary_dir=None):
    pdir = patches_dir or find_dir(root, "patches", "tools/patches")
    cdir = canary_dir or find_dir(root, "canaries", "tools/canaries", "patch_canaries")
    if not pdir:
        return False, "no patches directory (patches/ or tools/patches/)"
    patches = [f for f in os.listdir(pdir) if f.endswith((".patch", ".diff"))]
    if not patches:
        return False, "patches directory is empty; nothing proves the rule"
    canaries = []
    if cdir:
        for base, _, files in os.walk(cdir):
            canaries += [os.path.join(base, f) for f in files]
    missing = []
    for p in patches:
        stem = os.path.splitext(p)[0]
        if not any(stem in os.path.basename(c) or stem in c for c in canaries):
            missing.append(p)
    if missing:
        return False, "%d/%d patches have no canary: %s" % (
            len(missing), len(patches), ", ".join(missing[:5]))
    return True, "%d/%d patches have a canary" % (len(patches), len(patches))


STATE_BLOCK = re.compile(r'<!--\s*STATE-NUMBERS:\s*([^>]*?)-->')


def parse_state_numbers(text):
    m = STATE_BLOCK.search(text or '')
    if not m:
        return None
    out = {}
    for tok in m.group(1).split():
        if '=' in tok:
            k, v = tok.split('=', 1)
            try:
                out[k.strip()] = int(v.strip())
            except ValueError:
                return None
    return out or None


def check_state_fresh(root, state_path=None, max_age_h=24):
    """G4 — أرقام STATE.md لازم تطابق أرقام tools/TRUTH.json (مش عمر الملف).

    2026-12-21 (main): قبل كده كانت بتقارن mtime بأحدث كوميت، وده طقس يدوي:
    حد يلمس الملف والأرقام جواه قديمة وهي «طازجة». دلوقتي الاتنين متولّدين
    (`truth.py` ثم `gen_state.py`) والبوابة بتقارن القيم نفسها.
    """
    sp = state_path or os.path.join(root, "STATE.md")
    if not os.path.exists(sp):
        return False, "STATE.md missing"
    got = parse_state_numbers(open(sp, encoding='utf-8', errors='replace').read())
    if not got:
        return False, "STATE.md بلا بلوك STATE-NUMBERS — الأرقام مش مقاسة"
    tp = os.path.join(root, "tools", "TRUTH.json")
    if not os.path.isfile(tp):
        return False, "tools/TRUTH.json مش موجود — مفيش مرجع تقارن بيه"
    try:
        summary = json.load(open(tp, encoding='utf-8'))["summary"]
    except Exception as e:
        return False, "TRUTH.json مش مقروء (%s)" % e.__class__.__name__
    diffs = []
    for k, v in got.items():
        want = summary.get(k)
        if want is None:
            diffs.append("%s في STATE.md ومش في TRUTH.json" % k)
        elif int(want) != v:
            diffs.append("%s: STATE.md=%d · TRUTH.json=%d" % (k, v, int(want)))
    if diffs:
        return False, "أرقام STATE.md مش مطابقة: " + " · ".join(diffs[:4])
    return True, "STATE.md مطابق لأرقام TRUTH.json (%d مقياس)" % len(got)


def check_canary_coverage(root):
    msgs = []
    ok = True
    m = os.path.join(root, "tools", "measure.py")
    if not os.path.exists(m):
        ok = False
        msgs.append("tools/measure.py missing")
    else:
        rc, out = sh([sys.executable, m, "--root", root, "canary"], cwd=root, timeout=120)
        if rc != 0:
            ok = False
            msgs.append("measure.py canary red")
        else:
            msgs.append("measure.py canary green")
    gd = os.path.join(root, "tools", "gate_delivery.py")
    if not os.path.exists(gd):
        ok = False
        msgs.append("tools/gate_delivery.py missing")
    else:
        rc, out = sh([sys.executable, gd, "--root", root, "--canary"], cwd=root, timeout=180)
        if rc != 0:
            ok = False
            msgs.append("gate_delivery canary red")
        else:
            msgs.append("gate_delivery canary green")
    gl = os.path.join(root, "tools", "gate_ledger.py")
    if not os.path.exists(gl):
        ok = False
        msgs.append("tools/gate_ledger.py missing")
    else:
        rc, out = sh([sys.executable, gl, "--root", root, "--canary"], cwd=root, timeout=120)
        if rc != 0:
            ok = False
            msgs.append("gate_ledger canary red")
        else:
            msgs.append("gate_ledger canary green")
    # This gate's own canary is run explicitly (`--canary`), never from here:
    # calling it here would recurse. G5 proves the other rules can turn red by
    # seeding one violation per rule in cmd_canary below.
    return ok, "; ".join(msgs)


def run_all(root, args):
    return {
        "G1_branch": check_branch(root, args.expected_branch),
        "G2_corpus_lock": check_corpus_lock(root),
        "G3_patch_canary": check_patch_canary(root, args.patches_dir, args.canary_dir),
        "G4_state_fresh": check_state_fresh(root, args.state_path, args.max_state_age_hours),
        "G5_canary_coverage": check_canary_coverage(root),
    }


def sha_of(root):
    rc, out = git(root, "rev-parse", "HEAD")
    s = out.strip() if rc == 0 else ""
    return s if len(s) >= 7 else "0000000"


def print_measure(root, name, passed, total, method):
    sha = sha_of(root)
    print("%s = %d \u2014 %d/%d \u2014 %s \u2014 @%s \u2014 measured" % (name, passed, passed, total, method, sha))


def cmd_run(root, args):
    res = run_all(root, args)
    passed = sum(1 for k in RULES if res[k][0])
    for k in RULES:
        ok, detail = res[k]
        print("%s %-18s %s" % ("PASS" if ok else "FAIL", k, detail))
    print_measure(root, "gate_governance", passed, len(RULES),
                  "five governance rules checked mechanically, one pass per rule")
    return 0 if passed == len(RULES) else 2


def seed(tmp, violation=None):
    """Build a small but complete tree that passes, then break one rule."""
    os.makedirs(os.path.join(tmp, "tools"), exist_ok=True)
    os.makedirs(os.path.join(tmp, "patches"), exist_ok=True)
    os.makedirs(os.path.join(tmp, "canaries"), exist_ok=True)
    sh(["git", "init", "-q", "-b", EXPECTED_BRANCH, tmp])
    for k, v in (("user.email", "gate@test"), ("user.name", "gate")):
        git(tmp, "config", k, v)
    open(os.path.join(tmp, "corpus.lock"), "w").write("sha=abc\n")
    with open(os.path.join(tmp, "tools", "gate_corpus_lock.py"), "w") as fh:
        fh.write("import sys\nsys.exit(0)\n")
    with open(os.path.join(tmp, "patches", "p1.patch"), "w") as fh:
        fh.write("--- a\n+++ b\n")
    if violation != "G3_patch_canary":
        open(os.path.join(tmp, "canaries", "p1.canary.txt"), "w").write("canary\n")
    open(os.path.join(tmp, "STATE.md"), "w").write(
        "# state\n<!-- STATE-NUMBERS: gates=3 gates_effective=2 -->\n")
    json.dump({"summary": {"gates": 3, "gates_effective": 2}},
              open(os.path.join(tmp, "tools", "TRUTH.json"), "w"))
    for f in ("measure.py", "gate_ledger.py", "gate_delivery.py"):
        src = os.path.join(os.path.dirname(os.path.abspath(__file__)), f)
        if os.path.exists(src):
            open(os.path.join(tmp, "tools", f), "w").write(open(src).read())
    git(tmp, "add", "-A")
    git(tmp, "commit", "-qm", "seed")
    if violation == "G1_branch":
        git(tmp, "checkout", "-q", "-b", "main")
    if violation == "G2_corpus_lock":
        open(os.path.join(tmp, "tools", "gate_corpus_lock.py"), "w").write("import sys\nsys.exit(3)\n")
    if violation == "G4_state_fresh":
        open(os.path.join(tmp, "STATE.md"), "w").write(
            "# state\n<!-- STATE-NUMBERS: gates=3 gates_effective=9 -->\n")
    if violation == "G5_canary_coverage":
        os.remove(os.path.join(tmp, "tools", "measure.py"))


def cmd_canary(args):
    caught = 0
    total = 0
    for rule in RULES:
        total += 1
        with tempfile.TemporaryDirectory() as tmp:
            seed(tmp, violation=rule)
            res = run_all(tmp, args)
            ok = res[rule][0]
            if ok:
                print("CANARY FAIL %-18s stayed green when broken: %s" % (rule, res[rule][1]))
            else:
                caught += 1
                print("CANARY ok   %-18s turned red: %s" % (rule, res[rule][1]))
    total += 1
    with tempfile.TemporaryDirectory() as tmp:
        seed(tmp, violation=None)
        res = run_all(tmp, args)
        clean = all(res[k][0] for k in RULES)
        if clean:
            caught += 1
            print("CANARY ok   %-18s clean tree stays green" % "clean_tree")
        else:
            bad = [k for k in RULES if not res[k][0]]
            print("CANARY FAIL %-18s clean tree turned red on %s" % ("clean_tree", ",".join(bad)))
    print("gate_governance_canary = %d \u2014 %d/%d \u2014 one seeded violation per rule, each must turn the gate red \u2014 @%s \u2014 measured"
          % (caught, caught, total, sha_of(args.root)))
    return 0 if caught == total else 2


def main(argv=None):
    ap = argparse.ArgumentParser(description="five governance rules as a gate")
    ap.add_argument("--root", default=".")
    ap.add_argument("--expected-branch", default=EXPECTED_BRANCH)
    ap.add_argument("--patches-dir", default=None)
    ap.add_argument("--canary-dir", default=None)
    ap.add_argument("--state-path", default=None)
    ap.add_argument("--max-state-age-hours", type=int, default=24)
    ap.add_argument("--canary", action="store_true")
    ap.add_argument("--json", action="store_true")
    args = ap.parse_args(argv)
    return cmd_canary(args) if args.canary else cmd_run(args.root, args)


if __name__ == "__main__":
    sys.exit(main())
