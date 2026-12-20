#!/usr/bin/env python3
"""Gate: any generated report/file that mentions a permanently-cancelled item FAILS.

Usage:
  gate_cancelled.py --terms PATH FILE [FILE ...]   check files -> exit 0 PASS / 1 FAIL
  gate_cancelled.py --canary                       self-test: planted term must FAIL, clean text must PASS

The terms list is deliberately NOT in this repo. It lives in the agent workspace and
is passed in with --terms PATH (or the CANCELLED_TERMS environment variable). Keeping
it out of git keeps personal data out of the app repository; the list is derived from
the owner's own messages, so any agent can re-derive it.

The list file is Markdown with a ```terms``` fenced block, one term per line.
--canary uses its own built-in fake terms, so the self-test needs no data file at all
and still passes in a fresh clone where the real list does not exist.
"""
import re, sys, os, tempfile

TASHKEEL = re.compile(r"[\u0617-\u061A\u064B-\u0652\u0670\u0640]")
CANARY_TERMS = ["__canary_planted_term__", "بند تجريبي وهمي"]

def norm(s):
    s = TASHKEEL.sub("", s)
    s = s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
    s = s.replace("ى", "ي").replace("ة", "ه")
    return re.sub(r"\s+", " ", s).lower()

def parse_terms(path):
    if not path:
        sys.exit("gate: no terms list — pass --terms PATH or set CANCELLED_TERMS")
    if not os.path.isfile(path):
        sys.exit("gate: terms file not found: %s" % path)
    txt = open(path, encoding="utf-8").read()
    m = re.search(r"```terms\n(.*?)```", txt, re.S)
    if not m:
        sys.exit("gate: no ```terms``` block in %s" % path)
    ts = [t.strip() for t in m.group(1).splitlines() if t.strip()]
    if not ts:
        sys.exit("gate: ```terms``` block in %s is empty" % path)
    return ts

def check(text, ts):
    n = norm(text)
    return [(i, n.count(norm(t))) for i, t in enumerate(ts) if norm(t) in n]

def canary():
    ts = CANARY_TERMS
    planted = "تقرير تجريبي: " + ts[0] + " اتأكد."
    clean = "تقرير تجريبي: تسع تقديمات مؤكدة، صفر ردود جديدة."
    with tempfile.TemporaryDirectory() as d:
        p1, p2 = os.path.join(d, "planted.txt"), os.path.join(d, "clean.txt")
        open(p1, "w", encoding="utf-8").write(planted)
        open(p2, "w", encoding="utf-8").write(clean)
        fail_on_planted = bool(check(open(p1, encoding="utf-8").read(), ts))
        pass_on_clean = not check(open(p2, encoding="utf-8").read(), ts)
    ok = fail_on_planted and pass_on_clean
    print("CANARY %s — planted=%s clean=%s terms=%d (built-in)" %
          ("PASS" if ok else "FAIL",
           "FAIL(hit)" if fail_on_planted else "PASS(no hit)",
           "PASS(no hit)" if pass_on_clean else "FAIL(hit)", len(ts)))
    return 0 if ok else 1

def main(argv):
    if "--canary" in argv:
        return canary()
    terms_path = os.environ.get("CANCELLED_TERMS")
    files = []
    i = 0
    while i < len(argv):
        a = argv[i]
        if a == "--terms":
            if i + 1 >= len(argv):
                sys.exit("gate: --terms needs a path")
            terms_path = argv[i + 1]
            i += 2
            continue
        if a.startswith("--terms="):
            terms_path = a.split("=", 1)[1]
        elif not a.startswith("-"):
            files.append(a)
        i += 1
    ts = parse_terms(terms_path)
    if not files:
        print("gate: give at least one file, or --canary")
        return 2
    missing = [f for f in files if not os.path.isfile(f)]
    if missing:
        sys.exit("gate: input file not found: %s" % ", ".join(missing))
    bad = 0
    for f in files:
        hits = check(open(f, encoding="utf-8", errors="replace").read(), ts)
        if hits:
            bad += 1
            print("FAIL %s — %d cancelled item(s): %s" % (f, len(hits),
                  ", ".join("#%d x%d" % (i + 1, c) for i, c in hits)))
        else:
            print("PASS %s" % f)
    return 1 if bad else 0

if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
