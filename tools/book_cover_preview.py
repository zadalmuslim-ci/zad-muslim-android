#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""book_cover_preview — معاينة أغطية الكتب كصور.

الغلاف في التطبيق بيتولّد بالكود ([BookCover.kt]): تدرّج + زخرفة + كعب + نص، وكل رقم فيه من
[DesignTokens] في [DesignSpec.kt]. السكربت ده بيرسم نفس الغلاف بنفس الأرقام **المقروءة من الملف
نفسه** (مش مكتوبة هنا تاني)، فالمعاينة بتتحرك مع التوكنز: لو رقم اتغيّر في Kotlin، الصورة بتتغيّر.

اللي السكربت **مش** بيعمله: مش بيشغّل Compose. ده رسم مطابق للهندسة والألوان، مش لقطة من محاكي.
اللقطة الحقيقية بتيجي من GoldenScreensTest على رانر CI بعد تركيب الپاتش.

usage: book_cover_preview.py <tree> <outdir> [--w 148] [--big 420]
"""
import colorsys
import json
import os
import re
import sys

from PIL import Image, ImageDraw, ImageFont

ASSET = "app/src/main/assets/oi_books.json"
SPEC = "app/src/main/java/com/zadmuslim/app2/DesignSpec.kt"
FONT_UI = "app/src/main/assets/fonts/ReadexProVar.ttf"
FONT_NASKH = "app/src/main/assets/fonts/NotoNaskhArabicVar.ttf"

AR = "٠١٢٣٤٥٦٧٨٩"


def ar(n):
    return "".join(AR[int(c)] if c.isdigit() else c for c in str(n))


def tokens(root):
    """كل `const val COVER_*` و`val COVER_*` من ملف التوكنز — المصدر الوحيد للأرقام."""
    text = open(os.path.join(root, SPEC), encoding="utf-8").read()
    out = {}
    for m in re.finditer(r"const val (COVER_\w+)\s*=\s*([-\d.]+)f?", text):
        out[m.group(1)] = float(m.group(2))
    for m in re.finditer(r"val (COVER_\w+)\s*=\s*floatArrayOf\(([^)]*)\)", text):
        out[m.group(1)] = [float(x.strip().rstrip("f")) for x in m.group(2).split(",")]
    return out


def hsl(h, s, l):
    r, g, b = colorsys.hls_to_rgb((h % 360) / 360.0, l, s)
    return (r, g, b)


def over(fg, bg, alpha):
    return tuple(fg[i] * alpha + bg[i] * (1 - alpha) for i in range(3))


def to255(c):
    return tuple(max(0, min(255, int(round(v * 255)))) for v in c)


def art_of(ordinal, T):
    slot = int(ordinal * int(T["COVER_STRIDE"])) % int(T["COVER_SLOTS"])
    hue = 360.0 * slot / float(T["COVER_SLOTS"])
    return (hue, ordinal % int(T["COVER_MOTIFS"]))


def colors_of(hue, dark, T):
    top = T["COVER_DARK_TOP"] if dark else T["COVER_LIGHT_TOP"]
    bot = T["COVER_DARK_BOTTOM"] if dark else T["COVER_LIGHT_BOTTOM"]
    ink = T["COVER_DARK_INK"] if dark else T["COVER_LIGHT_INK"]
    acc = T["COVER_DARK_ACCENT"] if dark else T["COVER_LIGHT_ACCENT"]
    return hsl(hue, *top), hsl(hue, *bot), hsl(hue, *ink), hsl(hue, *acc)


def author_of(b):
    lic = b.get("lic", "")
    end = lic.find(" والنص")
    head = lic[:end] if end > 0 else lic
    dash = head.rfind(" - ")
    if dash < 0:
        return ""
    raw = re.sub(r"\(ت[^)]*\)", "", head[dash + 3:]).strip()
    return "" if raw == "مؤلف الكتاب" or len(raw) < 3 else raw


def years_of(b):
    for s in (b.get("note", ""), b.get("lic", "")):
        m = re.search(r"\(ت\s*([^)]*)\)", s)
        if m:
            return "توفي " + re.sub(r"\s+هـ", "هـ", ar(m.group(1).strip()))
    return ""


def byline_of(b):
    a, y = author_of(b), years_of(b)
    if a and y:
        return a + " · " + y
    return a or y


def star(draw, cx, cy, r, color, w):
    pts = []
    import math
    for k in range(16):
        rr = r if k % 2 == 0 else r * 0.45
        a = math.pi * k / 8.0 - math.pi / 2.0
        pts.append((cx + rr * math.cos(a), cy + rr * math.sin(a)))
    draw.line(pts + [pts[0]], fill=color, width=w, joint="curve")


def motif(draw, index, W, H, color, w, T):
    import math
    idx = index % int(T["COVER_MOTIFS"])
    w = max(1, int(round(w * T["COVER_MOTIF_WEIGHT"][idx])))
    if idx == 0:
        cols, rows = 4, 6
        cw, ch = W / cols, H / rows
        for r in range(rows):
            for c in range(cols):
                star(draw, cw * (c + 0.5), ch * (r + 0.5), min(cw, ch) * 0.26, color, w)
    elif idx == 1:
        for k in range(1, 5):
            inset = W * 0.11 * k
            side = W - inset * 2
            if side <= 0:
                continue
            draw.arc([inset, H * 0.86 - side, inset + side, H * 0.86], 180, 360, fill=color, width=w)
    elif idx == 2:
        y = H * 0.10
        step = W / 6.0
        while y < H:
            pts = [(0.0, y)]
            x, up = 0.0, True
            while x < W:
                x += step
                pts.append((min(x, W), y + (-H * 0.022 if up else H * 0.022)))
                up = not up
            draw.line(pts, fill=color, width=w)
            y += H * 0.095
    elif idx == 3:
        step = W / 2.5
        x = -H
        while x < W + H:
            draw.line([(x, 0), (x + H, H)], fill=color, width=w)
            draw.line([(x, H), (x + H, 0)], fill=color, width=w)
            x += step
    elif idx == 4:
        for k in range(1, 4):
            inset = W * 0.09 * k
            if W - inset * 2 <= 0 or H - inset * 2 <= 0:
                continue
            draw.rectangle([inset, inset, W - inset, H - inset], outline=color, width=w)
    else:
        step = W / 6.0
        y = step * 0.5
        while y < H:
            x = step * 0.5
            while x < W:
                r = w * T["COVER_DOT_RADIUS_X"]
                draw.ellipse([x - r, y - r, x + r, y + r], fill=color)
                x += step
            y += step


def wrap(draw, text, font, maxw, maxlines):
    words = text.split()
    lines, cur = [], ""
    for wd in words:
        trial = (cur + " " + wd).strip()
        if draw.textlength(trial, font=font) <= maxw or not cur:
            cur = trial
        else:
            lines.append(cur)
            cur = wd
            if len(lines) == maxlines:
                break
    if cur and len(lines) < maxlines:
        lines.append(cur)
    if len(lines) == maxlines and " ".join(lines) != text:
        last = lines[-1]
        while last and draw.textlength(last + "…", font=font) > maxw:
            last = last[:-1]
        lines[-1] = last + "…"
    return lines


def draw_cover(book, cat, ordinal, dark, W, T, big=False):
    H = int(round(W / T["COVER_ASPECT"]))
    hue, mo = art_of(ordinal, T)
    top, bot, ink, acc = colors_of(hue, dark, T)
    im = Image.new("RGB", (W, H))
    d = ImageDraw.Draw(im, "RGBA")
    for y in range(H):
        t = y / max(1, H - 1)
        d.line([(0, y), (W, y)], fill=to255(tuple(top[i] + (bot[i] - top[i]) * t for i in range(3))))
    scale = W / 148.0
    sw = max(1, int(round(T["COVER_MOTIF_STROKE_DP"] * scale)))
    m_alpha = T["COVER_MOTIF_ALPHA_DARK"] if dark else T["COVER_MOTIF_ALPHA"]
    fade = min(1.0, max(0.35, W / T["COVER_MOTIF_FULL_W_DP"]))
    sp = W * T["COVER_SPINE_FRAC"]
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    motif(ld, mo, int(W - sp), H, to255(acc) + (int(m_alpha * fade * 255),), sw, T)
    im.paste(layer, (0, 0), layer)
    d = ImageDraw.Draw(im, "RGBA")
    d.rectangle([W - sp, 0, W, H], fill=to255(acc) + (int(T["COVER_MOTIF_ALPHA"] * 255),))
    star(d, W - sp * 0.5, H * 0.90, sp * 0.34, to255(ink) + (255,), max(1, int(T["COVER_MOTIF_STROKE_DP"] * scale)))
    d.rectangle([0, 0, W - 1, H - 1], outline=to255(ink) + (int(0.12 * 255),), width=max(1, int(T["COVER_RIM_DP"] * scale)))

    pad_s = W * T["COVER_PAD_FRAC"]
    pad_e = W * (T["COVER_PAD_FRAC"] + T["COVER_SPINE_FRAC"])
    pad_v = W * T["COVER_PAD_FRAC"]
    textw = W - pad_s - pad_e
    f_cap = ImageFont.truetype(os.path.join(TREE, FONT_UI), max(9, int(round(12 * scale))))
    long_title = len(book["name"]) > int(T["COVER_LONG_TITLE_CHARS"])
    title_sp = 18 if big else (12 if long_title else 13)
    title_ln = 26 if big else (18 if long_title else 20)
    f_title = ImageFont.truetype(os.path.join(TREE, FONT_UI), max(10, int(round(title_sp * scale))))
    cap_line = int(round(18 * scale))
    title_line = int(round(title_ln * scale))
    maxlines = int(T["COVER_TITLE_LINES_BIG"] if big else T["COVER_TITLE_LINES"])
    title = wrap(d, book["name"], f_title, textw, maxlines)
    author = author_of(book)
    years = years_of(book)

    def put(txt, font, yy, color):
        wd = d.textlength(txt, font=font)
        d.text((W - pad_e - wd, yy), txt, font=font, fill=color, direction="rtl")

    y = pad_v
    if author:
        put(author, f_cap, y, to255(ink))
        y += cap_line
    for ln in title:
        put(ln, f_title, y, to255(ink))
        y += title_line
    y += int(round(4 * scale))
    rule_h = max(1, int(round(T["COVER_RIM_DP"] * scale)))
    d.rectangle([W - pad_e - textw, y, W - pad_e, y + rule_h], fill=to255(ink) + (255,))
    if years:
        put(years, f_cap, H - pad_v - cap_line, to255(ink))
    return im


def main():
    root = sys.argv[1]
    out = sys.argv[2]
    global TREE
    TREE = root
    os.makedirs(out, exist_ok=True)
    T = tokens(root)
    d = json.load(open(os.path.join(root, ASSET), encoding="utf-8"))
    books = [b for b in d["books"] if "alias" not in b and not (b.get("hidden") in (True, "true"))]
    cats = {k: v[0] for k, v in d["cats"].items()}
    books.sort(key=lambda b: b["key"])
    ords = {b["key"]: i for i, b in enumerate(books)}
    print("books", len(books), "cats", len(cats))
    # ١٢ غلافًا مكبّرًا: أكبر عشرة + اثنان من تصنيفات تانية
    picks = sorted(books, key=lambda b: -len(b["name"]))[:8]
    seen = {b["cat"] for b in picks}
    for b in books:
        if len(picks) >= 12:
            break
        if b["cat"] not in seen:
            picks.append(b)
            seen.add(b["cat"])
    for b in books:
        if len(picks) >= 12:
            break
        if b not in picks:
            picks.append(b)
    for dark in (False, True):
        for b in picks:
            im = draw_cover(b, cats.get(b["cat"], ""), ords[b["key"]], dark, 420, T)
            tag = "dark" if dark else "light"
            im.save(os.path.join(out, "cover_%s_%s.png" % (b["key"], tag)))
    # شبكة المكتبة: قبل (صفوف نصّية) وبعد (أغطية)
    cat = "sunna"
    row = [b for b in books if b["cat"] == cat][:6]
    for dark in (False, True):
        grid_after(row, cats.get(cat, ""), ords, dark, T, os.path.join(out, "grid_after_%s.png" % ("dark" if dark else "light")))
        grid_before(row, cats.get(cat, ""), dark, T, os.path.join(out, "grid_before_%s.png" % ("dark" if dark else "light")))
    print("wrote", len(os.listdir(out)), "files to", out)


def page_bg(dark, T):
    return (18, 22, 26) if dark else (246, 244, 240)


def ink_of(dark):
    return (237, 239, 239) if dark else (24, 26, 28)


def grid_after(row, cat, ords, dark, T, path):
    W = 412
    H = 860
    im = Image.new("RGB", (W, H), page_bg(dark, T))
    d = ImageDraw.Draw(im)
    f_title = ImageFont.truetype(os.path.join(TREE, FONT_NASKH), 30)
    f_sub = ImageFont.truetype(os.path.join(TREE, FONT_UI), 13)
    f_btn = ImageFont.truetype(os.path.join(TREE, FONT_UI), 15)
    d.text((W - 18, 40), "المكتبة", font=f_title, fill=ink_of(dark), anchor="ra", direction="rtl")
    d.text((W - 18, 84), ar(len(row)) + " كتب في «السنة والآثار»", font=f_sub, fill=ink_of(dark), anchor="ra", direction="rtl")
    d.text((W - 18, 112), "المكتبة", font=f_btn, fill=(90, 120, 200) if not dark else (150, 180, 255), anchor="ra", direction="rtl")
    gap = 10
    cols = 2
    cw = (W - 36 - gap) // cols
    x0 = 18
    y = 150
    for i, b in enumerate(row):
        c, r = i % cols, i // cols
        x = W - 18 - cw - c * (cw + gap)
        yy = y + r * int(cw / T["COVER_ASPECT"] + 12)
        cv = draw_cover(b, cat, ords[b["key"]], dark, cw, T)
        im.paste(cv, (x, yy))
    im.save(path)


def grid_before(row, cat, dark, T, path):
    W = 412
    H = 860
    im = Image.new("RGB", (W, H), page_bg(dark, T))
    d = ImageDraw.Draw(im)
    f_title = ImageFont.truetype(os.path.join(TREE, FONT_NASKH), 30)
    f_sub = ImageFont.truetype(os.path.join(TREE, FONT_UI), 13)
    f_row = ImageFont.truetype(os.path.join(TREE, FONT_NASKH), 17)
    f_btn = ImageFont.truetype(os.path.join(TREE, FONT_UI), 15)
    d.text((W - 18, 40), "المكتبة", font=f_title, fill=ink_of(dark), anchor="ra", direction="rtl")
    d.text((W - 18, 84), ar(len(row)) + " كتب في «السنة والآثار»", font=f_sub, fill=ink_of(dark), anchor="ra", direction="rtl")
    d.text((W - 18, 112), "المكتبة", font=f_btn, fill=(90, 120, 200) if not dark else (150, 180, 255), anchor="ra", direction="rtl")
    y = 150
    for b in row:
        d.rectangle([18, y, W - 18, y + 64], fill=(232, 228, 220) if not dark else (34, 38, 42))
        d.rectangle([W - 40, y + 18, W - 26, y + 46], fill=(140, 140, 140))
        d.text((W - 52, y + 14), b["name"][:30], font=f_row, fill=ink_of(dark), anchor="ra", direction="rtl")
        d.text((W - 52, y + 40), years_of(b), font=f_sub, fill=(120, 120, 120), anchor="ra", direction="rtl")
        y += 72
    im.save(path)


if __name__ == "__main__":
    main()
