#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تغطية خط المصحف لنص المصحف المشحون — مسبار مقيس، مش رأي.

بيقرا محارف `app/src/main/assets/quran.js` (النص المطابق لـKFGQPC حفص V3.0 بالبايت) وبيعدّ
اللي مش موجود في cmap الخط اللي بيرسمه فعلًا (`ZadMushaf.KFQPC_ASSET`).

ليه: محرف واحد مش في الخط بيتحول لخط تاني (أو مربّع) في نص ديني. القياس 2026-12-13:
الخط المشحون ناقص U+00AB وU+00BB وU+0622 — ٦ مواضع في النص (٤ «آ» + علامتي تنصيص) — فبتترسم
من خط تاني جوه آية. وده مش تخمين: العدد من cmap الملف نفسه.

بلا اعتماديات: قارئ cmap (صيغة ٤ و١٢) مكتوب هنا، لأن `import fontTools` من `tools/` بيقع على
`tools/numbers.py` اللي بيحجب `numbers` بتاع المكتبة القياسية.

الاستخدام:  python3 tools/font_cov_quran.py [--root .] [--font path]
كود الخروج: 0 = صفر محرف ناقص · 1 = فيه محارف ناقصة (عيب مفتوح) · 2 = مفيش ملف يُقاس
"""
import argparse
import collections
import os
import struct
import sys

QURAN = os.path.join("app", "src", "main", "assets", "quran.js")
DEFAULT_FONT = os.path.join("app", "src", "main", "assets", "fonts", "KFGQPCUthmanicScriptHAFS.ttf")


def _tables(blob):
    if blob[:4] not in (b"\x00\x01\x00\x00", b"true", b"OTTO"):
        raise ValueError("مش ملف sfnt")
    num = struct.unpack(">H", blob[4:6])[0]
    out = {}
    for i in range(num):
        off = 12 + i * 16
        tag = blob[off:off + 4].decode("latin-1")
        o, ln = struct.unpack(">II", blob[off + 8:off + 16])
        out[tag] = (o, ln)
    return out


def cmap_codepoints(blob):
    tabs = _tables(blob)
    if "cmap" not in tabs:
        return set()
    base = tabs["cmap"][0]
    n = struct.unpack(">H", blob[base + 2:base + 4])[0]
    best = None
    for i in range(n):
        rec = base + 4 + i * 8
        pid, eid, off = struct.unpack(">HHI", blob[rec:rec + 8])
        fmt = struct.unpack(">H", blob[base + off:base + off + 2])[0]
        # Unicode BMP (3,1) وصيغة ٤، أو (3,10)/(0,x) وصيغة ١٢
        score = {(3, 1): 2, (3, 10): 3, (0, 4): 3, (0, 6): 3}.get((pid, eid), 0)
        if fmt == 12:
            score += 10
        if best is None or score > best[0]:
            best = (score, base + off, fmt)
    if best is None:
        return set()
    _, o, fmt = best
    cps = set()
    if fmt == 4:
        segx2 = struct.unpack(">H", blob[o + 6:o + 8])[0]
        seg = segx2 // 2
        ends = struct.unpack(">%dH" % seg, blob[o + 14:o + 14 + segx2])
        starts = struct.unpack(">%dH" % seg, blob[o + 16 + segx2:o + 16 + 2 * segx2])
        deltas = struct.unpack(">%dh" % seg, blob[o + 16 + 2 * segx2:o + 16 + 3 * segx2])
        ro_base = o + 16 + 3 * segx2
        ranges = struct.unpack(">%dH" % seg, blob[ro_base:ro_base + segx2])
        for i in range(seg):
            for c in range(starts[i], ends[i] + 1):
                if c == 0xFFFF:
                    continue
                if ranges[i] == 0:
                    gid = (c + deltas[i]) & 0xFFFF
                else:
                    gi = ro_base + 2 * i + ranges[i] + 2 * (c - starts[i])
                    if gi + 2 > len(blob):
                        continue
                    gid = struct.unpack(">H", blob[gi:gi + 2])[0]
                    if gid:
                        gid = (gid + deltas[i]) & 0xFFFF
                if gid:
                    cps.add(c)
    elif fmt == 12:
        ngroups = struct.unpack(">I", blob[o + 12:o + 16])[0]
        for i in range(ngroups):
            g = o + 16 + i * 12
            s, e, _g = struct.unpack(">III", blob[g:g + 12])
            cps |= set(range(s, e + 1))
    return cps


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--font", default=None)
    a = ap.parse_args(argv)
    qp = os.path.join(a.root, QURAN)
    fp = a.font or os.path.join(a.root, DEFAULT_FONT)
    if not os.path.isfile(qp) or not os.path.isfile(fp):
        print("N/A — ملف ناقص: %s / %s" % (qp, fp))
        return 2
    text = open(qp, encoding="utf-8").read()
    cps = collections.Counter(ord(c) for c in text if ord(c) > 0x7F)
    cmap = cmap_codepoints(open(fp, "rb").read())
    missing = {c: n for c, n in cps.items() if c not in cmap}
    print("الخط=%s · محارف_النص=%d · في_الخط=%d · ناقص=%d · مواضع_ناقصة=%d"
          % (os.path.basename(fp), len(cps), len(cps) - len(missing), len(missing), sum(missing.values())))
    for c, n in sorted(missing.items()):
        print("  U+%04X %r ×%d" % (c, chr(c), n))
    return 0 if not missing else 1


if __name__ == "__main__":
    sys.exit(main())
