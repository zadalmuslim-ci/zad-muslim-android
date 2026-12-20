# -*- coding: utf-8 -*-
"""بوابة الكاروسيل: تعيد توليد الشرائح وتقارن النص بالشجرة بالحرف، وتمسك الطفح والقص والسطر اليتيم.

ما تقيسه البوابة:
  MARKER_OUTSIDE_MAP    وسم خارج خريطة `Markers.kt` (يُترك في النص ويُسجَّل ⇒ الفشل هنا)
  SOURCE_TEXT_LOST      حرف في المصدر مش موجود في (سند + متن + تخريج) — القراءة بترمي نص
  MATN_TEXT_MISMATCH    مجموع صفحات المتن ≠ نص المصدر بالحرف
  SHARH_TEXT_MISMATCH   صفحات الشرح مش بادئة من نص المصدر بالحرف
  COVER_TEXT_MISMATCH   كلمات الغلاف مش أول كلمات المتن بالحرف
  OVERFLOW              كتلة النص تعدّي الإطار
  CLIPPED               حبر في هامش ٩٠ بكسل يمين أو شمال
  ORPHAN_LINE           سطر أخير بكلمة واحدة
  NO_LABEL / NO_BYLINE  تسمية أو سطر صحابي ناقص

الفحوص البصرية (OVERFLOW من الحساب · CLIPPED من البكسل) بتحتاج Pillow وخطوط الشجرة.
لو مش موجودين: البوابة تقول «غير مقيس» وما تدّعيش أخضر.
"""
import os
import re
import sys
from collections import Counter

try:
    from . import lib, markers, render as RD
except ImportError:
    import lib
    import markers
    import render as RD

CODES = ("MARKER_OUTSIDE_MAP", "SOURCE_TEXT_LOST", "MATN_TEXT_MISMATCH", "SHARH_TEXT_MISMATCH",
         "COVER_TEXT_MISMATCH", "OVERFLOW", "CLIPPED", "ORPHAN_LINE", "NO_LABEL", "NO_BYLINE",
         "EMPTY_MATN", "CANARY_DEAD", "NO_SOURCE")

DROPPED = "«»:"          # الحروف اللي القراءة بتشيلها بقصد (أقواس الاقتباس ونقطتا السند)


def _chars(t):
    return Counter(c for c in lib.bare(t) if not c.isspace() and c not in DROPPED)


def marker_audit(mutun_path=None, sharh_path=None):
    """كل وسم في الملفين: عدّاده ونوعه، وصفر وسم خارج الخريطة."""
    tot = Counter()
    outside = Counter()
    as_at = []
    for p in (mutun_path or lib.MUTUN_JS, sharh_path or lib.SHARH_JS):
        if not p or not os.path.isfile(p):
            continue
        txt = open(p, encoding="utf-8").read()
        for k, v in markers.markers_in(txt).items():
            tot[k] += v
        stats = {}
        log = []
        markers.resolve(txt, log=log, stats=stats)
        for k in log:
            outside[k] += 1
        as_at.extend(stats.get("as_at", []))
    return {"total": sum(tot.values()), "by_kind": dict(tot), "outside": dict(outside),
            "outside_n": sum(outside.values()), "as_positions": len(as_at), "as_words": as_at}


