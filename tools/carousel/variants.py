# -*- coding: utf-8 -*-
"""بطاقات المشاركة — ٥ معالجات بصرية مختلفة، كلهم بمحرك قياس واحد وبوابة واحدة."""
import os
import re
import sys

try:
    from .lib import *
    from . import render as RD
except ImportError:
    from lib import *
    import render as RD

DARK = (24, 22, 20); DARKP = (232, 224, 208); DARKM = (150, 140, 124); DARKG = (38, 35, 31)
GOLD = (158, 120, 48)


def fit_card(text, W, H, top, bottom, sizes, lead=1.52, maxw=None):
    M = 96; R = W - M
    d = ImageDraw.Draw(Image.new("RGB", (10, 10)))
    mw = maxw or (R - M)
    for s in sizes:
        f = nk(s); lh = max(1, int(s * lead))
        ls = fix_orphan(wrap(text, f, mw, d))
        if len(ls) * lh <= bottom - top:
            return s, ls, lh
    return sizes[-1], wrap(text, nk(sizes[-1]), mw, d), int(sizes[-1] * lead)


def head(d, W, h, fg, mute, rule, accent):
    M = 96; R = W - M
    d.text((M, 72), "زاد المسلم", font=sn(20), fill=mute, anchor="la", direction="rtl")
    d.text((R, 70), "الأربعين النووية · " + RD.ar(h["n"]) + " / ٤٢", font=sn(20), fill=mute, anchor="ra", direction="rtl")
    d.line([(M, 116), (R, 116)], fill=rule, width=1); d.line([(M, 120), (R, 120)], fill=rule, width=1)


def foot(d, W, H, h, fg, mute, rule):
    M = 96; R = W - M; fy = H - 176
    d.line([(M, fy), (R, fy)], fill=rule, width=1)
    tk = re.sub(r"^[\s.،؛:]*", "", h["takhrij"]); tk = re.sub(r"^رواه\s*", "", tk).strip()
    dd = ImageDraw.Draw(Image.new("RGB", (10, 10)))
    txt = "رواه " + re.split(r"[.،]", tk)[0].strip()
    sz = 17
    for sz in (17, 16, 15, 14, 13, 12):
        f = sn(sz)
        if dd.textlength(txt, font=f, direction="rtl") <= W - 2 * 96 - 260:
            break
    else:
        while dd.textlength(txt + "…", font=f, direction="rtl") > W - 2 * 96 - 260 and len(txt) > 10:
            txt = txt.rsplit(" ", 1)[0]
        txt += "…"
    d.text((R, fy + 26), txt, font=sn(sz), fill=mute, anchor="ra", direction="rtl")
    d.text((M, fy + 26), "fawazahmed0/hadith-api · The Unlicense", font=sn(15), fill=mute, anchor="la", direction="ltr")


