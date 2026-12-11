#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تقرير حجم الـAPK: الحجم بالبايت · أكبر المداخل المضغوطة · عدد ملفات dex والكلاسات · كتلة التوقيع.

ليه سكربت في الشجرة مش heredoc جوه الـworkflow: أول نسخة كانت heredoc جوه `run: |` والـYAML
كسر المسافة البادئة، فالخطوة طلعت `python3 - <<'PY'` بلا سكريبت وفشلت بعد ما البناء نفسه نجح.
السكربت هنا بيتشغّل ويتقاس محليًا قبل أي دفع.

Usage:
    python3 tools/apk_size_report.py --out RESULTS            # بيختار أكبر APK في outputs/apk
    python3 tools/apk_size_report.py --apk path/to.apk --out DIR
"""
import argparse
import glob
import json
import os
import struct
import sys
import zipfile

CAP_MIB = 100.0


def pick_apk(root, variant):
    pats = []
    if variant:
        pats.append(os.path.join(root, "app", "build", "outputs", "apk", variant, "**", "*.apk"))
    for v in ("ship", "release", "ciTest", "debug"):
        pats.append(os.path.join(root, "app", "build", "outputs", "apk", v, "**", "*.apk"))
    for p in pats:
        found = [f for f in glob.glob(p, recursive=True) if os.path.isfile(f)]
        if found:
            return max(found, key=os.path.getsize)
    return None


def signature_pairs(path):
    """كل زوج في APK Signing Block: المعرّف والحجم — بيقيس اللي التوقيع كتبه فعلًا."""
    b = open(path, "rb").read()
    magic = b"APK Sig Block 42"
    i = b.rfind(magic)
    if i < 0:
        return []
    size_footer = int.from_bytes(b[i - 8:i], "little")
    start = i + 16 - size_footer - 8
    pos, end, out = start + 8, i - 8, []
    while pos + 12 <= end:
        ln = int.from_bytes(b[pos:pos + 8], "little")
        pid = int.from_bytes(b[pos + 8:pos + 12], "little")
        out.append({"id": "0x%08x" % pid, "size": ln})
        if ln <= 0:
            break
        pos += 8 + ln
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--apk")
    ap.add_argument("--variant")
    ap.add_argument("--out", default="RESULTS")
    ap.add_argument("--top", type=int, default=10)
    a = ap.parse_args()

    apk = a.apk or pick_apk(a.root, a.variant)
    if not apk or not os.path.isfile(apk):
        print("no APK found under app/build/outputs/apk — nothing measured")
        return 1
    size = os.path.getsize(apk)
    z = zipfile.ZipFile(apk)
    inf = z.infolist()
    top = sorted(((i.compress_size, i.file_size, i.filename) for i in inf), reverse=True)[:a.top]
    dex = [i for i in inf if i.filename.endswith(".dex")]
    classes = 0
    for d in dex:
        head = z.read(d.filename)[:112]
        if len(head) >= 100:
            classes += struct.unpack_from("<I", head, 96)[0]
    out = {
        "apk": apk,
        "bytes": size,
        "MiB": round(size / 1048576.0, 2),
        "cap_MiB": CAP_MIB,
        "over_cap": size / 1048576.0 > CAP_MIB,
        "entries": len(inf),
        "compressed_total": sum(i.compress_size for i in inf),
        "uncompressed_total": sum(i.file_size for i in inf),
        "dex_files": len(dex),
        "classes": classes,
        "top": [{"compressed": c, "raw": r, "name": n} for c, r, n in top],
        "signature_pairs": signature_pairs(apk),
    }
    os.makedirs(a.out, exist_ok=True)
    with open(os.path.join(a.out, "release_size.json"), "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    print("APK_SIZE bytes=%d MiB=%.2f cap=%.0f over=%s dex=%d classes=%d entries=%d"
          % (size, size / 1048576.0, CAP_MIB, out["over_cap"], len(dex), classes, len(inf)))
    for c, r, n in top:
        print("  %8.2f MiB  raw %8.2f MiB  %s" % (c / 1048576.0, r / 1048576.0, n))
    for p in out["signature_pairs"]:
        print("  sig %s size=%d" % (p["id"], p["size"]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
