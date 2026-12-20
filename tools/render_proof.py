#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""render_proof — يرسم دليل بالعين من **نفس قيم الكود** (مش وصف).

ليه رسم ومش صورة من جهاز: الساندبوكس مافيهوش Android SDK ولا emulator (١٫٩ جيجا رام، ١ نواة)،
فبناء APK وتشغيله مش ممكن هنا. اللي بيحصل بدل كده: القيم بتتقرا من ملفات الكوتلن نفسها
(صفوف السمات + الاشتقاق)، وبتترسم بالخطوط اللي التطبيق بيشحنها، بنفس المقاسات والأدوار.
يعني الصورة دليل على **قيمة** و**مقاس** و**تباين**، مش على سلوك اللمس.

usage: render_proof.py <tree> <out_dir> <label>
"""
import os
import sys
import importlib.util

from PIL import Image, ImageDraw, ImageFont
import numpy as np


HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("g7", os.path.join(HERE, "gate_tokens7.py"))
g7 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(g7)

S = 2.0  # dp → px

FONTS = {
    # خط التطبيق المشحون: عربي + لاتيني، فالأرقام والـhex بيتكتبوا مش مربعات.
    "sans": "/tmp/testclone/app/src/main/assets/fonts/ReadexProVar.ttf",
    "sans_b": "/tmp/testclone/app/src/main/assets/fonts/ReadexProVar.ttf",
    "kufi": "/usr/share/fonts/truetype/noto/NotoKufiArabic-Regular.ttf",
    "naskh": "/usr/share/fonts/truetype/noto/NotoNaskhArabic-Regular.ttf",
}
_cache = {}


def font(kind, sp):
    key = (kind, round(sp * S))
    if key not in _cache:
        _cache[key] = ImageFont.truetype(FONTS[kind], max(6, int(round(sp * S))))
    return _cache[key]


def ar(text):
    """Pillow عندها Raqm: بتعمل التشكيل والاتجاه بنفسها، فأي معالجة زيادة بتقلب النص."""
    return text


def hexrgb(h):
    h = h.lstrip("#")
    if len(h) == 8:
        h = h[2:]
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def draw_text(d, xy, text, f, fill, anchor="ra"):
    d.text(xy, ar(text), font=f, fill=fill, anchor=anchor, direction="rtl", language="ar")


def gradient(w, h, top, bottom):
    t, b = np.array(hexrgb(top), float), np.array(hexrgb(bottom), float)
    ramp = np.linspace(0, 1, h)[:, None, None]
    arr = (t[None, None, :] * (1 - ramp) + b[None, None, :] * ramp).astype(np.uint8)
    return Image.fromarray(np.repeat(arr, w, axis=1), "RGB")


# ---------------------------------------------------------------- بطاقة السمة

def theme_card(ro, w_dp=390, h_dp=250):
    w, h = int(w_dp * S), int(h_dp * S)
    img = gradient(w, h, ro["bgTop"], ro["bgBottom"])
    d = ImageDraw.Draw(img)
    r = 12
    # إطار السمة بلون اللكنة ٥٥٪ — نفس اللي Themes22Screen بترسمه.
    pri = hexrgb(ro["accent"])
    edge = tuple(int(c * 0.55 + b * 0.45) for c, b in zip(pri, hexrgb(ro["bgTop"])))
    d.rounded_rectangle([1, 1, w - 2, h - 2], radius=r, outline=edge, width=max(1, int(S)))
    ink = hexrgb(ro["text"])
    pad = int(16 * S)
    draw_text(d, (w - pad, pad), ro["name"], font("sans_b", 16), ink)
    meta = ("%s ، حد %d ، استدارة %d" % ("غامق" if ro["dark"] else "فاتح", 1, 12))
    draw_text(d, (w - pad, pad + int(22 * S)), meta, font("sans", 11), ink)
    # سبعة مربعات: التوكنز السبعة بترتيبها.
    sw = int(26 * S)
    x = w - pad - sw
    for name, val in [("bg", ro["bg"]), ("surface", ro["surface"]), ("line", ro["line"]),
                      ("text", ro["text"]), ("muted", ro["muted"]), ("accent", ro["accent"]),
                      ("accentSoft", ro["accentSoft"])]:
        c = hexrgb(val)
        d.rounded_rectangle([x, pad + int(46 * S), x + sw, pad + int(46 * S) + sw], radius=6, fill=c,
                            outline=tuple(min(255, v + 28) for v in c), width=1)
        x -= sw + int(6 * S)
    # عيّنة نص: الحبر، الحبر الثانوي، واللكنة-كنص (اللي كانت ٣:١ وبقت ٤٫٥:١).
    y = h - int(92 * S)
    draw_text(d, (w - pad, y), "نص السمة الأساسي", font("sans", 16), ink)
    draw_text(d, (w - pad, y + int(24 * S)), "حبر ثانوي ، تسمية", font("sans", 12), hexrgb(ro["muted"]))
    accent_ink = g7.ink_on(ro["accent"], ro["bg"], 4.5)
    draw_text(d, (w - pad, y + int(44 * S)), "لكنة كنص ، تسمية ١٢", font("sans", 12), hexrgb(accent_ink))
    gold = g7.gold_of(ro["bg"], ro["dark"])
    draw_text(d, (w - pad - int(150 * S), y + int(44 * S)), "ذهبي", font("sans", 12), hexrgb(gold))
    # شريط التباين المقيس.
    c_txt = g7.contrast(ro["text"], ro["bg"])
    c_acc = g7.contrast(accent_ink, ro["bg"])
    c_gold = g7.contrast(gold, ro["bg"])
    draw_text(d, (pad, h - int(26 * S)), "تباين: حبر %.2f ، لكنة %.2f ، ذهبي %.2f" % (c_txt, c_acc, c_gold),
              font("sans", 10), hexrgb(ro["muted"]))
    return img


def sheet(rows, path, title, cols=3):
    cards = [theme_card(r) for r in rows]
    cw, ch = cards[0].size
    gap = int(12 * S)
    head = int(40 * S)
    per = (len(cards) + cols - 1) // cols
    W = cols * cw + (cols + 1) * gap
    H = head + per * (ch + gap) + gap
    out = Image.new("RGB", (W, H), (18, 18, 18))
    d = ImageDraw.Draw(out)
    d.text((gap, int(10 * S)), title, font=font("sans_b", 15), fill=(240, 240, 240))
    for i, c in enumerate(cards):
        x = gap + (i % cols) * (cw + gap)
        y = head + (i // cols) * (ch + gap)
        out.paste(c, (x, y))
    out.save(path)
    return out


# ---------------------------------------------------------------- الذهبي قبل/بعد

def gold_strip(rows, path, pick):
    row_h = int(104 * S)
    W = int(620 * S)
    head = int(38 * S)
    out = Image.new("RGB", (W, head + row_h * len(pick) + int(10 * S)), (20, 20, 20))
    d = ImageDraw.Draw(out)
    d.text((int(8 * S), int(9 * S)), "الذهبي واللكنة كنص: قبل ٣٫٠:١ ثم بعد ٤٫٥:١",
           font=font("sans_b", 13), fill=(240, 240, 240), direction="rtl", language="ar")
    for i, name in enumerate(pick):
        ro = next(r for r in rows if r["name"] == name)
        y = head + i * row_h
        ground = Image.new("RGB", (W, row_h), hexrgb(ro["bg"]))
        dd = ImageDraw.Draw(ground)
        before = g7.ink_on(ro["accent"], ro["bg"], 3.0)
        after = g7.ink_on(ro["accent"], ro["bg"], 4.5)
        half = W // 2
        dd.line([half, 0, half, row_h], fill=(120, 120, 120), width=1)
        draw_text(dd, (half - int(12 * S), int(8 * S)),
                  "قبل  %.2f:1" % g7.contrast(before, ro["bg"]), font("sans", 11), hexrgb(ro["muted"]))
        draw_text(dd, (half - int(12 * S), int(30 * S)), "تسمية ذهبية ١٢ نقطة", font("sans", 12), hexrgb(before))
        draw_text(dd, (W - int(12 * S), int(8 * S)),
                  "بعد  %.2f:1" % g7.contrast(after, ro["bg"]), font("sans", 11), hexrgb(ro["muted"]))
        draw_text(dd, (W - int(12 * S), int(30 * S)), "تسمية ذهبية ١٢ نقطة", font("sans", 12), hexrgb(after))
        gold = g7.gold_of(ro["bg"], ro["dark"])
        dd.rounded_rectangle([int(12 * S), int(58 * S), int(12 * S) + int(18 * S), int(58 * S) + int(18 * S)],
                             radius=4, fill=hexrgb(gold))
        draw_text(dd, (int(38 * S), int(60 * S)),
                  "ذهبي التوكن %.2f:1" % g7.contrast(gold, ro["bg"]),
                  font("sans", 10), hexrgb(ro["muted"]), anchor="la")
        draw_text(dd, (W - int(12 * S), int(60 * S)), "%s" % name,
                  font("sans", 10), hexrgb(ro["muted"]))
        out.paste(ground, (0, y))
    out.save(path)
    return out


# ---------------------------------------------------------------- شاشة السبحة

def tasbih(count_text, path, w_dp=390, h_dp=560):
    ro = next(r for r in [g7.roles_of(x) for x in g7.theme_rows(TREE)] if r["name"] == "مرجان")
    w, h = int(w_dp * S), int(h_dp * S)
    img = Image.new("RGB", (w, h), hexrgb(ro["bg"]))
    d = ImageDraw.Draw(img)
    ink = hexrgb(ro["text"])
    pri = hexrgb(ro["accent"])
    pad = int(20 * S)
    draw_text(d, (w - pad, pad), "السبحة الإلكترونية", font("kufi", 24), ink)
    draw_text(d, (w - pad, pad + int(44 * S)), count_text, font("sans", 57), ink)
    draw_text(d, (w - pad, pad + int(120 * S)), "بلا هدف محدد", font("sans", 14), ink)
    # صف أهداف: بلا هدف / ٣٣ / ٩٩ / ١٠٠
    y = pad + int(160 * S)
    labels = ["بلا هدف", "٣٣", "٩٩", "١٠٠"]
    x = w - pad
    for i, lab in enumerate(labels):
        f = font("sans_b", 14)
        tw = d.textlength(ar(lab), font=f, direction="rtl")
        bw = tw + int(18 * S)
        d.rounded_rectangle([x - bw, y, x, y + int(34 * S)], radius=int(17 * S),
                            outline=pri, width=max(1, int(S)), fill=pri if i == 0 else (255, 255, 255))
        draw_text(d, (x - bw // 2, y + int(9 * S)), lab, f, (255, 255, 255) if i == 0 else pri, anchor="ma")
        x -= bw + int(6 * S)
    # زرار الزيادة
    y2 = y + int(60 * S)
    d.rounded_rectangle([pad, y2, w - pad, y2 + int(48 * S)], radius=int(24 * S), fill=pri)
    draw_text(d, (w // 2, y2 + int(15 * S)), "زيادة واحدة", font("sans_b", 14), (255, 255, 255), anchor="ma")
    img.save(path)
    return img


TREE = "."


def main(before_tree, after_tree, out):
    global TREE
    os.makedirs(out, exist_ok=True)
    TREE = after_tree
    b_rows = [g7.roles_of(r) for r in g7.theme_rows(before_tree)]
    a_rows = [g7.roles_of(r) for r in g7.theme_rows(after_tree)]
    b_img = sheet(b_rows, os.path.join(out, "themes_before.png"), "الـ٣٧ سمة ، نفس القيم")
    a_img = sheet(a_rows, os.path.join(out, "themes_after.png"), "الـ٣٧ سمة ، نفس القيم")
    if b_img.size != a_img.size:
        print("SIZE DIFF %s %s" % (b_img.size, a_img.size))
        return 1
    B, A = np.asarray(b_img, int), np.asarray(a_img, int)
    diff = np.abs(B - A)
    changed = int((diff.sum(axis=2) > 0).sum())
    print("THEME SHEET: %dx%d ، بكسلات مختلفة = %d من %d (أقصى فرق قناة = %d)" %
          (b_img.size[0], b_img.size[1], changed, B.shape[0] * B.shape[1], int(diff.max())))
    worst = sorted(a_rows, key=lambda r: g7.contrast(g7.ink_on(r["accent"], r["bg"], 3.0), r["bg"]))[:6]
    gold_strip(a_rows, os.path.join(out, "gold_before_after.png"), [r["name"] for r in worst])
    tasbih("\u0660", os.path.join(out, "tasbih_zero_before.png"))
    tasbih("0", os.path.join(out, "tasbih_zero_after.png"))
    tasbih("\u0663\u0660", os.path.join(out, "tasbih_30_before.png"))
    tasbih("30", os.path.join(out, "tasbih_30_after.png"))
    for n in ("themes_before.png", "themes_after.png", "gold_before_after.png",
              "tasbih_zero_before.png", "tasbih_zero_after.png",
              "tasbih_30_before.png", "tasbih_30_after.png"):
        print("  " + os.path.join(out, n))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1], sys.argv[2], sys.argv[3]))
