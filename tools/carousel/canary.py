# -*- coding: utf-8 -*-
"""كاناري البوابة: نزرع عيبًا في النص أو في الصفحة ونتأكد إن `check.py` بتمسكه — لكل فحص على حدة.
البوابة اللي مش بتمسك عيبًا مزروعًا = بوابة ميتة."""
import copy

try:
    from . import lib, render as RD, check as G
except ImportError:
    import lib
    import render as RD
    import check as G


def run(h, W=1080, H=1350, od=None):
    """يرجّع {caught, total, ok, missed:[…], rows:[(name, codes)]}."""
    od = od or None          # مفيش ملفات: كل القياس في الذاكرة
    base = RD.plan(h, W, H)
    rows = []

    def draw_all(pages):
        out = []
        for p in pages:
            img, _ = RD.draw_page(h, W, H, p, od)
            out.append((p, img))
        return out

    def probe(name, mutate, kinds=None, expect=None, after=None):
        hh = copy.deepcopy(h)
        pages = copy.deepcopy(base)
        extra = mutate(pages, hh)
        codes = set()
        if extra is not None:                       # عيب على مستوى البيانات (مش على الصفحة)
            e, _ = G.check_hadith(hh, extra, pages, W, H, False, None)
            codes |= set(e)
        else:
            for p, img in draw_all(pages):
                if after is not None:
                    img = after(img, p)
                e, _ = G.check_hadith(hh, "", [p], W, H, True, img)
                codes |= set(x for x in e if x in ("OVERFLOW", "CLIPPED", "NO_LABEL", "NO_BYLINE", "ORPHAN_LINE"))
            e, _ = G.check_hadith(hh, "", pages, W, H, False, None)
            codes |= set(x for x in e if x in ("MATN_TEXT_MISMATCH", "SHARH_TEXT_MISMATCH",
                                               "COVER_TEXT_MISMATCH", "SOURCE_TEXT_LOST", "EMPTY_MATN",
                                               "MARKER_OUTSIDE_MAP"))
        want = set(expect or [])
        ok = bool(codes & want) if want else bool(codes)
        rows.append((name, sorted(codes), ok))
        return ok

    def m_matn(pages, hh):
        for p in pages:
            if p["kind"] == "matn":
                p["text"] = p["text"].replace("بالنيات", "بالنياة", 1)
                if p["lines"]:
                    p["lines"][0] = p["lines"][0].replace("بالنيات", "بالنياة", 1)
    def m_sharh(pages, hh):
        for p in pages:
            if p["kind"] == "sharh":
                p["text"] = p["text"] + " سطر مزروع"
                p["lines"] = p["lines"] + ["سطر مزروع"]
    def a_clip(img, p):
        """حرف على الحد الأيمن بالظبط: حبره يدخل هامش الـ٩٠ بكسل."""
        from PIL import ImageDraw
        d = ImageDraw.Draw(img)
        d.text((W - 20, 700), "قص", font=lib.nk(60), fill=(20, 20, 20), anchor="ra", direction="rtl")
        return img
    def m_byline(pages, hh):
        for p in pages:
            if p["kind"] in ("cover", "matn"):
                p["byline"] = ""
    def m_orphan(pages, hh):
        for p in pages:
            if p["kind"] == "matn":
                p["lines"] = list(p["lines"]) + ["و"]
    def m_label(pages, hh):
        for p in pages:
            if p["kind"] == "sharh":
                p["label"] = ""
    def m_lost(pages, hh):
        return "نص قبل الأقواس " + hh["matn"]      # المصدر فيه نص قبل «…» ⇒ لازم يبان ناقص
    def m_marker(pages, hh):
        hh["matn"] = hh["matn"] + " {{زز}}"
        for p in pages:
            if p["kind"] == "matn":
                p["text"] = p["text"] + " {{زز}}"
    def m_overflow(pages, hh):
        for p in pages:
            if p["kind"] == "matn":
                p["lines"] = list(p["lines"]) + ["سطر"] * 14
                p["text"] = p["text"] + " " + " ".join(["سطر"] * 14)

    ok = []
    ok.append(probe("MATN_TEXT_MISMATCH", m_matn, expect=["MATN_TEXT_MISMATCH"]))
    ok.append(probe("SHARH_TEXT_MISMATCH", m_sharh, expect=["SHARH_TEXT_MISMATCH"]))
    ok.append(probe("CLIPPED", lambda p, h: None, expect=["CLIPPED"], after=a_clip))
    ok.append(probe("NO_BYLINE", m_byline, expect=["NO_BYLINE"]))
    ok.append(probe("ORPHAN_LINE", m_orphan, expect=["ORPHAN_LINE"]))
    ok.append(probe("OVERFLOW", m_overflow, expect=["OVERFLOW"]))
    ok.append(probe("NO_LABEL", m_label, expect=["NO_LABEL"]))
    ok.append(probe("SOURCE_TEXT_LOST", m_lost, expect=["SOURCE_TEXT_LOST"]))
    ok.append(probe("MARKER_OUTSIDE_MAP", m_marker, expect=["MARKER_OUTSIDE_MAP"]))

    missed = [r[0] for r in rows if not r[2]]
    return {"caught": sum(1 for r in rows if r[2]), "total": len(rows),
            "ok": not missed, "missed": missed, "rows": rows}


if __name__ == "__main__":
    H = lib.load()
    r = run(H[0])
    for name, codes, ok in r["rows"]:
        print(("CAUGHT " if ok else "MISSED ") + name + " -> " + ",".join(codes))
    print("=== canary:", r["caught"], "/", r["total"], "PASS" if r["ok"] else "FAIL")
