#!/usr/bin/env python3
# © زاد المسلم · 2026
"""جرد الأقسام اللي عنوانها موجود ومتنها فاضي أو شظية — على الشجرة المشحونة.

المخرج: TSV صف لكل قسم (file, index, title, body_len, trace_flag) + ملخص لكل كتاب.
trace_flag = العمود ٦ في tools/TITLES_PROVENANCE.tsv لو للقسم صف أثر ('' لو مفيش).
"""
import glob, json, lzma, os, re, sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
SHORT = int(sys.argv[2]) if len(sys.argv) > 2 else 20

def books(root):
    for base in ("app/src/main/assets/data/oi_lz", "app/src/main/assets/vol/data/oi_lz"):
        d = os.path.join(root, base)
        for f in sorted(glob.glob(os.path.join(d, "*.lzma"))):
            if "_idx" in os.path.basename(f):
                continue
            raw = lzma.decompress(open(f, "rb").read(), format=lzma.FORMAT_AUTO).decode("utf-8", "replace")
            m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
            if not m:
                continue
            arr = json.loads(raw[m.end():].rstrip().rstrip(";"))
            yield os.path.basename(f), arr

trace = {}
tp = os.path.join(ROOT, "tools", "TITLES_PROVENANCE.tsv")
if os.path.isfile(tp):
    for ln in open(tp, encoding="utf-8"):
        q = ln.rstrip("\n").split("\t")
        if len(q) < 6:
            continue
        try:
            trace[(os.path.basename(q[0]), int(q[1]))] = q[5]
        except ValueError:
            pass

rows, per_book = [], {}
nb = nsec = 0
for name, arr in books(ROOT):
    nb += 1
    e0 = s20 = 0
    for i, it in enumerate(arr):
        if not isinstance(it, list) or len(it) < 2:
            continue
        nsec += 1
        t = (it[0] or "").strip()
        b = (it[1] or "").strip()
        if not t:
            continue
        L = len(b)
        if L == 0 or L < SHORT:
            flag = trace.get((name, i), "")
            rows.append((name, i, t, L, flag))
            if L == 0:
                e0 += 1
            else:
                s20 += 1
    if e0 or s20:
        per_book[name] = (e0, s20, len(arr))

with open("/tmp/empty_scan.tsv", "w", encoding="utf-8", newline="") as f:
    f.write("file\tindex\ttitle\tbody_len\ttrace_flag\n")
    for r in rows:
        f.write("%s\t%d\t%s\t%d\t%s\n" % (r[0], r[1], r[2].replace("\t", " "), r[3], r[4]))

print("كتب=%d · أقسام=%d · فاضي٠=%d · شظية<20=%d · كتب_فيها_مشكلة=%d" % (
    nb, nsec, sum(v[0] for v in per_book.values()), sum(v[1] for v in per_book.values()), len(per_book)))
print("--- كل كتاب فيه مشكلة (فاضي٠ / شظية / إجمالي أقسام الكتاب) ---")
for name, (e0, s20, tot) in sorted(per_book.items(), key=lambda kv: -(kv[1][0] + kv[1][1])):
    print("%-22s %7d %7d %8d" % (name, e0, s20, tot))