def check_hadith(h, raw, pages, W, H, measure_pixels=True, img=None):
    """يفحص حديثًا واحدًا ويرجّع (أكواد, تفاصيل)."""
    errs = []
    det = []

    # ١) صفر نص ضايع من المصدر
    built = lib.norm(" ".join(x for x in (h["sanad"], h["matn"], h["takhrij"]) if x))
    if raw:
        a, b = _chars(lib.norm(markers.resolve(raw))), _chars(built)
    else:
        a = b = None
    if a is not None and a != b:
        missing = "".join(sorted((a - b).elements())[:12])
        extra = "".join(sorted((b - a).elements())[:12])
        errs.append("SOURCE_TEXT_LOST")
        det.append("SOURCE_TEXT_LOST ناقص=%r زايد=%r" % (missing, extra))

    if not h["matn"].strip():
        errs.append("EMPTY_MATN")
        det.append("EMPTY_MATN")

    # ١ب) أي وسم باقي في النص ومش في خريطة `Markers.kt`
    outk = [k for k in markers.markers_in(built) if k not in markers.MAP]
    if outk:
        errs.append("MARKER_OUTSIDE_MAP")
        det.append("MARKER_OUTSIDE_MAP %r" % outk[:5])

    # ٢) الغلاف = أول كلمات المتن
    cov = [p for p in pages if p["kind"] == "cover"]
    if cov:
        hero = cov[0]["text"]
        if not lib.norm(h["matn"]).startswith(lib.norm(hero)):
            errs.append("COVER_TEXT_MISMATCH")
            det.append("COVER_TEXT_MISMATCH")

    # ٣) المتن: مجموع الصفحات = المصدر بالحرف
    mp = [p for p in pages if p["kind"] == "matn"]
    if lib.norm(" ".join(p["text"] for p in mp)) != lib.norm(h["matn"]):
        errs.append("MATN_TEXT_MISMATCH")
        det.append("MATN_TEXT_MISMATCH")

    # ٤) الشرح: بادئة من المصدر بالحرف
    sp = [p for p in pages if p["kind"] == "sharh"]
    if sp:
        joined = lib.norm(" ".join(p["text"] for p in sp))
        if not lib.norm(h["sharh"]).startswith(joined):
            errs.append("SHARH_TEXT_MISMATCH")
            det.append("SHARH_TEXT_MISMATCH")

    # ٥) التسمية والصحابي والطفح والسطر اليتيم
    for p in pages:
        if not p.get("label"):
            errs.append("NO_LABEL")
            det.append("NO_LABEL %s" % p["kind"])
        if p["kind"] in ("cover", "matn") and h["byline"] and not p.get("byline"):
            errs.append("NO_BYLINE")
            det.append("NO_BYLINE %s" % p["kind"])
        if len(p["lines"]) >= 3 and len(p["lines"][-1].split()) < 2:
            errs.append("ORPHAN_LINE")
            det.append("ORPHAN_LINE %s" % p["kind"])
        if p["kind"] != "src" and p["lines"]:
            y0 = 538 if p["kind"] == "cover" else (344 if p.get("byline") else 316)
            if y0 + p["lh"] * len(p["lines"]) > H - 206:
                errs.append("OVERFLOW")
                det.append("OVERFLOW %s y=%d" % (p["kind"], y0 + p["lh"] * len(p["lines"])))

    # ٦) القص: حبر في الهامش (بكسل)
    if measure_pixels and img is not None:
        g = img.convert("L")
        band = int(0.083 * W)   # ٩٠ بكسل على ١٠٨٠
        for box, side in (((0, 300, band, H - 200), "يمين"), ((W - band, 300, W, H - 200), "شمال")):
            if g.crop(box).getextrema()[0] < 150:
                errs.append("CLIPPED")
                det.append("CLIPPED %s" % side)
                break
    return sorted(set(errs)), det