def v_classic(h, W, H):
    img, d = RD.canvas(W, H); cx = W // 2
    head(d, W, h, INK, MUTE, RULE, RED)
    top = 200; bottom = H - 230
    s, ls, lh = fit_card(h["matn"], W, H, top, bottom, [76, 69, 63, 57, 52, 47, 42, 38, 34, 30])
    y = top + max(0, (bottom - top - lh * len(ls)) // 2); f = nk(s)
    for ln in ls:
        d.text((cx, y), ln, font=f, fill=INK, anchor="ma", direction="rtl"); y += lh
    y += 30; d.line([(cx - 120, y), (cx + 120, y)], fill=RED, width=3); y += 28
    if h["byline"]:
        d.text((cx, y), "من حديث " + h["byline"], font=sn(21), fill=MUTE, anchor="ma", direction="rtl")
    foot(d, W, H, h, INK, MUTE, RULE); return img, s, ls, lh, top, bottom


def v_panel(h, W, H):
    img, d = RD.canvas(W, H); M = 96; R = W - M
    head(d, W, h, INK, MUTE, RULE, RED)
    px0, px1 = M - 8, R + 8; py0 = 190; py1 = H - 220
    d.rectangle([px0, py0, px1, py1], fill=TINT)
    d.rectangle([px1 - 6, py0, px1, py1], fill=RED)
    s, ls, lh = fit_card(h["matn"], W, H, py0 + 56, py1 - 56, [68, 62, 56, 50, 45, 40, 36, 32], maxw=(R - M) - 80)
    y = py0 + 56 + max(0, ((py1 - 56) - (py0 + 56) - lh * len(ls)) // 2); f = nk(s)
    for ln in ls:
        d.text((R - 40, y), ln, font=f, fill=INK, anchor="ra", direction="rtl"); y += lh
    if h["byline"]:
        d.text((R - 40, py1 - 46), "من حديث " + h["byline"], font=sn(19), fill=MUTE, anchor="ra", direction="rtl")
    foot(d, W, H, h, INK, MUTE, RULE); return img, s, ls, lh, py0 + 56, py1 - 56


def v_framed(h, W, H):
    img, d = RD.canvas(W, H); M = 96; R = W - M; cx = W // 2
    d.rectangle([M - 24, 150, R + 24, H - 200], outline=RULE, width=2)
    d.rectangle([M - 16, 158, R + 16, H - 208], outline=RULE, width=1)
    for (x, y, dx, dy) in [(M - 24, 150, 1, 1), (R + 24, 150, -1, 1), (M - 24, H - 200, 1, -1), (R + 24, H - 200, -1, -1)]:
        d.line([(x, y), (x + dx * 26, y)], fill=RED, width=3); d.line([(x, y), (x, y + dy * 26)], fill=RED, width=3)
    s, ls, lh = fit_card(h["matn"], W, H, 200, H - 250, [72, 65, 59, 53, 48, 43, 39, 34, 30])
    y = 200 + max(0, ((H - 250) - 200 - lh * len(ls)) // 2); f = nk(s)
    for ln in ls:
        d.text((cx, y), ln, font=f, fill=INK, anchor="ma", direction="rtl"); y += lh
    if h["byline"]:
        d.text((cx, H - 246), "من حديث " + h["byline"], font=sn(19), fill=MUTE, anchor="ma", direction="rtl")
    foot(d, W, H, h, INK, MUTE, RULE); return img, s, ls, lh, 200, H - 250


def v_dark(h, W, H):
    img = Image.new("RGB", (W, H), DARK); d = ImageDraw.Draw(img)
    for x in range(0, W, 54):
        d.line([(x, 0), (x, H)], fill=DARKG, width=1)
    for y in range(0, H, 54):
        d.line([(0, y), (W, y)], fill=DARKG, width=1)
    cx = W // 2
    head(d, W, h, DARKP, DARKM, DARKG, GOLD)
    top = 200; bottom = H - 230
    s, ls, lh = fit_card(h["matn"], W, H, top, bottom, [76, 69, 63, 57, 52, 47, 42, 38, 34, 30])
    y = top + max(0, (bottom - top - lh * len(ls)) // 2); f = nk(s)
    for ln in ls:
        d.text((cx, y), ln, font=f, fill=DARKP, anchor="ma", direction="rtl"); y += lh
    y += 30; d.line([(cx - 120, y), (cx + 120, y)], fill=GOLD, width=3); y += 28
    if h["byline"]:
        d.text((cx, y), "من حديث " + h["byline"], font=sn(21), fill=DARKM, anchor="ma", direction="rtl")
    foot(d, W, H, h, DARKP, DARKM, DARKG); return img, s, ls, lh, top, bottom


def v_story(h, W, H):
    img, d = RD.canvas(W, H); cx = W // 2
    head(d, W, h, INK, MUTE, RULE, RED)
    d.ellipse([cx - 52, H - 330, cx + 52, H - 226], outline=RED, width=3)
    d.text((cx, H - 278), RD.ar(h["n"]), font=sn(40), fill=RED, anchor="mm", direction="ltr")
    s, ls, lh = fit_card(h["matn"], W, H, 240, H - 400, [92, 84, 77, 70, 63, 56, 50, 44, 39])
    y = 240 + max(0, ((H - 400) - 240 - lh * len(ls)) // 2); f = nk(s)
    for ln in ls:
        d.text((cx, y), ln, font=f, fill=INK, anchor="ma", direction="rtl"); y += lh
    if h["byline"]:
        d.text((cx, H - 372), "من حديث " + h["byline"], font=sn(20), fill=MUTE, anchor="ma", direction="rtl")
    foot(d, W, H, h, INK, MUTE, RULE); return img, s, ls, lh, 240, H - 400


VAR = {"classic": (v_classic, 1080, 1350), "panel": (v_panel, 1080, 1350), "framed": (v_framed, 1080, 1350),
       "dark": (v_dark, 1080, 1350), "story": (v_story, 1080, 1920)}


if __name__ == "__main__":
    H = load(); rows = []
    od = os.path.join(os.environ.get("CAROUSEL_OUT", "/tmp/carousel"), "out")
    for name, (fn, W, Hh) in VAR.items():
        d = os.path.join(od, "v_" + name); os.makedirs(d, exist_ok=True)
        for h in H:
            img = fn(h, W, Hh)[0]
            p = os.path.join(d, "h%02d.png" % h["n"]); img.save(p)
            rows.append({"n": h["n"], "v": name, "file": p})
    print("rendered", len(rows))
