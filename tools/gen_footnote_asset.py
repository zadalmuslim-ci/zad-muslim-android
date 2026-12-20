#!/usr/bin/env python3
# © زاد المسلم · 2026
"""يولّد أصل الحواشي المشحون من `tools/FOOTNOTE_SPANS.tsv`.

الأصل الواحد هو الـTSV (وكيل المحتوى بيجدّده)، والـasset بيتولّد منه هنا — واحد بيولّد والتاني بيتحقق
(`tools/gate_footnote_asset.py`). الشكل:

    FNSP1
    sha256=<بصمة متن الـTSV كما هو>
    count=<عدد الأسطر>
    key\tvol\tsec\tfrom\tto        (مرتّبة: key, vol, sec, from)

الأعمدة الخمسة إلزامية، والأرقام صحيحة، و`to > from` وإلا السطر بيترفض والاسكربت بيفشل — عشان ما يدخلش
موضع مقلوب يقصّ متن بدل حاشية.
"""
import hashlib
import io
import os
import sys

TSV = "tools/FOOTNOTE_SPANS.tsv"
ASSET = "app/src/main/assets/footnote_spans.bin"


def rows(path):
    out = []
    with io.open(path, encoding="utf-8") as f:
        for n, line in enumerate(f, 1):
            s = line.rstrip("\n").rstrip("\r")
            if not s.strip():
                continue
            if n == 1 and ("key" in s.split("\t")[0] or "from" in s):
                continue  # رأس
            f5 = s.split("\t")
            if len(f5) < 5:
                raise SystemExit("سطر %d: أعمدة أقل من ٥ — %r" % (n, s[:80]))
            key = f5[0].strip()
            try:
                vol, sec, a, b = int(f5[1]), int(f5[2]), int(f5[3]), int(f5[4])
            except ValueError:
                raise SystemExit("سطر %d: رقم مش صحيح — %r" % (n, s[:80]))
            if b <= a:
                raise SystemExit("سطر %d: to<=from (%d<=%d) — موضع مقلوب" % (n, b, a))
            if not key:
                raise SystemExit("سطر %d: مفتاح فاضي" % n)
            out.append((key, vol, sec, a, b))
    out.sort()
    return out


def body(rs):
    return "".join("%s\t%d\t%d\t%d\t%d\n" % r for r in rs)


def main():
    if not os.path.isfile(TSV):
        raise SystemExit("مفيش %s — الأصل الواحد لسه ما اتولّدش" % TSV)
    rs = rows(TSV)
    if not rs:
        raise SystemExit("%s فاضي — مش هولّد أصل فاضي" % TSV)
    b = body(rs)
    text = "FNSP1\nsha256=%s\ncount=%d\n%s" % (hashlib.sha256(b.encode("utf-8")).hexdigest(), len(rs), b)
    os.makedirs(os.path.dirname(ASSET), exist_ok=True)
    tmp = ASSET + ".tmp"
    with io.open(tmp, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)
    os.replace(tmp, ASSET)
    print("asset=%s spans=%d sha256=%s" % (ASSET, len(rs), hashlib.sha256(b.encode("utf-8")).hexdigest()))


if __name__ == "__main__":
    main()
