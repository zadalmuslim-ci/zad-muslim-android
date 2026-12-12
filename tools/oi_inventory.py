#!/usr/bin/env python3
"""جرد مصادر oi/: path · size · sha256 · head_1mb_sha256 · tail_1mb_sha256

  python3 tools/oi_inventory.py ROOT                  # TSV على stdout
  python3 tools/oi_inventory.py ROOT --out inv.tsv     # ملف
  python3 tools/oi_inventory.py ROOT --sample 30       # عيّنة ميكانيكية (stderr)
  python3 tools/oi_inventory.py --selftest             # اختبار ذاتي

العيّنة: ترتيب بالمسار، والعنصر رقم floor(k*N/30) لـk=1..30.
أي ملف أكبر من --max-sample-mb يستبدل بالأقرب اللي بعده (ثم اللي قبله) ويُعلَن.
"""
import argparse, hashlib, math, os, sys

CHUNK = 1 << 20


def hash_file_full_and_head(path):
    full = hashlib.sha256()
    head = hashlib.sha256()
    first = True
    with open(path, "rb") as f:
        while True:
            b = f.read(CHUNK)
            if not b:
                break
            full.update(b)
            if first:
                head.update(b)
                first = False
    return full.hexdigest(), head.hexdigest()


def hash_tail(path, size):
    with open(path, "rb") as f:
        start = max(0, size - CHUNK)
        f.seek(start)
        return hashlib.sha256(f.read(CHUNK)).hexdigest()


def walk(root):
    out = []
    for dp, _dn, fn in os.walk(root):
        for f in fn:
            p = os.path.join(dp, f)
            if os.path.isfile(p) and not os.path.islink(p):
                out.append(p)
    out.sort(key=lambda p: os.path.relpath(p, root).replace(os.sep, "/"))
    return out


def sample(paths, k, max_bytes):
    n = len(paths)
    chosen, used = [], set()
    for j in range(1, k + 1):
        i = min(n - 1, math.floor(j * n / k))
        if i in used:
            i = next((c for c in range(n) if c not in used), i)
        pick = None
        for c in list(range(i, n)) + list(range(i - 1, -1, -1)):
            if c in used:
                continue
            if os.path.getsize(paths[c]) <= max_bytes:
                pick = c
                break
        if pick is None:
            continue
        used.add(pick)
        chosen.append((paths[i], paths[pick]))
    return chosen


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("root", nargs="?")
    ap.add_argument("--out")
    ap.add_argument("--sample", type=int, default=0)
    ap.add_argument("--max-sample-mb", type=float, default=5.0)
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()

    if a.selftest:
        import subprocess, tempfile
        d = tempfile.mkdtemp()
        p = os.path.join(d, "x.bin")
        with open(p, "wb") as f:
            f.write(bytes(range(256)) * 8000)
        size = os.path.getsize(p)
        data = open(p, "rb").read()
        full, head = hash_file_full_and_head(p)
        tail = hash_tail(p, size)
        exp_full = subprocess.run(["sha256sum", p], capture_output=True, text=True).stdout.split()[0]
        ok = (
            full == exp_full
            and head == hashlib.sha256(data[:CHUNK]).hexdigest()
            and tail == hashlib.sha256(data[-CHUNK:]).hexdigest()
            and size == len(data)
        )
        files = [os.path.join(d, "f%02d" % i) for i in range(30)]
        for i, f in enumerate(files):
            with open(f, "wb") as fh:
                fh.write(b"x" * (i + 1))
        got = [os.path.basename(w) for _w, w in sample(files, 30, 5 << 20)]
        ok = ok and len(got) == 30 and len(set(got)) == 30 and got[0] == "f01"
        # مرجع مستقل لـN=5189 (ملفات حقيقية بحجم ١ بايت)
        d2 = tempfile.mkdtemp()
        paths_n = []
        for i in range(5189):
            f = os.path.join(d2, "p%05d" % i)
            open(f, "wb").write(b"x")
            paths_n.append(f)
        ref = [min(5188, (k * 5189) // 30) for k in range(1, 31)]
        got_n = [int(os.path.basename(g)[1:]) for _w, g in sample(paths_n, 30, 10 ** 12)]
        ok = ok and got_n == ref and len(set(got_n)) == 30
        print("SELFTEST", "OK" if ok else "FAIL", "| size", size, "| sample", got[:3], "...", got[-1])
        return 0 if ok else 1

    if not a.root:
        ap.error("root مطلوب (أو --selftest)")
    paths = walk(a.root)
    out = sys.stdout if not a.out else open(a.out, "w", encoding="utf-8", newline="\n")
    out.write("path\tsize\tsha256\thead_1mb_sha256\ttail_1mb_sha256\n")
    total = 0
    for p in paths:
        size = os.path.getsize(p)
        full, head = hash_file_full_and_head(p)
        tail = hash_tail(p, size)
        rel = os.path.relpath(p, a.root).replace(os.sep, "/")
        out.write("\t".join([rel, str(size), full, head, tail]) + "\n")
        total += size
    if a.out:
        out.close()
    sys.stderr.write("files=%d bytes=%d\n" % (len(paths), total))
    if a.sample:
        mx = int(a.max_sample_mb * (1 << 20))
        for want, got in sample(paths, a.sample, mx):
            tag = " (substituted)" if want != got else ""
            sys.stderr.write("SAMPLE\t%s%s\n" % (os.path.relpath(got, a.root).replace(os.sep, "/"), tag))
    return 0


if __name__ == "__main__":
    sys.exit(main())
