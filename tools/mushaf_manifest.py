#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""مانيفست حزمة المصحف — مولَّد من بايتات الحزمة نفسها، مش من أي مصدر تاني.

2026-12-12 (قرار المالك عبر main): المانيفست هو مرجع التحقق، فمرجع مش مطابق للواقع = كل استيراد سليم
يترفض. الملف اللي مش مطابق هو الغلط، مش الحزمة.

المولّد بيفك كل شانك من `app/src/main/assets/mushaf_pages.pack`، ويحسب sha256 لكل مدخل من بايتاته،
ويكتب السطور `mushaf/…` في `app/src/main/assets/content_manifest.txt` (ويسيب باقي السطور زي ما هي).

  python3 tools/mushaf_manifest.py --check [--tree .]   # rc=0 مطابق · rc=1 انحراف
  python3 tools/mushaf_manifest.py --write [--tree .]   # يكتب السطور من البايتات
"""
import argparse
import hashlib
import lzma
import os
import struct
import sys
import zlib

PACK = "app/src/main/assets/mushaf_pages.pack"
MANIFEST = "app/src/main/assets/content_manifest.txt"
PREFIX = "mushaf/"


def parse_pack(path):
    buf = open(path, "rb").read()
    magic, ver, cs, cc, fc, io, total, hcrc = struct.unpack("<IIIIIQQI", buf[:40])
    if (zlib.crc32(buf[:36]) & 0xFFFFFFFF) != hcrc:
        raise SystemExit("header crc mismatch")
    ia = buf[io:]
    if (zlib.crc32(ia[:-4]) & 0xFFFFFFFF) != struct.unpack("<I", ia[-4:])[0]:
        raise SystemExit("index crc mismatch")
    coff, clen = [], []
    p = 0
    for _ in range(cc):
        o, l, _c = struct.unpack("<QII", ia[p:p + 16])
        p += 16
        coff.append(o)
        clen.append(l)
    files = {}
    pool = cc * 16 + fc * 32
    for _ in range(fc):
        po, pl, st, ln, _c, _z = struct.unpack("<IIQQII", ia[p:p + 32])
        p += 32
        files[ia[pool + po:pool + po + pl].decode("utf-8")] = (st, ln)
    return dict(buf=buf, cs=cs, cc=cc, coff=coff, clen=clen, total=total, files=files)


def entry_shas(pack):
    """sha256 لكل مدخل، من بايتاته المفكوكة. مفيش تخمين ومفيش مصدر تاني."""
    cache = {}

    def chunk(i):
        if i in cache:
            return cache[i]
        raw = pack["buf"][pack["coff"][i]:pack["coff"][i] + pack["clen"][i]]
        d = lzma.decompress(raw, format=lzma.FORMAT_RAW,
                            filters=[{"id": lzma.FILTER_LZMA2, "dict_size": pack["cs"]}])
        cache[i] = d
        return d

    out = {}
    for name, (st, ln) in pack["files"].items():
        buf = bytearray()
        pos, left = st, ln
        while left > 0:
            ci, co = pos // pack["cs"], pos % pack["cs"]
            c = chunk(ci)
            take = min(left, len(c) - co)
            buf += c[co:co + take]
            pos += take
            left -= take
        out[name] = hashlib.sha256(bytes(buf)).hexdigest()
    return out


def read_manifest(path):
    lines = open(path, encoding="utf-8").read().splitlines()
    return [l for l in lines if l]


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--write", action="store_true")
    a = ap.parse_args(argv)
    pack_path = os.path.join(a.tree, PACK)
    man_path = os.path.join(a.tree, MANIFEST)
    for p in (pack_path, man_path):
        if not os.path.isfile(p):
            print("MISSING INPUT: " + p)
            return 2

    shas = entry_shas(parse_pack(pack_path))
    want = {k: v for k, v in shas.items() if k.startswith(PREFIX)}
    lines = read_manifest(man_path)
    have = {}
    for l in lines:
        if len(l) > 66 and l[65:].startswith(PREFIX):
            have[l[65:]] = l[:64]

    changed = sorted(k for k in want if k in have and have[k] != want[k])
    added = sorted(k for k in want if k not in have)
    removed = sorted(k for k in have if k not in want)
    same = len(want) - len(changed) - len(added)

    head = ("مصطف=%d · مطابق=%d · بصمة_اتغيّرت=%d · زايد_في_المانيفست=%d · ناقص_منه=%d"
            % (len(want), same, len(changed), len(removed), len(added)))

    if a.write:
        keep = [l for l in lines if not (len(l) > 66 and l[65:].startswith(PREFIX))]
        new = ["%s %s" % (want[k], k) for k in sorted(want)]
        # السطور بتتحط مكان أول سطر mushaf/ في الترتيب، أو في الآخر لو مكانش فيه ولا سطر.
        out, placed = [], False
        for l in lines:
            if len(l) > 66 and l[65:].startswith(PREFIX):
                if not placed:
                    out.extend(new)
                    placed = True
                continue
            out.append(l)
        if not placed:
            out.extend(new)
        tmp = man_path + ".tmp"
        with open(tmp, "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(out) + "\n")
        os.replace(tmp, man_path)
        print("WROTE " + MANIFEST + " · " + head)
        return 0

    if a.check:
        bad = changed + added + removed
        print(("FAIL " if bad else "PASS ") + head +
              ("" if not bad else " · أول انحراف: " + " · ".join(bad[:3])))
        return 1 if bad else 0

    print(head)
    return 0


if __name__ == "__main__":
    sys.exit(main())
