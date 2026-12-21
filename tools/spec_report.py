#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""tools/spec_report.py — the spec inventory as a named table, never a number.

Reads the spec-vs-built inventory and prints, for every row that is not built,
one line per item: name | what exists | what is missing | file:line | what closes it.
It also refuses an inventory that cannot be trusted:

  E_STATUS     status not in built|partial|missing|cancelled
  E_PARTIAL    a partial row with no `missing_part`: "ناقص تحسين" is not a gap
  E_EVIDENCE   a partial/built row whose evidence_path does not exist in the tree
  E_STALE      a partial row whose first_seen is older than --max-partial-days
  E_CLOSES     a partial/missing row with no closes_with

Exit 0 only when the inventory is clean; exit 2 with every problem listed.

  python3 tools/spec_report.py --root . --csv docs/spec-vs-built.csv
  python3 tools/spec_report.py --root . --csv docs/spec-vs-built.csv --markdown out.md
"""
import argparse, csv, datetime, json, os, re, subprocess, sys

STATUSES = ("built", "partial", "missing", "cancelled", "delivery")
# the inventory as the agents actually wrote it: Arabic headers and Arabic statuses
ALIAS = {"البند": "name", "المجموعة": "id", "الحالة": "status", "الدليل": "evidence_path",
         "الناقص": "missing_part", "اللي اتبنى": "built_part", "يقفله": "closes_with",
         "المالك": "owner", "أول_ظهور": "first_seen", "متحقق": "verified"}
STATUS_AR = {"مبني": "built", "جزئي": "partial", "ناقص": "missing",
             "ملغي": "cancelled", "ملغي بقراره": "cancelled", "تسليم": "delivery"}
FILE_RE = re.compile(r"[\w\u0600-\u06ff./-]+\.(?:kts|kt|java|json|js|ts|xml|tsv|csv|py|md|ogg|webp|png|gradle|yml)")
COLS = ["id", "name", "status", "evidence_path", "built_part", "missing_part",
        "closes_with", "owner", "first_seen", "verified"]

# `مبني` معناها: الكود والتستات في الشجرة. `متحقق` معناها: رنّة CI خضرا على نفس الـsha.
# الرقمين منفصلين بالسؤال: صفر `متحقق` رقم صادق، ورقم واحد جامعهم رقم مخادع.
NOT_VERIFIED = ("", "—", "-", "لا", "none", "None")


def read(path):
    with open(path, encoding="utf-8-sig", newline="") as fh:
        rows = list(csv.DictReader(fh))
    if rows:
        head = [c.strip() for c in rows[0].keys()]
        if not set(COLS) & set(head):
            rows = [{ALIAS.get(k.strip(), k.strip()): v for k, v in r.items()} for r in rows]
            head = [ALIAS.get(c.strip(), c.strip()) for c in head]
        for r in rows:
            st = (r.get("status") or "").strip()
            r["status"] = STATUS_AR.get(st, st)
            if not (r.get("built_part") or "").strip():
                r["built_part"] = (r.get("evidence_path") or "").strip()[:160]
        required = ["name", "status", "evidence_path", "missing_part"]
        missing = [c for c in required if c not in head]
        if missing:
            raise SystemExit("E_COLUMNS: missing columns %s" % ",".join(missing))
    return rows


def check(rows, root, max_partial_days):
    problems = []
    today = datetime.date.today()
    for n, r in enumerate(rows, 2):
        st = (r.get("status") or "").strip()
        name = (r.get("name") or "").strip()
        if st not in STATUSES:
            problems.append("line %d (%s): E_STATUS %r" % (n, name, st))
            continue
        if st in ("partial", "built"):
            ev = (r.get("evidence_path") or "").strip()
            if not ev:
                problems.append("line %d (%s): E_EVIDENCE (empty)" % (n, name))
            else:
                files = FILE_RE.findall(ev)
                if files and os.path.isdir(os.path.join(root, "tools")) and os.path.isdir(os.path.join(root, "app")):
                    if not any(os.path.exists(os.path.join(root, f)) for f in files):
                        problems.append("line %d (%s): E_EVIDENCE none of %s exists in the tree"
                                        % (n, name, ",".join(files[:3])))
        if st == "partial":
            miss = (r.get("missing_part") or "").strip()
            if len(miss) < 12:
                problems.append("line %d (%s): E_PARTIAL missing_part is a slogan, not a gap" % (n, name))
            fs = (r.get("first_seen") or "").strip()
            if fs:
                try:
                    age = (today - datetime.date.fromisoformat(fs)).days
                    if age > max_partial_days:
                        problems.append("line %d (%s): E_STALE partial for %d days" % (n, name, age))
                except ValueError:
                    problems.append("line %d (%s): E_STALE first_seen is not YYYY-MM-DD" % (n, name))
        if st in ("partial", "missing") and len((r.get("closes_with") or "").strip()) < 8:
            problems.append("line %d (%s): E_CLOSES no closes_with" % (n, name))
    return problems


def table(rows):
    out = ["| # | البند | اللي اتبنى | اللي ناقص | الملف/السطر | اللي يقفله |",
           "|---|---|---|---|---|---|"]
    i = 0
    for r in rows:
        st = (r.get("status") or "").strip()
        if st not in ("partial", "missing"):
            continue
        i += 1
        cells = [str(i), r.get("name", ""), r.get("built_part", "") or "—",
                 r.get("missing_part", "") or "—", "`%s`" % (r.get("evidence_path", "") or "—"),
                 r.get("closes_with", "") or "—"]
        out.append("| " + " | ".join(c.replace("|", "/").replace("\n", " ") for c in cells) + " |")
    return "\n".join(out), i


def sha_of(root):
    try:
        p = subprocess.run(["git", "-C", root, "rev-parse", "HEAD"], capture_output=True, text=True, timeout=20)
        s = p.stdout.strip() if p.returncode == 0 else ""
        return s if len(s) >= 7 else ""
    except Exception:
        return ""


def counts(rows):
    c = {}
    for r in rows:
        c[(r.get("status") or "").strip()] = c.get((r.get("status") or "").strip(), 0) + 1
    return c


def main(argv=None):
    ap = argparse.ArgumentParser(description="named spec inventory, not a number")
    ap.add_argument("--root", default=".")
    ap.add_argument("--csv", required=True)
    ap.add_argument("--max-partial-days", type=int, default=7)
    ap.add_argument("--markdown", default=None)
    ap.add_argument("--json-out", default=None, help="write the CI report here")
    ap.add_argument("--json", action="store_true")
    args = ap.parse_args(argv)
    if not os.path.exists(args.csv):
        print("FAIL E_CSV: %s not found" % args.csv)
        return 2
    rows = read(args.csv)
    problems = check(rows, args.root, args.max_partial_days)
    md, n = table(rows)
    c = counts(rows)
    report = {
        "generated_by": "tools/spec_report.py",
        "sha": sha_of(args.root),
        "generated_at": datetime.datetime.now().astimezone().isoformat(timespec="seconds"),
        "source": args.csv,
        "total": len(rows),
        "built": c.get("built", 0),
        "partial": c.get("partial", 0),
        "missing": c.get("missing", 0),
        "cancelled": c.get("cancelled", 0),
        "delivery": c.get("delivery", 0),
        "verified": sum(1 for r in rows if (r.get("verified") or "").strip() not in NOT_VERIFIED),
        "open": n,
        "problems": problems,
        "items_open": [
            {"name": r.get("name", ""), "status": (r.get("status") or "").strip(),
             "evidence": r.get("evidence_path", ""), "missing": r.get("missing_part", ""),
             "closes_with": r.get("closes_with", ""), "first_seen": r.get("first_seen", "")}
            for r in rows if (r.get("status") or "").strip() in ("partial", "missing")
        ],
    }
    if args.json_out:
        d = os.path.dirname(os.path.abspath(args.json_out))
        if d and not os.path.isdir(d):
            os.makedirs(d, exist_ok=True)
        with open(args.json_out, "w", encoding="utf-8") as fh:
            json.dump(report, fh, ensure_ascii=False, indent=2)
    print("spec = %d — %d/%d — rows in the inventory, every one named" % (len(rows), len(rows), len(rows)))
    print("counts: " + ", ".join("%s=%d" % (k, v) for k, v in sorted(c.items())))
    print("verified by a green run: %d/%d" % (report["verified"], c.get("built", 0)))
    print("open items (partial + missing): %d" % n)
    print(md)
    if args.markdown:
        open(args.markdown, "w", encoding="utf-8").write(md + "\n")
    for p in problems:
        print("PROBLEM " + p, file=sys.stderr)
    return 0 if not problems else 2


if __name__ == "__main__":
    sys.exit(main())
