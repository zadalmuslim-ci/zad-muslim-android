#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G130: الحزمة والشجرة نفس المحتوى — اتجاهين، صفر استثناء.

ليه بوابة: 2026-12-12 قِسنا مانيفست v7 (٣٧٢ مدخل · ٦٢ عمل) على الشجرة الرسمية فطلع
**٠ مطابق · ٣٥٩ مش موجود · ١٤ موجود ببصمة مختلفة**. الشجرة كانت خضرا والحزمة محتواها
مش اللي في الريبو — وده أخطر من أي بوابة حمرا، لأن كل الأرقام بتخص شجرة مش التسليم.

القياس (نطاق `data/oi_lz/*.lzma` — محتوى المكتبة، مش المصحف ولا الفتاوى):
  PACK_ONLY  مدخل في حزمة وملفه مش في الشجرة ⇒ FAIL (الحزمة فيها محتوى بلا مصدر متتبَّع).
  DIFF       مدخل في الحزمة وملف الشجرة بنفس الاسم ببصمة مختلفة ⇒ FAIL.
  TREE_ONLY  ملف محتوى في الشجرة ومش في أي حزمة ⇒ FAIL (الشجرة بتشحن حاجة الحزمة مش شايفاها).
  MATCH      بصمة الحزمة = بصمة الملف.

مفيش استثناء مكتوب بالاسم: الاستثناء اللي بيتكتب بالاسم هو الطريقة اللي بيها العطل ده عدّى أول مرة.
"""
import glob
import hashlib
import os
import sys

NAME = "الحزمة والشجرة نفس المحتوى (data/oi_lz: اتجاهين)"
SCOPE = "data/oi_lz/"
TREE_DIRS = ("app/src/main/assets/vol/data/oi_lz", "app/src/main/assets/data/oi_lz")


def _sha(b):
    return hashlib.sha256(b).hexdigest()


def _load_zpk():
    here = os.path.dirname(os.path.abspath(__file__))
    sys.path.insert(0, os.path.dirname(here))
    import zpk_unpack  # noqa: E402
    return zpk_unpack.Zpk


def _tree_files(root):
    out = {}
    for d in TREE_DIRS:
        full = os.path.join(root, d)
        if not os.path.isdir(full):
            continue
        for f in sorted(os.listdir(full)):
            if not f.endswith(".lzma"):
                continue
            out[SCOPE + f] = os.path.join(full, f)
    return out


def _pack_files(root):
    """{logical path: (pack name, sha256 of the stored entry)} — أول حزمة تفوز، والتكرار يتسجّل."""
    Zpk = _load_zpk()
    out, dup = {}, []
    for p in sorted(glob.glob(os.path.join(root, "app/src/main/assets/*.pack"))):
        try:
            z = Zpk(p)
        except BaseException:
            continue
        for name in list(z.files):
            if not name.startswith(SCOPE) or not name.endswith(".lzma"):
                continue
            try:
                data = z.read(name)
            except BaseException:
                continue
            if name in out:
                dup.append(name)
                continue
            out[name] = (os.path.basename(p), _sha(data))
    return out, dup


def run(root):
    tree = _tree_files(root)
    packs, dup = _pack_files(root)
    if not tree and not packs:
        return None, "مفيش حزمة ولا ملفات %s في الشجرة — مفيش حاجة تتقاس (N/A مش PASS)" % SCOPE
    pack_only, diff, match = [], [], 0
    for name, (pack, s) in sorted(packs.items()):
        f = tree.get(name)
        if f is None:
            pack_only.append((name, pack, s[:12]))
            continue
        got = _sha(open(f, "rb").read())
        if got != s:
            diff.append((name, pack, s[:12], got[:12]))
        else:
            match += 1
    tree_only = [(n, os.path.basename(f)) for n, f in sorted(tree.items()) if n not in packs]
    ok = not pack_only and not diff and not tree_only
    lines = ["الحزم=%d · ملفات الشجرة=%d · MATCH=%d · PACK_ONLY=%d · DIFF=%d · TREE_ONLY=%d"
             % (len(packs), len(tree), match, len(pack_only), len(diff), len(tree_only))]
    if dup:
        lines.append("مدخل مكرر في أكتر من حزمة: %d (أول ٣: %s)" % (len(dup), ", ".join(dup[:3])))
    if pack_only:
        lines.append("في الحزمة ومش في الشجرة (أول ٥): " +
                     " · ".join("%s@%s" % (n, p) for n, p, _ in pack_only[:5]))
    if diff:
        lines.append("بصمة مختلفة (أول ٥): " +
                     " · ".join("%s: حزمة %s… / شجرة %s…" % (n, a, b) for n, _p, a, b in diff[:5]))
    if tree_only:
        lines.append("في الشجرة ومش في حزمة (أول ٥): " + " · ".join(n for n, _ in tree_only[:5]))
    if not ok:
        lines.append("الحزمة مش من الشجرة — الشجرة خضرا والمحتوى المشحون حاجة تانية")
    return ok, " — ".join(lines)


def gate_pack_tree(root):
    ok, msg = run(root)
    return ok, msg


CANARY = {
    # ملف محتوى في الشجرة ومش في أي حزمة ⇒ البوابة لازم تحمر (اتجاه TREE_ONLY).
    "G130": ("__files__", [
        ("app/src/main/assets/vol/data/oi_lz/canary_orphan01.lzma", b"orphan"),
    ]),
}
