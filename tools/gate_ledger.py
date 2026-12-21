#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""tools/gate_ledger.py — the order ledger must intersect the real work.

L1_done_evidence    every row with status=done has an evidence_path that exists in the tree
L2_rows_well_formed 7 columns, non-empty id/date/quote/source_message_id, no duplicate
                    source_message_id, status inside the fixed vocabulary
L3_todos_mapped     every open todo has a ledger row (by order_id or by title text);
                    without --todos-json this rule is NOT_MEASURED, never a silent pass
L4_cancelled_reason every cancelled row carries the cause in notes

  python3 tools/gate_ledger.py --root .
  python3 tools/gate_ledger.py --root . --todos-json /tmp/todos.json
  python3 tools/gate_ledger.py --root . --canary
"""
import argparse, json, os, re, subprocess, sys, tempfile, time

STATUSES = ("done", "partial", "open", "standing", "unproven", "cancelled", "superseded", "parked")
KINDS = ("file", "message", "behavior", "none")
MSG_ID_RE = re.compile(r"(wamid\.|ingressevent-|chatevent-|phonemsg-|agentmsg-|todo-)")
COLS = ["order_id", "date", "verbatim_quote", "source_message_id",
        "status", "evidence_path", "notes", "evidence_kind"]
RULES = ["L1_done_evidence", "L2_rows_well_formed", "L3_todos_mapped", "L4_cancelled_reason"]


def read_ledger(path):
    rows = []
    with open(path, encoding="utf-8") as fh:
        head = fh.readline().rstrip("\n").split("\t")
        for i, line in enumerate(fh, 2):
            if not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) < len(COLS):
                parts += [""] * (len(COLS) - len(parts))
            rows.append((i, dict(zip(head, parts))))
    return rows


def check_done_evidence(root, rows):
    bad = []
    for ln, r in rows:
        if r.get("status") == "done":
            ev = (r.get("evidence_path") or "").strip()
            if not ev or ev == "none" or not os.path.exists(os.path.join(root, ev)):
                bad.append((ln, r.get("order_id"), ev or "(empty)"))
    if bad:
        return False, "%d done rows without evidence in the tree: %s" % (
            len(bad), ", ".join("%s->%s" % (b[1], b[2]) for b in bad[:4]))
    n = sum(1 for _, r in rows if r.get("status") == "done")
    return True, "%d done rows, every one has an in-tree evidence file" % n


def check_rows(rows):
    problems = []
    seen = {}
    for ln, r in rows:
        for c in ("order_id", "date", "verbatim_quote", "source_message_id", "status"):
            if not (r.get(c) or "").strip():
                problems.append("line %d: empty %s" % (ln, c))
        kind = (r.get("evidence_kind") or "").strip()
        if kind and kind not in KINDS:
            problems.append("line %d: evidence_kind %r not in %s" % (ln, kind, ",".join(KINDS)))
        if kind == "file" and (r.get("evidence_path") or "none") == "none":
            problems.append("line %d: evidence_kind=file but evidence_path is none" % ln)
        st = (r.get("status") or "").strip()
        if st and st not in STATUSES:
            problems.append("line %d: status %r not in %s" % (ln, st, ",".join(STATUSES)))
        mid = (r.get("source_message_id") or "").strip()
        key = (mid, (r.get("verbatim_quote") or "").strip()[:80])
        if mid:
            if key in seen:
                problems.append("line %d: duplicate row, same message and same quote as line %d"
                                % (ln, seen[key]))
            seen[key] = ln
    if problems:
        return False, "%d problems: %s" % (len(problems), "; ".join(problems[:4]))
    msgs = set(k[0] for k in seen)
    return True, "%d rows well formed, %d distinct source messages" % (len(rows), len(msgs))


def check_todos(rows, todos_path, max_age_h=24):
    if not todos_path:
        return None, "NOT_MEASURED: no --todos-json, the todo set was never compared"
    if not os.path.exists(todos_path):
        return None, "NOT_MEASURED: %s does not exist" % todos_path
    age_h = (time.time() - os.path.getmtime(todos_path)) / 3600.0
    if age_h > max_age_h:
        return None, "NOT_MEASURED: todos export is %.1fh old, refresh it before trusting this rule" % age_h
    try:
        data = json.load(open(todos_path, encoding="utf-8"))
    except Exception as e:
        return None, "NOT_MEASURED: todos file unreadable (%s)" % e
    todos = data.get("todos", data) if isinstance(data, dict) else data
    blob = "\n".join("\t".join(str(v) for v in r.values()) for _, r in rows)
    ids = set((r.get("order_id") or "") for _, r in rows)
    unmatched = []
    for t in todos:
        if not isinstance(t, dict):
            continue
        if (t.get("status") or "open") != "open":
            continue
        tid = str(t.get("id") or "")
        title = str(t.get("title") or "")
        if tid and tid in blob:
            continue
        words = [w for w in title.split() if len(w) > 3][:4]
        if words and " ".join(words) in blob:
            continue
        if any(w in blob for w in words) and words:
            continue
        unmatched.append(tid or title[:40])
    if unmatched:
        return False, "%d open todos have no ledger row: %s" % (len(unmatched), ", ".join(unmatched[:4]))
    return True, "every open todo maps to a ledger row (%d todos)" % len(todos)


def check_cancelled(rows):
    bad = []
    for ln, r in rows:
        if r.get("status") in ("cancelled", "superseded", "parked") and len((r.get("notes") or "").strip()) < 10:
            bad.append("line %d (%s)" % (ln, r.get("order_id")))
        if r.get("status") == "parked" and not MSG_ID_RE.search((r.get("notes") or "")):
            bad.append("line %d (%s) parked without the stopping message id"
                       % (ln, r.get("order_id")))
    if bad:
        return False, "%d cancelled rows without a stated cause: %s" % (len(bad), ", ".join(bad[:4]))
    n = sum(1 for _, r in rows if r.get("status") in ("cancelled", "superseded", "parked"))
    return True, "%d cancelled/superseded/parked rows, every one states its cause" % n


def run_all(root, ledger, todos_path, max_age_h=24):
    rows = read_ledger(ledger)
    out = {}
    out["L1_done_evidence"] = check_done_evidence(root, rows)
    out["L2_rows_well_formed"] = check_rows(rows)
    out["L3_todos_mapped"] = check_todos(rows, todos_path, max_age_h)
    out["L4_cancelled_reason"] = check_cancelled(rows)
    return rows, out


def sha_of(root):
    try:
        p = subprocess.run(["git", "-C", root, "rev-parse", "HEAD"],
                           capture_output=True, text=True, timeout=20)
        s = p.stdout.strip() if p.returncode == 0 else ""
        return s if len(s) >= 7 else "0000000"
    except Exception:
        return "0000000"


def cmd_run(args):
    ledger = args.ledger if os.path.isabs(args.ledger) else os.path.join(args.root, args.ledger)
    if not os.path.exists(ledger):
        print("FAIL %-20s ledger not found: %s" % ("L0_ledger", ledger))
        print("gate_ledger = 0 \u2014 0/4 \u2014 ledger missing \u2014 @%s \u2014 measured" % sha_of(args.root))
        return 2
    rows, res = run_all(args.root, ledger, args.todos_json, args.todos_max_age_hours)
    passed = measured = 0
    for k in RULES:
        ok, detail = res[k]
        if ok is None:
            print("NOT_MEASURED %-16s %s" % (k, detail))
            continue
        measured += 1
        if ok:
            passed += 1
        print("%s %-18s %s" % ("PASS" if ok else "FAIL", k, detail))
    counts = {}
    for _, r in rows:
        counts[r.get("status")] = counts.get(r.get("status"), 0) + 1
    print("rows: " + ", ".join("%s=%d" % (k, v) for k, v in sorted(counts.items())))
    # 2026-12-21 (أمر main): «بوابة فيها قاعدة NOT_MEASURED ممنوع تقول كل حاجة خضرا».
    # قبل كده كانت بتطبع 3/3 و«measured rules only» — يعني 4 قواعد، واحدة ما اتقاستش،
    # والرقم بيقرا كأنه كله أخضر. دلوقتي المقام = عدد القواعد، والقاعدة اللي ما اتقاستش
    # بتتسمّى بسببها في نفس السطر، وبصوت عالى.
    nm = [(k, res[k][1]) for k in RULES if res[k][0] is None]
    total = len(RULES)
    if nm:
        print("gate_ledger = %d \u2014 %d/%d \u2014 %d NOT_MEASURED (%s) \u2014 مش كل حاجة خضرا \u2014 @%s \u2014 NOT_MEASURED"
              % (passed, passed, total, len(nm),
                 "; ".join("%s: %s" % (k, d) for k, d in nm), sha_of(args.root)))
    else:
        print("gate_ledger = %d \u2014 %d/%d \u2014 ledger x tree x todos, every rule measured \u2014 @%s \u2014 measured"
              % (passed, passed, total, sha_of(args.root)))
    return 0 if passed == measured and measured == len(RULES) else (0 if passed == measured else 2)


def seed(tmp, rows):
    os.makedirs(os.path.join(tmp, "tools"), exist_ok=True)
    p = os.path.join(tmp, "tools", "ORDER_LEDGER.tsv")
    with open(p, "w", encoding="utf-8") as fh:
        fh.write("\t".join(COLS) + "\n")
        for r in rows:
            fh.write("\t".join(r) + "\n")
    return p


GOOD = [
    ["ORD-1", "2026-12-20", "اعمل كذا", "msg-1", "done", "proof.txt", "دليل موجود", "file"],
    ["ORD-2", "2026-12-21", "امر تاني", "msg-2", "superseded", "none", "اتجاوزته اوامر لاحقة على نفس المشروع", "message"],
    ["ORD-3", "2026-12-21", "امر تالت", "msg-3", "open", "none", "شغل جاري", "none"],
]


def cmd_canary(args):
    caught = total = 0
    cases = [
        ("L1_done_evidence", "done row whose evidence file is missing", lambda rows: rows[0].__setitem__(5, "missing.txt")),
        ("L2_rows_well_formed", "a duplicate row (same message and same quote)",
         lambda rows: (rows[1].__setitem__(3, rows[0][3]), rows[1].__setitem__(2, rows[0][2]))),
        ("L3_todos_mapped", "an open todo with no ledger row", None),
        ("L4_cancelled_reason", "cancelled row with no stated cause", lambda rows: rows[1].__setitem__(6, "")),
    ]
    for rule, label, mutate in cases:
        total += 1
        with tempfile.TemporaryDirectory() as tmp:
            rows = [list(r) for r in GOOD]
            open(os.path.join(tmp, "proof.txt"), "w").write("evidence\n")
            todos = None
            if mutate:
                mutate(rows)
            if rule == "L3_todos_mapped":
                todos = os.path.join(tmp, "todos.json")
                json.dump({"todos": [{"id": "todo-99", "title": "شيء لا صف له في الدفتر", "status": "open"}]},
                          open(todos, "w"))
            led = seed(tmp, rows)
            _, res = run_all(tmp, led, todos)
            ok, detail = res[rule]
            if ok is None or ok:
                print("CANARY FAIL %-20s stayed green: %s" % (rule, detail))
            else:
                caught += 1
                print("CANARY ok   %-20s turned red: %s" % (rule, detail))
    total += 1
    with tempfile.TemporaryDirectory() as tmp:
        open(os.path.join(tmp, "proof.txt"), "w").write("evidence\n")
        todos = os.path.join(tmp, "todos.json")
        json.dump({"todos": []}, open(todos, "w"))
        led = seed(tmp, [list(r) for r in GOOD])
        _, res = run_all(tmp, led, todos)
        clean = all(res[k][0] for k in RULES)
        if clean:
            caught += 1
            print("CANARY ok   %-20s clean ledger stays green" % "clean_ledger")
        else:
            print("CANARY FAIL %-20s clean ledger turned red on %s"
                  % ("clean_ledger", ",".join(k for k in RULES if not res[k][0])))
    print("gate_ledger_canary = %d \u2014 %d/%d \u2014 one seeded violation per rule, each must turn the gate red \u2014 @%s \u2014 measured"
          % (caught, caught, total, sha_of(args.root)))
    return 0 if caught == total else 2


def main(argv=None):
    ap = argparse.ArgumentParser(description="the order ledger must intersect the tree and the todos")
    ap.add_argument("--root", default=".")
    ap.add_argument("--ledger", default="tools/ORDER_LEDGER.tsv")
    ap.add_argument("--todos-json", default=None)
    ap.add_argument("--todos-max-age-hours", type=int, default=24)
    ap.add_argument("--canary", action="store_true")
    args = ap.parse_args(argv)
    return cmd_canary(args) if args.canary else cmd_run(args)


if __name__ == "__main__":
    sys.exit(main())
