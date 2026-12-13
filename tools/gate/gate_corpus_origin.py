#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G183: كل كتاب في الكوربس المشحون له أصل بايت-ببايت **بره** مسار الشحن.

ليه بوابة (قرار main 2026-12-13): التطبيق بيشحن الكوربس جوّه `assets/vol/data/oi_lz`،
و`corpus/archive/oi_lz` (١٢٢ ملف) **مش نسخة مطابقة** للمشحون: النسخ القديمة هناك مقسّمة
على أجزاء وبإملاء مختلف، و٥٩ كتاب من ١٢٤ كان فيهم فرق حقيقي عن المشحون — و٢٧ كتاب
(منهم «عمدة القاري» و«معجم البلدان» و٢٥ كتاب لابن القيم) ملهمش أي نص في شجرة main خالص.
يعني لو الـAPK ضاع أو اتبنى من فرع ناقص، النص الكامل يضيع.

القياس: `corpus/archive/oi_lz_full/MANIFEST.tsv` هو سجل الشحنة (ملف · كتاب · بايت ·
sha256 · sha256 للنص · حروف · أقسام · مسار الشحن). البوابة بتطلب لكل صف **ملف بنفس الاسم
ونفس الـsha256** في `corpus/archive/oi_lz_full/`. ملف ناقص أو محتوى اتغيّر أو كتاب اتسجّل
بفهرس بس (مفيش ملف متن) = FAIL بالاسم.

    python3 tools/gate/gate_corpus_origin.py <tree>
    python3 tools/gate/gate_corpus_origin.py <tree> --json
"""
import hashlib
import json
import os
import sys

GID = "G183"
NAME = "كل ملف في الكوربس المشحون له أصل مطابق بالبايت بره assets (corpus/archive/oi_lz_full)"
MANIFEST = "corpus/archive/oi_lz_full/MANIFEST.tsv"
ORIGIN = "corpus/archive/oi_lz_full"


def _sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def load_manifest(root):
    path = os.path.join(root, MANIFEST)
    if not os.path.isfile(path):
        return None
    rows = []
    with open(path, encoding="utf-8") as fh:
        for line in fh:
            line = line.rstrip("\n")
            if not line.strip() or line.startswith("#"):
                continue
            p = line.split("\t")
            if len(p) < 8:
                continue
            rows.append({"file": p[0], "book": p[1], "bytes": p[2], "sha256": p[3],
                         "sha256_text": p[4], "chars": p[5], "sections": p[7]})
    return rows


def run(root):
    rows = load_manifest(root)
    if rows is None:
        return None, "مفيش %s — مفيش سجل شحنة يتقاس" % MANIFEST
    if not rows:
        return False, "سجل الشحنة فاضي — صفر صف يعني مفيش أصل لأي كتاب"

    origin_dir = os.path.join(root, ORIGIN)
    present = {}
    if os.path.isdir(origin_dir):
        for f in os.listdir(origin_dir):
            if f.endswith(".lzma"):
                present[f] = None

    missing, changed = [], []
    for r in rows:
        p = os.path.join(origin_dir, r["file"])
        if not os.path.isfile(p):
            missing.append(r["file"])
            continue
        got = _sha256(p)
        present[r["file"]] = got
        if got != r["sha256"]:
            changed.append(r["file"])

    # كتاب اتسجّل بفهرسه بس (مفيش ولا ملف متن) = الكتاب نفسه مش محفوظ
    bodies = {}
    for r in rows:
        if not r["file"].endswith("_idx.lzma"):
            bodies[r["book"]] = bodies.get(r["book"], 0) + 1
    no_body = sorted({r["book"] for r in rows} - set(bodies))

    books = len({r["book"] for r in rows})
    chars = sum(int(r["chars"]) for r in rows if r["chars"].isdigit())
    detail = "كتب=%d · ملفات=%d · أصل_مطابق=%d · حروف=%d" % (
        books, len(rows), len(rows) - len(missing) - len(changed), chars)
    if missing or changed or no_body:
        bits = []
        if missing:
            bits.append("ناقص=%d (%s)" % (len(missing), " · ".join(missing[:5])))
        if changed:
            bits.append("محتوى_متغيّر=%d (%s)" % (len(changed), " · ".join(changed[:5])))
        if no_body:
            bits.append("كتاب_بلا_متن=%d (%s)" % (len(no_body), " · ".join(no_body[:5])))
        return False, detail + " — " + " | ".join(bits)
    return True, detail + " · صفر ناقص · صفر متغيّر"


def gate_corpus_origin(root):
    return run(root)


CANARY = {
    # صف في سجل الشحنة لملف مش موجود في مجلد الأصل ⇒ البوابة لازم تحمرّ.
    "G183": ("__append__", (MANIFEST,
                            "canary_missing01.lzma\tcanary\t1\t" + "0" * 64 + "\t" + "0" * 64
                            + "\t1\t1\t1\tassets/vol/data/oi_lz/canary_missing01.lzma\n")),
}


def _selftest():
    """إثبات إن البوابة بتحمرّ فعلًا: شجرة مؤقتة بسجل شحنة وملف ناقص، وملف ببايت زايد."""
    import shutil
    import tempfile
    base = tempfile.mkdtemp()
    try:
        d = os.path.join(base, ORIGIN)
        os.makedirs(d)
        good = os.path.join(d, "ok01.lzma")
        open(good, "wb").write(b"abc")
        sha = _sha256(good)
        row = "ok01.lzma\tbook\t3\t%s\t%s\t3\t3\t1\tassets/vol/data/oi_lz/ok01.lzma\n" % (sha, sha)
        open(os.path.join(d, "MANIFEST.tsv"), "w", encoding="utf-8").write(row)
        a = run(base)
        open(os.path.join(d, "MANIFEST.tsv"), "a", encoding="utf-8").write(
            "gone01.lzma\tbook2\t3\t" + "0" * 64 + "\t" + "0" * 64 + "\t3\t3\t1\tx\n")
        b = run(base)
        open(os.path.join(d, "MANIFEST.tsv"), "w", encoding="utf-8").write(row)
        open(good, "wb").write(b"abd")
        c = run(base)
        ok = (a[0] is True) and (b[0] is False) and (c[0] is False)
        print("%s SELFTEST %s — سليم=%s ناقص=%s متغيّر=%s" % (GID, "PASS" if ok else "FAIL", a[0], b[0], c[0]))
        return 0 if ok else 1
    finally:
        shutil.rmtree(base, ignore_errors=True)


if __name__ == "__main__":
    if "--selftest" in sys.argv:
        sys.exit(_selftest())
    tree = sys.argv[1] if len(sys.argv) > 1 else "."
    ok, msg = run(tree)
    print("%s %s — %s" % (GID, "PASS" if ok else ("N/A" if ok is None else "FAIL"), msg))
    sys.exit(0 if ok else 1)
