# -*- coding: utf-8 -*-
"""رسم الشرائح: غلاف · متن · شرح · مصدر — كل نص جاي من `lib.load`."""
import os
import re

try:
    from .lib import *
except ImportError:
    from lib import *

ORD = ["", "الأول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع", "العاشر"]
MS = [92, 84, 77, 70, 64, 58, 52, 46, 41, 36]
SS = [58, 53, 48, 44, 40, 36, 32, 29]


def ar(n):
    return str(n).translate(str.maketrans("0123456789", "٠١٢٣٤٥٦٧٨٩"))


def plan(h, W, H):
    M = 96; R = W - M
    d = ImageDraw.Draw(Image.new("RGB", (10, 10)))
    maxh_m = (H - 214) - 346
    maxh_s = (H - 214) - 316
    pages = []
    ws = h["matn"].split()
    hero = " ".join(ws[:8]) if len(ws) > 10 else h["matn"]
    s, ls, lh, per = choose(hero, nk, R - M, 470, d, [68, 60, 54, 48, 43, 38], 1.60, 1)
    ls = fix_orphan(ls)
    pages.append({"kind": "cover", "label": "الحديث " + (ORD[h["n"]] if h["n"] <= 10 else ar(h["n"])),
                  "byline": h["byline"], "size": s, "lines": ls, "lh": lh, "text": hero})
    mpg, mtr = pages_of(h["matn"], nk, R - M, maxh_m, d, MS, 1.48, 3)
    for s, ls, lh in mpg:
        pages.append({"kind": "matn", "label": "المتن", "byline": h["byline"], "size": s,
                      "lines": ls, "lh": lh, "text": " ".join(ls)})
    spg, str_ = pages_of(h["sharh"], nk, R - M, maxh_s, d, SS, 1.52, 4)
    for s, ls, lh in spg:
        pages.append({"kind": "sharh", "label": "الشرح", "byline": "", "size": s,
                      "lines": ls, "lh": lh, "text": " ".join(ls)})
    tk = re.sub(r"^[\s.،؛:]*", "", h["takhrij"])
    tk = re.sub(r"^رواه\s*", "", tk).strip()
    pages.append({"kind": "src", "label": "المصدر", "byline": "", "size": 34, "lines": [tk],
                  "lh": 54, "text": tk, "trunc": str_, "sharh_len": len(h["sharh"])})
    for i, p in enumerate(pages):
        p["idx"] = i + 1
        p["total"] = len(pages)
    return pages


def canvas(W, H):
    img = Image.new("RGB", (W, H), PAPER); d = ImageDraw.Draw(img)
    for x in range(0, W, 54):
        d.line([(x, 0), (x, H)], fill=GRID, width=1)
    for y in range(0, H, 54):
        d.line([(0, y), (W, y)], fill=GRID, width=1)
    return img, d


def header(d, W, H, h):
    M = 96; R = W - M
    d.text((M, 74), "زاد المسلم", font=sn(20), fill=FAINT, anchor="la", direction="rtl")
    d.text((R, 72), "الأربعين النووية · الحديث " + ar(h["n"]) + " من ٤٢", font=sn(21), fill=MUTE,
           anchor="ra", direction="rtl")
    d.line([(M, 118), (R, 118)], fill=RULE, width=1)
    d.line([(M, 122), (R, 122)], fill=RULE, width=1)


def footer(d, W, H, p):
    M = 96; R = W - M; fy = H - 176
    d.line([(M, fy), (R, fy)], fill=RULE, width=1)
    d.text((R, fy + 26), "من الأربعين النووية · النووي", font=sn(18), fill=MUTE, anchor="ra", direction="rtl")
    d.text((M, fy + 28), "%d / %d" % (p["idx"], p["total"]), font=sn(20), fill=FAINT, anchor="la", direction="ltr")


