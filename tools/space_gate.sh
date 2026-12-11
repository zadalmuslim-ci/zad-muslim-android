#!/usr/bin/env bash
# space_gate.sh — read-only space gate for the shipped APK. It never deletes anything.
# Usage: space_gate.sh [path-to-apk]
# Exit 0 = clean, exit 1 = confirmed duplicate content or leftovers found, exit 2 = APK missing.
set -u
APK="${1:-/tmp/kt/zad2/app/build/outputs/apk/ship/app-ship.apk}"
[ -f "$APK" ] || { echo "SPACE GATE: apk missing: $APK"; exit 2; }
python3 - "$APK" <<'PY'
import sys, zipfile, hashlib, collections
apk = sys.argv[1]
z = zipfile.ZipFile(apk)
info = [(i.filename, i.file_size) for i in z.infolist() if not i.is_dir()]
total = sum(s for _, s in info)
h = collections.defaultdict(list)
for n, s in info:
    if s > 200_000:
        h[hashlib.md5(z.read(n)).hexdigest()].append((n, s))
dups = {k: v for k, v in h.items() if len(v) > 1}
wasted = sum((len(v) - 1) * v[0][1] for v in dups.values())
left = [n for n, _ in info if n.endswith(('.bak', '.orig', '.old', '.map', '.tmp'))]
print(f"SPACE GATE: apk={apk}")
print(f"SPACE GATE: entries={len(info)} uncompressed={total} bytes")
print(f"SPACE GATE: duplicate groups={len(dups)} reclaimable={wasted} bytes")
for k, v in dups.items():
    print("SPACE GATE: DUP " + " == ".join(f"{n} ({s})" for n, s in v))
print(f"SPACE GATE: leftover files={len(left)}" + ("" if not left else " " + ",".join(left)))
bad = bool(dups) or bool(left)
print(f"SPACE GATE: RESULT={'FAIL' if bad else 'PASS'} duplicates={wasted} bytes leftovers={len(left)}")
sys.exit(1 if bad else 0)
PY