def run(tree=None, outdir=None, do_render=True, sizes=None, limit=None, with_canary=True):
    """يشغّل البوابة على شجرة ويرجّع تقريرًا كاملًا."""
    lib.configure(tree)
    rep = {"tree": lib.ROOT, "hadiths": 0, "slides": 0, "codes": [], "details": [],
           "pixel_measured": False, "canary": None, "markers": None}
    if not os.path.isfile(lib.MUTUN_JS) or not os.path.isfile(lib.SHARH_JS):
        rep["codes"].append("NO_SOURCE")
        rep["details"].append("مصادر الأربعين مش في الشجرة")
        return rep

    rep["markers"] = marker_audit()
    if rep["markers"]["outside_n"]:
        rep["codes"].append("MARKER_OUTSIDE_MAP")
        rep["details"].append("MARKER_OUTSIDE_MAP %r" % rep["markers"]["outside"])

    raw = {int(x["n"]): x["t"] for x in lib.read_mutun_raw()}
    H = lib.load()
    if limit:
        H = H[:limit]
    rep["hadiths"] = len(H)
    sizes = sizes or [(1080, 1350, "feed")]
    # القياس في الذاكرة: مفيش ملفات PNG على القرص، فالبوابة مش محتاجة أي plugin كتابة صور.
    can_measure = lib.fonts_ready() and do_render
    if can_measure:
        od = outdir
    if not can_measure:
        rep["codes"].append("UNMEASURED_LAYOUT")
    for h in H:
        for W, Hh, tag in sizes:
            if not can_measure:
                continue
            pages = RD.plan(h, W, Hh)
            for p in pages:
                img, _ = RD.draw_page(h, W, Hh, p, od)
                e, d = check_hadith(h, raw.get(h["n"], ""), [p], W, Hh, True, img)
                # فحوص الصفحة الواحدة للطفح/القص؛ فحوص النص على المجموعة
                for c in e:
                    if c in ("OVERFLOW", "CLIPPED", "NO_LABEL", "NO_BYLINE", "ORPHAN_LINE"):
                        rep["codes"].append(c)
                        rep["details"].append("h%d/%s %s" % (h["n"], tag, d[0] if d else c))
                rep["slides"] += 1
            e, d = check_hadith(h, raw.get(h["n"], ""), pages, W, Hh, False, None)
            for c in e:
                if c in ("MATN_TEXT_MISMATCH", "SHARH_TEXT_MISMATCH", "COVER_TEXT_MISMATCH",
                         "SOURCE_TEXT_LOST", "EMPTY_MATN", "MARKER_OUTSIDE_MAP"):
                    rep["codes"].append(c)
                    rep["details"].append("h%d/%s %s" % (h["n"], tag, c))
    rep["pixel_measured"] = can_measure

    if with_canary and can_measure:
        try:
            from . import canary as C
        except ImportError:
            import canary as C
        cres = C.run(H[0], sizes[0][0], sizes[0][1])
        rep["canary"] = cres
        if not cres["ok"]:
            rep["codes"].append("CANARY_DEAD")
            rep["details"].append("CANARY_DEAD %r" % cres["missed"])

    rep["codes"] = sorted(set(rep["codes"]))
    return rep


def main(argv):
    import json
    tree = None
    as_json = False
    for a in argv:
        if a.startswith("--tree="):
            tree = a.split("=", 1)[1]
        elif a == "--json":
            as_json = True
    rep = run(tree)
    if as_json:
        print(json.dumps(rep, ensure_ascii=False))
        return 0 if not [c for c in rep["codes"] if c != "UNMEASURED_LAYOUT"] else 1
    print("الشجرة:", rep["tree"])
    print("أحاديث=%d · شرائح=%d · بصري=%s" % (rep["hadiths"], rep["slides"],
                                               "مقيس" if rep["pixel_measured"] else "غير مقيس"))
    m = rep["markers"] or {}
    print("وسوم: مجموع=%s · بالنوع=%r · خارج الخريطة=%s · «عليه السلام»=%s"
          % (m.get("total"), m.get("by_kind"), m.get("outside_n"), m.get("as_positions")))
    if rep["canary"]:
        print("كاناري: %d/%d" % (rep["canary"]["caught"], rep["canary"]["total"]))
    print("النتيجة:", "PASS" if not [c for c in rep["codes"] if c != "UNMEASURED_LAYOUT"] else "FAIL " + ",".join(rep["codes"]))
    for d in rep["details"][:20]:
        print("  -", d)
    return 0 if not [c for c in rep["codes"] if c != "UNMEASURED_LAYOUT"] else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
