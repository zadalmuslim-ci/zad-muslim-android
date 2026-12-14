# -*- coding: utf-8 -*-
"""G186 — `tools/MANIFEST_ALL.tsv` بيقول الحقيقة عن اللي في الباكات، سطر بسطر.

المقاس 2026-12-13: `MANIFEST_ALL.tsv` كان لسه فيه `oi_new6.pack	data/oi_lz/risala.lzma	86627`
والحزمة مفيهاش المدخل ده من `28e43636` (الفهرس الفعلي ٥ مداخل، والمانيفست كان بيقول ٦ و٢٬٦٢٨٬٨٢٩ بايت).
ملف قياس بيكذب أخطر من بوابة حمرا: أي بوابة أو تست بتقرا منه بتقيس ماضي مش منتج.

**القاعدة:** لكل `X.manifest` (ZPKMANIFEST2) في `app/src/main/assets/`، وكمان
`final_pack/zad_corpus.manifest` لو موجود (الـCI بيولّده من حزمة الكوربس المنزّلة):
مجموعة المسارات في المانيفست = مجموعة المسارات المكتوبة لـ`X.pack` في `MANIFEST_ALL.tsv`. أي فرق = FAIL بالاسم.

الحالة المقبولة: مفيش ولا زوج (حزمة + مانيفست) مقروء ⇒ N/A «مش مقيس»، مش PASS.
"""
import os
from gate_scanned import scanned

MANIFEST_ALL = "tools/MANIFEST_ALL.tsv"
ASSETS = "app/src/main/assets"
EXTRA_MANIFESTS = ["final_pack/zad_corpus.manifest"]


def _manifest_paths(path):
    """مسارات المداخل من مانيفست ZPKMANIFEST2، أو None لو الملف مش مانيفست مقروء."""
    try:
        txt = open(path, encoding="utf-8", errors="replace").read()
    except OSError:
        return None
    if not txt.startswith("ZPKMANIFEST2"):
        return None
    out = set()
    for line in txt.splitlines():
        line = line.strip()
        if not line or line.startswith("ZPKMANIFEST2"):
            continue
        parts = line.split()
        if len(parts) >= 2:
            out.add(parts[1])
    return out


def _manifest_rows(root):
    p = os.path.join(root, MANIFEST_ALL)
    if not os.path.isfile(p):
        return None
    rows = {}
    for line in open(p, encoding="utf-8", errors="replace"):
        if line.startswith("#") or not line.strip():
            continue
        parts = line.rstrip("\n").split("\t")
        if len(parts) < 2 or parts[0] == "pack":
            continue
        rows.setdefault(parts[0], set()).add(parts[1])
    return rows


def _pairs(root):
    """(اسم الباك, مسار المانيفست) لكل مانيفست موجود."""
    pairs = []
    adir = os.path.join(root, ASSETS)
    if os.path.isdir(adir):
        for name in sorted(os.listdir(adir)):
            if name.endswith(".manifest"):
                pairs.append((name[: -len(".manifest")] + ".pack", os.path.join(adir, name)))
    for rel in EXTRA_MANIFESTS:
        p = os.path.join(root, rel)
        if os.path.isfile(p):
            pairs.append((os.path.basename(rel)[: -len(".manifest")] + ".pack", p))
    return pairs


def G186(root):
    rows = _manifest_rows(root)
    if rows is None:
        return None, "MANIFEST_ALL.tsv مش موجود — مش مقيس (N/A مش PASS)"
    checked, bad = [], []
    for pack, man in _pairs(root):
        want = _manifest_paths(man)
        if want is None:
            continue
        got = rows.get(pack)
        if got is None:
            bad.append("%s: مانيفست الحزمة فيه %d مدخل وMANIFEST_ALL مفيهوش ولا سطر" % (pack, len(want)))
            continue
        checked.append(pack)
        missing = sorted(want - got)
        extra = sorted(got - want)
        if missing or extra:
            bad.append("%s: ناقص %d %s · زيادة %d %s" % (
                pack, len(missing), missing[:3], len(extra), extra[:3]))
    if not checked and not bad:
        return None, "مفيش زوج (حزمة + مانيفست) مقروء — مش مقيس (N/A مش PASS)"
    if bad:
        return False, " · ".join(bad[:4])
    return True, ("مطابق سطر بسطر: " + " · ".join(checked)) + " · " + scanned(len(checked), 'packs')


if __name__ == "__main__":
    import sys
    print(G186(sys.argv[1] if len(sys.argv) > 1 else "."))
