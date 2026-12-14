#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G131: كل ملف `.lzma` في شجرة الكتب بصيغة LZMA-alone — مش XZ ولا أي حاجة تانية.

ليه بوابة: ١٢ ديسمبر ٢٠٢٦ وصل `ola01.lzma` من برّه بصيغة **XZ** (ترويسة `fd 37 7a 58 5a`) واتشحن
في الشجرة. التطبيق بيقرا بـ`LZMAInputStream` بس، و`FORMAT_ALONE` هو اللي بيقبل الترويسة
`5d 00 00 80 00 ff`. يعني الكتاب كان هيفضل FailClosed على جهاز المستخدم، وكل البوابات التانية
(بصمة، مانيفست، عدّ ملفات) كانت هتفضل خضرا لأنها بتقيس البايتات مش بتفكّها.

القياس: أول ٤ بايت من كل ملف. المقبول: `5d 00 00 80` (lc=3,lp=0,pb=2 — اللي الشجرة كلها عليه)
أو `02 00 00 20`. أي ترويسة تانية (ومنها XZ وgzip وzstd) = FAIL بالاسم.
"""
import os
from gate_scanned import scanned

NAME = "كل ملف .lzma في الشجرة بصيغة LZMA-alone (مش XZ)"
DIRS = ("app/src/main/assets/vol/data/oi_lz", "app/src/main/assets/data/oi_lz")
OK = (b"\x5d\x00\x00\x80", b"\x02\x00\x00\x20")


def run(root):
    files = []
    for d in DIRS:
        full = os.path.join(root, d)
        if not os.path.isdir(full):
            continue
        for f in sorted(os.listdir(full)):
            if f.endswith(".lzma"):
                files.append(os.path.join(full, f))
    if not files:
        return None, "مفيش ملفات .lzma في الشجرة — مفيش حاجة تتقاس (N/A مش PASS)"
    bad = []
    for p in files:
        with open(p, "rb") as fh:
            h = fh.read(4)
        if h not in OK:
            with open(p, "rb") as fh:
                full = fh.read(6)
            bad.append("%s (ترويسة %s)" % (os.path.basename(p), full.hex()))
    if bad:
        return False, "ملفات بترويسة مش LZMA-alone=%d — %s" % (len(bad), " · ".join(bad[:5]))
    return True, ("ملفات=%d كلها LZMA-alone (5d 00 00 80)" % len(files)) + " · " + scanned(len(files), 'lzma-files')


def gate_lzma_format(root):
    return run(root)


CANARY = {
    # ملف بترويسة XZ ⇒ البوابة لازم تحمرّ. لو عدّت يبقى مش بتقيس.
    "G131": ("__files__", [
        ("app/src/main/assets/vol/data/oi_lz/canary_xz01.lzma",
         b"\xfd7zXZ\x00\x00\x01\x02\x03"),
    ]),
}