def head_block(d, W, p):
    M = 96; R = W - M
    d.text((R, 168), p["label"], font=sn(26), fill=RED, anchor="ra", direction="rtl")
    if p["byline"]:
        d.text((R, 212), "من حديث " + p["byline"], font=sn(19), fill=MUTE, anchor="ra", direction="rtl")
        y = 246
    else:
        y = 222
    d.rectangle([R - 76, y + 6, R, y + 10], fill=RED)


def body(d, W, p):
    R = W - 96
    y = 344 if p["byline"] else 316
    f = nk(p["size"])
    for ln in p["lines"]:
        d.text((R, y), ln, font=f, fill=INK, anchor="ra", direction="rtl"); y += p["lh"]


def draw_cover(d, W, H, p, h):
    cx = W // 2; r = 78; cy = 300
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=RED)
    d.text((cx, cy), ar(h["n"]), font=sn(66), fill=PAPER, anchor="mm", direction="ltr")
    d.text((cx, cy + r + 54), p["label"], font=sn(30), fill=INK, anchor="ma", direction="rtl")
    d.line([(cx - 120, cy + r + 106), (cx + 120, cy + r + 106)], fill=RED, width=3)
    f = nk(p["size"]); y = cy + r + 160
    for ln in p["lines"]:
        d.text((cx, y), ln, font=f, fill=INK, anchor="ma", direction="rtl"); y += p["lh"]
    if p["byline"]:
        d.text((cx, y + 46), "من حديث " + p["byline"], font=sn(20), fill=MUTE, anchor="ma", direction="rtl")


def draw_src(d, W, H, p):
    cx = W // 2; M = 96; R = W - M; y = 316
    d.text((cx, y), "رواه", font=sn(26), fill=RED, anchor="ma", direction="rtl"); y += 76
    s, ls, lh, per = choose(p["text"] or "—", nk, R - M, 290, d, [36, 33, 30, 27], 1.58, 1)
    f = nk(s)
    for ln in ls:
        d.text((cx, y), ln, font=f, fill=INK, anchor="ma", direction="rtl"); y += lh
    y += 48
    d.line([(cx - 150, y), (cx + 150, y)], fill=RULE, width=1); y += 42
    d.text((cx, y), "الأربعين النووية · يحيى بن شرف النووي (ت ٦٧٦هـ)", font=sn(17), fill=MUTE,
           anchor="ma", direction="rtl"); y += 32
    d.text((cx, y), "fawazahmed0/hadith-api — The Unlicense", font=sn(16), fill=MUTE, anchor="ma", direction="ltr")
    y += 30
    d.text((cx, y), "ويكي مصدر — CC BY-SA 4.0", font=sn(16), fill=MUTE, anchor="ma", direction="rtl"); y += 32
    d.text((cx, y), "نسبة الشرح إلى النووي غير محققة عند أهل التحقيق", font=sn(16), fill=FAINT,
           anchor="ma", direction="rtl")
    if p.get("trunc"):
        y += 34
        d.text((cx, y), "الشرح كاملًا (" + ar(p["sharh_len"]) + " حرفًا) داخل التطبيق", font=sn(16),
               fill=MUTE, anchor="ma", direction="rtl")


def draw_page(h, W, H, p, outdir=None):
    """يرسم صفحة واحدة ويرجّع (الصورة, مسار الملف أو None)."""
    img, d = canvas(W, H)
    header(d, W, H, h)
    if p["kind"] == "cover":
        draw_cover(d, W, H, p, h)
    elif p["kind"] == "src":
        head_block(d, W, p); draw_src(d, W, H, p)
    else:
        head_block(d, W, p); body(d, W, p)
    footer(d, W, H, p)
    if outdir:
        p["file"] = os.path.join(outdir, "h%02d-%02d-%s.png" % (h["n"], p["idx"], p["kind"]))
        img.save(p["file"])
    return img, p.get("file")


def render(h, W, H, outdir):
    pages = plan(h, W, H)
    for p in pages:
        draw_page(h, W, H, p, outdir)
    return pages
