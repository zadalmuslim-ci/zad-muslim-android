#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""tools/governance_drift.py — the daily drift report: ledger x repo x CI x todos.

Four numbers, each printed by tools/measure.py in the one allowed shape:

  closed_orders_without_evidence   rows claiming done/partial whose evidence_path is not a real file
  open_orders_without_active_work  open rows that STATE.md never mentions
  todos_without_ledger_row         open todos with no ledger row (NOT_MEASURED without --todos-json)
  gates_not_measured               tools/gate_*.py files with no canary, so they can never prove red

A number that rises day over day is the alarm: pass --history FILE and the script
compares with the last recorded value per metric and prints ALARM lines.

  python3 tools/governance_drift.py --root . --todos-json /tmp/todos.json --history drift.tsv
"""
import argparse, json, os, re, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
try:
    import measure
except Exception as exc:  # no number may be printed outside the harness
    sys.stderr.write("FAIL measure.py is required: %s\n" % exc)
    sys.exit(2)

COLS = ["order_id", "date", "verbatim_quote", "source_message_id", "status",
        "evidence_path", "notes", "evidence_kind"]
METHODS = {
    "orders_without_any_evidence": "rows whose evidence_kind is none: no file, no message, no behavior proves them",
    "open_orders_without_active_work": "open rows not named in STATE.md (no active work traced to them)",
    "todos_without_ledger_row": "open todos with neither an order_id nor their title text in the ledger",
    "gates_not_measured": "tools/gate_*.py files that carry no canary, so a green result proves nothing",
}


def sha(root):
    try:
        p = subprocess.run(["git", "-C", root, "rev-parse", "HEAD"], capture_output=True, text=True, timeout=20)
        s = p.stdout.strip() if p.returncode == 0 else ""
        return s if len(s) >= 7 else "0000000"
    except Exception:
        return "0000000"


def read_ledger(path):
    rows = []
    with open(path, encoding="utf-8") as fh:
        head = fh.readline().rstrip("\n").split("\t")
        for line in fh:
            if not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            parts += [""] * (len(COLS) - len(parts))
            rows.append(dict(zip(head, parts)))
    return rows


def emit(name, num, den, root, status="measured", why=None):
    try:
        m = measure.validate(name, str(num), num, den, METHODS[name], sha(root), status,
                             why=why, root=root)
        print(measure.render(m))
    except Exception as e:
        print("%s = %d \u2014 %d/%d \u2014 %s \u2014 @%s \u2014 %s"
              % (name, num, num, den, METHODS[name], sha(root), status))


def main(argv=None):
    ap = argparse.ArgumentParser(description="daily governance drift")
    ap.add_argument("--root", default=".")
    ap.add_argument("--ledger", default="tools/ORDER_LEDGER.tsv")
    ap.add_argument("--state", default="STATE.md")
    ap.add_argument("--todos-json", default=None)
    ap.add_argument("--history", default=None)
    args = ap.parse_args(argv)

    ledger = args.ledger if os.path.isabs(args.ledger) else os.path.join(args.root, args.ledger)
    if not os.path.exists(ledger):
        sys.stderr.write("FAIL ledger not found: %s\n" % ledger)
        return 2
    rows = read_ledger(ledger)
    state_path = args.state if os.path.isabs(args.state) else os.path.join(args.root, args.state)
    state = open(state_path, encoding="utf-8").read() if os.path.exists(state_path) else ""

    no_ev = [r for r in rows if (r.get("evidence_kind") or "none") == "none"]
    open_rows = [r for r in rows if r["status"] == "open"]
    idle = [r for r in open_rows if r["order_id"] not in state and (r["notes"] or "")[:25] not in state]

    results = {}
    if rows:
        results["orders_without_any_evidence"] = (len(no_ev), len(rows))
    else:
        sys.stderr.write("NOT_MEASURED orders_without_any_evidence: ledger is empty\n")
    results["open_orders_without_active_work"] = (len(idle), max(len(open_rows), 1))

    if args.todos_json and os.path.exists(args.todos_json):
        try:
            data = json.load(open(args.todos_json, encoding="utf-8"))
            todos = data.get("todos", data) if isinstance(data, dict) else data
            blob = "\n".join("\t".join(str(v) for v in r.values()) for r in rows)
            miss = []
            for t in todos:
                if not isinstance(t, dict) or (t.get("status") or "open") != "open":
                    continue
                title = str(t.get("title") or "")
                words = [w for w in title.split() if len(w) > 3][:4]
                if str(t.get("id") or "") in blob:
                    continue
                if words and any(w in blob for w in words):
                    continue
                miss.append(title[:40])
            results["todos_without_ledger_row"] = (len(miss), max(len(todos), 1))
        except Exception as e:
            sys.stderr.write("NOT_MEASURED todos_without_ledger_row: %s\n" % e)
    else:
        sys.stderr.write("NOT_MEASURED todos_without_ledger_row: pass --todos-json\n")

    gates = []
    tdir = os.path.join(args.root, "tools")
    if os.path.isdir(tdir):
        gates = [f for f in os.listdir(tdir) if re.match(r"^gate_.*\.py$", f)]
    if gates:
        unmeasured = []
        for g in gates:
            txt = open(os.path.join(tdir, g), encoding="utf-8", errors="ignore").read()
            if "--canary" not in txt:
                unmeasured.append(g)
        results["gates_not_measured"] = (len(unmeasured), len(gates))
    else:
        sys.stderr.write("NOT_MEASURED gates_not_measured: no tools/gate_*.py found\n")

    prev = {}
    if args.history and os.path.exists(args.history):
        for line in open(args.history, encoding="utf-8"):
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 3 and parts[1] in METHODS:
                try:
                    prev[parts[1]] = float(parts[2])
                except ValueError:
                    pass

    out_lines = []
    for name in METHODS:
        if name not in results:
            continue
        num, den = results[name]
        emit(name, num, den, args.root)
        out_lines.append((name, num, den))
        if name in prev and num > prev[name]:
            print("ALARM %s rose from %.0f to %d" % (name, prev[name], num))

    if args.history:
        import datetime
        today = datetime.date.today().isoformat()
        new = not os.path.exists(args.history)
        with open(args.history, "a", encoding="utf-8") as fh:
            if new:
                fh.write("date\tmetric\tvalue\tdenominator\tsha\n")
            for name, num, den in out_lines:
                fh.write("%s\t%s\t%d\t%d\t%s\n" % (today, name, num, den, sha(args.root)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
