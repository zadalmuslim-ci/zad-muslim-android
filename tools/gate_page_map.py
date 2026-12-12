#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة خريطة الصفحات: خريطة التطبيق لازم تطابق توزيع الآيات على الصفحات المشحونة، حرف بحرف.

المرجع: `page_ayahs_reference.json` — مولَّد من ميتاداتا الـSVG المشحونة نفسها
(`<g class="q-ayah" data-ayah="S:A">` بالترتيب)، وفيه sha256 لكل SVG.

الاستخدام:
  python3 tools/gate_page_map.py --build --svg-dir DIR      # يبني المرجع من 604 SVG
  python3 tools/gate_page_map.py --map MAP.json             # بوابة (rc=0 تمام · rc=1 انحراف)
  python3 tools/gate_page_map.py --map MAP.json --json      # تقرير JSON

قواعد:
- لكل صفحة 1..604: مجموعة الآيات من الخريطة == مجموعة الآيات من المرجع (نفس العدد ونفس الطرفين).
- أي صفحة تختلف ⇒ FAIL بسطر فيه رقم الصفحة والنطاقين.
- المرجع نفسه لازم يكون 604 صفحة و6236 آية ومتصل بلا فراغ — وإلا FAIL على المرجع (بوابة على البوابة).
"""
import argparse, hashlib, json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
REF = os.path.join(HERE, "page_ayahs_reference.json")
PAGES, AYAHS = 604, 6236


def build(svg_dir, out=REF):
    ref = {"source": "https://raw.githubusercontent.com/NextTokens/quransvg/main/mushaf-v4/page-NNN.svg",
           "generated_by": "tools/gate_page_map.py --build", "pages": {}}
    for n in range(1, PAGES + 1):
        p = os.path.join(svg_dir, "%03d.svg" % n)
        b = open(p, "rb").read()
        s = b.decode("utf-8")
        ay = re.findall(r'class="q-ayah"[^>]*data-ayah="(\d+):(\d+)"', s)
        ref["pages"][str(n)] = {"ayahs": ["%s:%s" % (a, c) for a, c in ay],
                                "svg_sha256": hashlib.sha256(b).hexdigest(),
                                "svg_bytes": len(b)}
    json.dump(ref, open(out, "w"), ensure_ascii=False, separators=(",", ":"))
    return ref


def by_page(map_obj):
    """خريطة التطبيق: 'S:A' -> [page, ...] ⇒ page -> ['S:A', ...]"""
    out = {}
    for k, v in map_obj.items():
        pg = int(v[0]) if isinstance(v, list) else int(v)
        out.setdefault(pg, []).append(k)
    return out


def key(s):
    a, b = s.split(":")
    return (int(a), int(b))


def check(map_path, ref_path=REF, quiet=False):
    ref = json.load(open(ref_path, encoding="utf-8"))
    fails = []

    # 1) بوابة على المرجع نفسه
    seq = [x for n in range(1, PAGES + 1) for x in ref["pages"][str(n)]["ayahs"]]
    if len(ref["pages"]) != PAGES:
        fails.append(("REF", "pages=%d" % len(ref["pages"])))
    if len(seq) != AYAHS:
        fails.append(("REF", "ayahs=%d" % len(seq)))
    if seq != sorted(seq, key=key) or len(set(seq)) != len(seq):
        fails.append(("REF", "sequence not contiguous/unique"))

    # 2) الخريطة مقابل المرجع
    m = json.load(open(map_path, encoding="utf-8"))
    pages = by_page(m)
    for n in range(1, PAGES + 1):
        want = sorted(ref["pages"][str(n)]["ayahs"], key=key)
        got = sorted(pages.get(n, []), key=key)
        if got != want:
            fails.append((n, "%s..%s (%d)" % (got[0] if got else "-", got[-1] if got else "-", len(got)),
                          "%s..%s (%d)" % (want[0], want[-1], len(want))))
    # 3) مدخلات الخريطة نفسها
    if len(m) != AYAHS:
        fails.append(("MAP", "entries=%d" % len(m)))
    stray = [k for k in m if int((m[k][0] if isinstance(m[k], list) else m[k])) not in range(1, PAGES + 1)]
    if stray:
        fails.append(("MAP", "page out of range on %d entries" % len(stray)))

    if not quiet:
        for f in fails:
            print("FAIL\t%s" % "\t".join(str(x) for x in f))
        print("pages %d | ayahs %d | failing pages %d | rc %d"
              % (PAGES, len(seq), len([f for f in fails if isinstance(f[0], int)]), 1 if fails else 0))
    return fails


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--build", action="store_true")
    ap.add_argument("--svg-dir")
    ap.add_argument("--map")
    ap.add_argument("--ref", default=REF)
    ap.add_argument("--json", action="store_true")
    a = ap.parse_args()
    if a.build:
        ref = build(a.svg_dir, a.ref)
        print("built %s: pages %d" % (a.ref, len(ref["pages"])))
        return 0
    if not a.map:
        ap.error("--map is required (or --build --svg-dir)")
    fails = check(a.map, a.ref, quiet=a.json)
    if a.json:
        print(json.dumps({"ok": not fails, "fails": fails}, ensure_ascii=False))
    return 1 if fails else 0


if __name__ == "__main__":
    sys.exit(main())
