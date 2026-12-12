#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تعبئة مدخلات المتمم من الشجرة الحقيقية. كل أمر بيطبع FILLED أو INPUTS=0 وسببه.

  python3 tools/mutammim_fill.py bid        --tree .   # مسار أجزاء البداية والنهاية
  python3 tools/mutammim_fill.py screens    --tree .   # سجل الشاشات من الكود
  python3 tools/mutammim_fill.py perf       --tree . --from-adb-dump gfx.txt
  python3 tools/mutammim_fill.py dict       --tree .   # قاموس الإملاء من المحتوى
  python3 tools/mutammim_fill.py provenance --tree .   # مصدر كل ملف محتوى
"""
import argparse, glob, json, os, re, sys

def cfgp(tree): return os.path.join(tree, "tools/mutammim.json")
def load(tree):
    with open(cfgp(tree), encoding="utf-8") as f: return json.load(f)
def save(tree, c):
    with open(cfgp(tree), "w", encoding="utf-8") as f:
        json.dump(c, f, ensure_ascii=False, indent=1)
def files(tree, pats):
    out = []
    for p in pats: out += sorted(glob.glob(os.path.join(tree, p), recursive=True))
    return [p for p in out if os.path.isfile(p)]

def cmd_bid(tree):
    hits = []
    for f in files(tree, ["assets/**/*.js", "app/src/main/assets/**/*.js"]):
        try:
            if "DB.bid[" in open(f, encoding="utf-8", errors="ignore").read(200000):
                hits.append(os.path.relpath(f, tree))
        except OSError: pass
    if not hits:
        print("INPUTS=0 FILLED=0 WHY=NO_BID_PARTS searched=assets/**/*.js")
        return 1
    d = os.path.dirname(hits[0])
    c = load(tree); c.setdefault("probes", {}).setdefault("bid", {})["parts_glob"] = d + "/*.js"
    save(tree, c)
    print("FILLED bid_glob=%s/*.js files=%d sample=%s" % (d, len(hits), hits[0]))
    return 0

SCREEN_RE = re.compile(r"fun\s+([A-Z]\w*Screen)\s*\(")
ROUTE_RE = re.compile(r'(?:route|navRoute|ROUTE)\s*[:=]\s*"([^"]+)"')

SCREEN_COLS = ["screen", "source_file", "content_glob", "min_chars", "route"]


def normalize_screens(tree):
    """لو فيه سجل موجود (من tools/gen_screens_tsv.py) بيكمّل الأعمدة الناقصة بلا حذف صف."""
    path = os.path.join(tree, "tools/screens.tsv")
    if not os.path.exists(path):
        return None
    lines = [l for l in open(path, encoding="utf-8").read().splitlines() if l.strip()]
    if not lines:
        return None
    head = lines[0].split("\t")
    rows = [dict(zip(head, l.split("\t"))) for l in lines[1:]]
    kt = files(tree, ["app/src/main/**/*.kt"])
    routes = {}
    for f in kt:
        txt = open(f, encoding="utf-8", errors="ignore").read()
        for m in ROUTE_RE.findall(txt):
            routes.setdefault(m, m)
    out = ["\t".join(SCREEN_COLS)]
    for r in rows:
        name = r.get("screen") or r.get(head[0]) or "?"
        route = r.get("route") or routes.get(name, "")
        out.append("\t".join([name, r.get("source_file", ""), r.get("content_glob", ""),
                              r.get("min_chars", "200") or "200", route]))
    open(path, "w", encoding="utf-8").write("\n".join(out) + "\n")
    print("NORMALIZED screens=%d cols=%s" % (len(rows), ",".join(SCREEN_COLS)))
    return len(rows)


def cmd_screens(tree):
    n = normalize_screens(tree)
    if n:
        return 0
    kt = files(tree, ["app/src/main/**/*.kt"])
    rows, seen = [], set()
    for f in kt:
        txt = open(f, encoding="utf-8", errors="ignore").read()
        names = SCREEN_RE.findall(txt)
        routes = ROUTE_RE.findall(txt)
        for i, n in enumerate(names):
            if n in seen: continue
            seen.add(n)
            route = routes[i] if i < len(routes) else ""
            rows.append((n, os.path.relpath(f, tree), "", "200", route))
    if not rows:
        print("INPUTS=0 FILLED=0 WHY=NO_SCREENS_FOUND searched=app/src/main/**/*.kt")
        return 1
    with open(os.path.join(tree, "tools/screens.tsv"), "w", encoding="utf-8") as fh:
        fh.write("screen\tsource_file\tcontent_glob\tmin_chars\troute\n")
        for r in rows: fh.write("\t".join(r) + "\n")
    no_route = sum(1 for r in rows if not r[4]); no_content = sum(1 for r in rows if not r[2])
    print("FILLED screens=%d no_route=%d no_content_glob=%d" % (len(rows), no_route, no_content))
    return 0

def cmd_perf(tree, dump):
    if not dump or not os.path.exists(dump):
        print("INPUTS=0 FILLED=0 WHY=NO_DUMP (شغّل: adb shell dumpsys gfxinfo <pkg> framestats > gfx.txt)")
        return 1
    frames = janky = worst = 0
    head = None
    for line in open(dump, encoding="utf-8", errors="ignore"):
        line = line.strip()
        if line.startswith("Flags,"):
            head = line.split(","); continue
        if head and re.match(r"^\d+,", line):
            v = line.split(",")
            if len(v) < len(head): continue
            row = dict(zip(head, v))
            try:
                iv = int(row["IntendedVsync"]); fc = int(row["FrameCompleted"])
            except (KeyError, ValueError): continue
            ms = (fc - iv) / 1e6
            frames += 1; worst = max(worst, int(ms))
            if ms > 16.7: janky += 1
    if not frames:
        print("INPUTS=0 FILLED=0 WHY=NO_FRAMES_IN_DUMP")
        return 1
    rep = {"frames_total": frames, "janky_frames": janky, "worst_freeze_ms": worst}
    json.dump(rep, open(os.path.join(tree, "tools/perf_report.json"), "w"), indent=1)
    print("FILLED perf_report frames=%d janky=%d worst_ms=%d" % (frames, janky, worst))
    return 0

WORD_RE = re.compile(r"[\u0621-\u064A]{3,}")
def cmd_dict(tree):
    c = load(tree); pats = c.get("probes", {}).get("spelling", {}).get("globs", ["assets/data/*.js"])
    fs = files(tree, pats)
    if not fs:
        print("INPUTS=0 FILLED=0 WHY=NO_CONTENT searched=%s" % ",".join(pats)); return 1
    counts = {}
    for f in fs:
        for w in WORD_RE.findall(open(f, encoding="utf-8", errors="ignore").read()):
            counts[w] = counts.get(w, 0) + 1
    vocab = sorted(w for w, n in counts.items() if n >= 2)
    with open(os.path.join(tree, "tools/spelling_dict.txt"), "w", encoding="utf-8") as fh:
        fh.write("\n".join(vocab) + "\n")
    print("FILLED dict words=%d vocab=%d hapax=%d" % (len(counts), len(vocab), len(counts) - len(vocab)))
    return 0

def cmd_provenance(tree):
    src = os.path.join(tree, "tools/SOURCES.tsv")
    if not os.path.exists(src):
        print("INPUTS=0 FILLED=0 WHY=NO_SOURCES_TSV expected=tools/SOURCES.tsv cols: path_pattern<TAB>source_ref")
        return 1
    lines = [l for l in open(src, encoding="utf-8").read().splitlines() if l.strip()]
    head = lines[0].split("\t"); rows = [dict(zip(head, l.split("\t"))) for l in lines[1:]]
    out = ["path\tsource_ref\towner"]
    c = load(tree); pats = c.get("probes", {}).get("provenance", {}).get("globs", ["assets/data/*.js"])
    n = 0
    for f in files(tree, pats):
        rel = os.path.relpath(f, tree)
        ref = ""
        for r in rows:
            if glob.fnmatch.fnmatch(rel, r.get("path_pattern", "")) or rel.startswith(r.get("path_pattern", "\0")):
                ref = r.get("source_ref", ""); break
        out.append("%s\t%s\t%s" % (rel, ref, rows[0].get("owner", "") if rows else ""))
        n += 1
    open(os.path.join(tree, "tools/provenance.tsv"), "w", encoding="utf-8").write("\n".join(out) + "\n")
    print("FILLED provenance files=%d sourced=%d" % (n, sum(1 for l in out[1:] if l.split("\t")[1])))
    return 0

def main():
    ap = argparse.ArgumentParser(); ap.add_argument("cmd"); ap.add_argument("--tree", default=".")
    ap.add_argument("--from-adb-dump", default="")
    a = ap.parse_args(); tree = os.path.abspath(a.tree)
    if a.cmd == "bid": return cmd_bid(tree)
    if a.cmd == "screens": return cmd_screens(tree)
    if a.cmd == "perf": return cmd_perf(tree, a.from_adb_dump)
    if a.cmd == "dict": return cmd_dict(tree)
    if a.cmd == "provenance": return cmd_provenance(tree)
    print("unknown cmd"); return 2

if __name__ == "__main__": sys.exit(main())
