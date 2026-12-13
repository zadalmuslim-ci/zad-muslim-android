# -*- coding: utf-8 -*-
"""بطاقة واحدة: الحديث كامل + نسبته + المصدر — أعلى صيغة مشاركة."""
import os
import re
import sys

try:
    from .lib import *
    from . import render as RD
except ImportError:
    from lib import *
    import render as RD


def plan_card(h, W, H):
    M = 96; R = W - M
    d = ImageDraw.Draw(Image.new("RGB", (10, 10)))
    maxh = H - 200 - 470
    sizes = [76, 69, 63, 57, 52, 47, 42, 38, 34, 30]
    for s in sizes:
        f = nk(s); lh = max(1, int(s * 1.52))
        ls = fix_orphan(wrap(h["matn"], f, R - M, d))
        if len(ls) * lh <= maxh:
            return {"size": s, "lines": ls, "lh": lh, "part": None}
    sents = [x for x in re.split(r"(?<=[.،؟!])\s+", h["matn"]) if x.strip()]
    k = 1
    for i in range(1, len(sents)):
        a = " ".join(sents[:i])
        if len(a) > len(h["matn"]) / 2:
            k = i
            break
    half = [" ".join(sents[:k]), " ".join(sents[k:])]
    out = []
    for j, txt in enumerate(half):
        for s in sizes:
            f = nk(s); lh = max(1, int(s * 1.52))
            ls = fix_orphan(wrap(txt, f, R - M, d))
            if len(ls) * lh <= maxh:
                out.append({"size": s, "lines": ls, "lh": lh, "part": (j + 1, 2), "text": txt})
                break
    return out


def _one(h, W, H, outdir, p):
    img, d = RD.canvas(W, H)
    M = 96; R = W - M; cx = W // 2
    d.text((M, 72), "زاد المسلم", font=sn(20), fill=FAINT, anchor="la", direction="rtl")
    d.text((R, 70), "الأربعين النووية · " + RD.ar(h["n"]) + " / ٤٢", font=sn(20), fill=MUTE, anchor="ra", direction="rtl")
    d.line([(M, 116), (R, 116)], fill=RULE, width=1); d.line([(M, 120), (R, 120)], fill=RULE, width=1)
    avail = (H - 176) - 40 - (196 + (44 if h["byline"] else 0))
    blockh = p["lh"] * len(p["lines"])
    y = 196 + max(0, (avail - blockh) // 2)
    f = nk(p["size"])
    for ln in p["lines"]:
        d.text((cx, y), ln, font=f, fill=INK, anchor="ma", direction="rtl"); y += p["lh"]
    y += 34
    d.line([(cx - 120, y), (cx + 120, y)], fill=RED, width=3); y += 30
    if h["byline"]:
        d.text((cx, y), "من حديث " + h["byline"], font=sn(21), fill=MUTE, anchor="ma", direction="rtl"); y += 44
    fy = H - 176
    d.line([(M, fy), (R, fy)], fill=RULE, width=1)
    tk = re.sub(r"^[\s.،؛:]*", "", h["takhrij"]); tk = re.sub(r"^رواه\s*", "", tk).strip()
    short = re.split(r"[.،]", tk)[0][:70]
    d.text((R, fy + 26), "رواه " + short, font=sn(17), fill=MUTE, anchor="ra", direction="rtl")
    d.text((M, fy + 26), "fawazahmed0/hadith-api · The Unlicense", font=sn(15), fill=FAINT, anchor="la", direction="ltr")
    if p.get("part"):
        d.text((cx, y + 8), "(%d من %d)" % p["part"], font=sn(16), fill=FAINT, anchor="ma", direction="rtl")
    fn = os.path.join(outdir, "card-h%02d%s.png" % (h["n"], "" if not p.get("part") else "-%d" % p["part"][0])) if outdir else None
    if fn:
        img.save(fn)
    p["file"] = fn
    p["img"] = img
    return p


def draw(h, W, H, outdir=None):
    pl = plan_card(h, W, H)
    if isinstance(pl, list):
        return {"parts": pl, "files": [_one(h, W, H, outdir, p) for p in pl]}
    return {"parts": [pl], "files": [_one(h, W, H, outdir, pl)]}


if __name__ == "__main__":
    H = load()
    od = os.path.join(os.environ.get("CAROUSEL_OUT", "/tmp/carousel"), "out", "card")
    os.makedirs(od, exist_ok=True)
    rows = []; bad = []
    for h in H:
        r = draw(h, 1080, 1350, od)
        for p in r["parts"]:
            b = 196 + p["lh"] * len(p["lines"])
            if b > 1350 - 200:
                bad.append((h["n"], b))
        rows.append({"n": h["n"], "parts": len(r["parts"]),
                     "text": " ".join(" ".join(p["lines"]) for p in r["parts"]), "matn": h["matn"]})
    mism = [r["n"] for r in rows if norm(r["text"]) != norm(r["matn"])]
    print("hadith", len(rows), "cards", sum(r["parts"] for r in rows), "overflow", bad, "text_mismatch", mism)
