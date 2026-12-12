#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تثبيت المتمم على شجرة فيها سجلات موجودة: صفر حذف، صفر تكرار، وإضافة الأعمدة الناقصة بس."""
import json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))

def load_seed():
    with open(os.path.join(HERE, "mutammim_seed.json"), encoding="utf-8") as f:
        return json.load(f)

def merge(path, cols, new_rows, key="id"):
    existing, head = [], []
    if os.path.exists(path):
        lines = [l for l in open(path, encoding="utf-8").read().splitlines() if l.strip()]
        if lines:
            head = lines[0].split("\t")
            existing = [dict(zip(head, l.split("\t"))) for l in lines[1:]]
    # الأعمدة الموجودة بتفضل كلها (key/name/status وغيرها) والجديد بيتضاف في الآخر
    out_cols = list(head) + [c for c in cols if c not in head]
    added_cols = [c for c in cols if c not in head]
    have = {r.get(key) for r in existing}
    added = [r for r in new_rows if r.get(key) not in have]
    all_rows = existing + added
    ALIAS = {"key": "id", "name": "decision"}
    for r in all_rows:
        for col, src in ALIAS.items():
            if col in out_cols and not (r.get(col) or "").strip() and (r.get(src) or "").strip():
                r[col] = r[src]
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write("\t".join(out_cols) + "\n")
        for r in all_rows:
            f.write("\t".join(str(r.get(c, "")).replace("\t", " ") for c in out_cols) + "\n")
    return len(existing), len(added), added_cols

def main(tree):
    seed = load_seed()
    cols = seed["columns"]
    for name, rows, rel in (("DEFECTS", seed["defects"], "tools/DEFECTS.tsv"),
                            ("QUEUE", seed["queue"], "tools/QUEUE.tsv")):
        old, add, ac = merge(os.path.join(tree, rel), cols, rows)
        print("MERGE %s existing=%d added=%d new_columns=%s" % (name, old, add, ",".join(ac) or "-"))
    dcols = ["id", "decision", "reason", "rejected", "owner", "cycle", "evidence"]
    old, add, ac = merge(os.path.join(tree, "tools/DECISIONS.tsv"), dcols, seed["decisions"])
    print("MERGE DECISIONS existing=%d added=%d new_columns=%s" % (old, add, ",".join(ac) or "-"))
    for rel, head in (("tools/ALERTS.tsv", ["id","ts","cycle","kind","what","where","owner",
                                            "next_step","state","proof","deadline","reason","reopen"]),
                      ("tools/provenance.tsv", ["path","source_ref","owner"])):
        p = os.path.join(tree, rel)
        if not os.path.exists(p):
            open(p, "w", encoding="utf-8").write("\t".join(head) + "\n")
            print("CREATED %s" % rel)
    print("INSTALL_OK")
    return 0

if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "."))
