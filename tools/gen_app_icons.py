#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يولّد أصول أيقونات زاد المسلم الحقيقية (PNG) لكل بديل، بنفس هوية التطبيق (أخضر/ذهبي/عاجي).

كل بديل بيطلع:
  drawable-nodpi/ic_v<N>_bg.png      432x432  (طبقة الخلفية للـadaptive icon)
  drawable-nodpi/ic_v<N>_fg.png      432x432  (طبقة المقدمة، شفافة، المحتوى داخل المنطقة الآمنة)
  drawable-nodpi/ic_v<N>_mono.png    432x432  (الطبقة الأحادية لأندرويد ١٣+)
  mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_v<N>.png + _round.png  (للأجهزة قبل أندرويد ٨)
  mipmap-anydpi-v26/ic_launcher_v<N>.xml
"""
import os, math, sys
from PIL import Image, ImageDraw, ImageChops, ImageFilter

K = 4                      # supersampling
S = 432                    # حجم الطبقة بالبكسل (108dp @ xxxhdpi)
B = S * K

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res")
GOLD = (216, 178, 94)
GOLD_HI = (246, 220, 158)
GOLD_LO = (176, 136, 58)
IVORY = (250, 246, 234)
IVORY_LO = (226, 216, 194)
SILVER = (222, 228, 232)
SILVER_HI = (247, 250, 252)
SILVER_LO = (176, 186, 194)
COPPER = (206, 140, 92)
COPPER_HI = (238, 180, 132)


def sc(v):
    return int(round(v * K))


def grad(c1, c2):
    """تدرّج رأسي + وهج خفيف في النص، على قماش B×B."""
    top = Image.new("RGB", (1, B))
    d = ImageDraw.Draw(top)
    for y in range(B):
        t = y / (B - 1)
        d.point((0, y), tuple(int(c1[i] + (c2[i] - c1[i]) * t) for i in range(3)))
    img = top.resize((B, B), Image.BILINEAR)
    glow = Image.new("L", (B, B), 0)
    gd = ImageDraw.Draw(glow)
    for r in range(int(B * 0.62), 0, -sc(6)):
        a = int(46 * (1 - r / (B * 0.62)) ** 2)
        gd.ellipse([B // 2 - r, int(B * 0.30) - r, B // 2 + r, int(B * 0.30) + r], fill=a)
    glow = glow.filter(ImageFilter.GaussianBlur(sc(6)))
    light = Image.new("RGB", (B, B), (255, 255, 255))
    return Image.composite(light, img, glow.point(lambda v: v // 3))


def gold_grad():
    g = Image.new("RGB", (B, B))
    d = ImageDraw.Draw(g)
    for y in range(B):
        t = y / (B - 1)
        c = tuple(int(GOLD_HI[i] + (GOLD_LO[i] - GOLD_HI[i]) * t) for i in range(3))
        d.line([(0, y), (B, y)], fill=c)
    return g


def silver_grad():
    g = Image.new("RGB", (B, B))
    d = ImageDraw.Draw(g)
    for y in range(B):
        t = y / (B - 1)
        c = tuple(int(SILVER_HI[i] + (SILVER_LO[i] - SILVER_HI[i]) * t) for i in range(3))
        d.line([(0, y), (B, y)], fill=c)
    return g


def copper_grad():
    g = Image.new("RGB", (B, B))
    d = ImageDraw.Draw(g)
    for y in range(B):
        t = y / (B - 1)
        c = tuple(int(COPPER_HI[i] + (COPPER[i] - COPPER_HI[i]) * t) for i in range(3))
        d.line([(0, y), (B, y)], fill=c)
    return g


def canvas():
    return Image.new("L", (B, B), 0)


def paste_grad(mask, gimg, base):
    base.paste(gimg, (0, 0), mask)


def circle(d, cx, cy, r, fill=255):
    d.ellipse([sc(cx - r), sc(cy - r), sc(cx + r), sc(cy + r)], fill=fill)


def ring(d, cx, cy, r, w, fill=255):
    d.ellipse([sc(cx - r), sc(cy - r), sc(cx + r), sc(cy + r)], outline=fill, width=sc(w))


def star_pts(cx, cy, r_out, r_in, n=5, rot=-90):
    pts = []
    for i in range(n * 2):
        r = r_out if i % 2 == 0 else r_in
        a = math.radians(rot + i * 180 / n)
        pts.append((sc(cx + r * math.cos(a)), sc(cy + r * math.sin(a))))
    return pts


def crescent_mask(cx, cy, r, dx, dy, rin):
    m = canvas()
    d = ImageDraw.Draw(m)
    circle(d, cx, cy, r)
    cut = canvas()
    dc = ImageDraw.Draw(cut)
    circle(dc, cx + dx, cy + dy, rin)
    return ImageChops.subtract(m, cut)


def round_rect(d, x0, y0, x1, y1, r, fill=255):
    d.rounded_rectangle([sc(x0), sc(y0), sc(x1), sc(y1)], radius=sc(r), fill=fill)


def glass(base, mask):
    """لمعة زجاج: شريط أبيض شفاف مائل فوق الشكل."""
    hi = Image.new("L", (B, B), 0)
    hd = ImageDraw.Draw(hi)
    hd.polygon([(0, 0), (B, 0), (0, int(B * 0.72))], fill=54)
    hi = ImageChops.multiply(hi, mask)
    hi = hi.filter(ImageFilter.GaussianBlur(sc(2)))
    white = Image.new("RGB", (B, B), (255, 255, 255))
    base.paste(white, (0, 0), hi)


# ---------------------------------------------------------------- الرسومات
def motif_crescent(base):
    m = crescent_mask(196, 214, 118, 46, -22, 100)
    g = gold_grad()
    paste_grad(m, g, base)
    star = canvas()
    ImageDraw.Draw(star).polygon(star_pts(268, 168, 40, 15), fill=255)
    paste_grad(star, g, base)
    glass(base, ImageChops.lighter(m, star))


def motif_book(base):
    """مصحف مفتوح: صفحتين عاجيتين بسطور ذهبية وكعب ذهبي."""
    pages = canvas()
    d = ImageDraw.Draw(pages)
    d.polygon([(sc(122), sc(178)), (sc(206), sc(160)), (sc(206), sc(292)), (sc(126), sc(300))], fill=255)
    d.polygon([(sc(310), sc(178)), (sc(226), sc(160)), (sc(226), sc(292)), (sc(306), sc(300))], fill=255)
    paste_grad(pages, Image.new("RGB", (B, B), IVORY), base)
    g = gold_grad()
    spine = canvas()
    ImageDraw.Draw(spine).polygon([(sc(206), sc(160)), (sc(226), sc(160)), (sc(226), sc(292)), (sc(206), sc(292))], fill=255)
    paste_grad(spine, g, base)
    lines = canvas()
    ld = ImageDraw.Draw(lines)
    for i in range(4):
        y = 192 + i * 26
        ld.line([(sc(136), sc(y + 6)), (sc(196), sc(y))], fill=255, width=sc(4))
        ld.line([(sc(236), sc(y)), (sc(296), sc(y + 6))], fill=255, width=sc(4))
    paste_grad(lines, g, base)
    glass(base, pages)


def motif_dome(base):
    """قبة ومآذن: نصف دائرة فضية على قاعدة، ومئذنتين رفيعتين."""
    g = silver_grad()
    dome = canvas()
    d = ImageDraw.Draw(dome)
    d.pieslice([sc(140), sc(150), sc(292), sc(302)], 180, 360, fill=255)
    round_rect(d, 128, 226, 304, 300, 10)
    paste_grad(dome, g, base)
    fin = canvas()
    fd = ImageDraw.Draw(fin)
    circle(fd, 216, 138, 10)
    fd.line([(sc(216), sc(126)), (sc(216), sc(112))], fill=255, width=sc(7))
    for x in (118, 314):
        round_rect(fd, x - 13, 178, x + 13, 300, 7)
        round_rect(fd, x - 18, 190, x + 18, 200, 5)
        circle(fd, x, 172, 16)
        fd.line([(sc(x), sc(152)), (sc(x), sc(138))], fill=255, width=sc(7))
    paste_grad(fin, g, base)
    glass(base, ImageChops.lighter(dome, fin))


def motif_mihrab(base):
    """محراب: قوس مزدوج بقاعدة."""
    g = gold_grad()
    a1 = canvas()
    d = ImageDraw.Draw(a1)
    d.pieslice([sc(136), sc(120), sc(296), sc(280)], 180, 360, fill=255)
    d.rectangle([sc(136), sc(198), sc(296), sc(302)], fill=255)
    a2 = canvas()
    d2 = ImageDraw.Draw(a2)
    d2.pieslice([sc(166), sc(150), sc(266), sc(250)], 180, 360, fill=255)
    d2.rectangle([sc(166), sc(198), sc(266), sc(302)], fill=255)
    ring_mask = ImageChops.subtract(a1, a2)
    paste_grad(ring_mask, g, base)
    line = canvas()
    ImageDraw.Draw(line).rectangle([sc(118), sc(302), sc(314), sc(318)], fill=255)
    paste_grad(line, g, base)
    lamp = canvas()
    ImageDraw.Draw(lamp).polygon(star_pts(216, 232, 30, 12, 8, -90), fill=255)
    paste_grad(lamp, g, base)
    glass(base, ImageChops.lighter(ring_mask, line))


def motif_khatam(base):
    """نجمة ثمانية (خاتم): اتحاد مربعين متساويين، واحد مدوّر ٤٥°، وقلب ذهبي."""
    g = gold_grad()
    star = canvas()
    d = ImageDraw.Draw(star)
    R = 86
    d.polygon([(sc(216 - R), sc(216 - R)), (sc(216 + R), sc(216 - R)),
               (sc(216 + R), sc(216 + R)), (sc(216 - R), sc(216 + R))], fill=255)
    cr = R * math.sqrt(2)
    pts = [(sc(216 + cr * math.cos(math.radians(a))), sc(216 + cr * math.sin(math.radians(a))))
           for a in (0, 90, 180, 270)]
    d.polygon(pts, fill=255)
    hole = canvas()
    ImageDraw.Draw(hole).polygon(star_pts(216, 216, 50, 50 * 0.4142, 8, -67.5), fill=255)
    paste_grad(ImageChops.subtract(star, hole), g, base)
    dot = canvas()
    ImageDraw.Draw(dot).polygon(star_pts(216, 216, 26, 26 * 0.4142, 8, -67.5), fill=255)
    paste_grad(dot, g, base)
    glass(base, star)


def motif_rubhizb(base):
    """ربع الحزب: مربعين متداخلين + نقطة."""
    g = gold_grad()
    m = canvas()
    d = ImageDraw.Draw(m)
    for rot in (0, 45):
        pts = []
        for a in (45, 135, 225, 315):
            ang = math.radians(a + rot)
            pts.append((sc(216 + 118 * math.cos(ang)), sc(216 + 118 * math.sin(ang))))
        d.polygon(pts, outline=255, width=sc(13))
    paste_grad(m, g, base)
    dot = canvas()
    circle(ImageDraw.Draw(dot), 216, 216, 30)
    paste_grad(dot, g, base)
    glass(base, m)


def motif_misbaha(base):
    """مسبحة: حلقة خرز + شرابة."""
    g = copper_grad()
    m = canvas()
    d = ImageDraw.Draw(m)
    n = 11
    for i in range(n):
        a = math.radians(-90 + i * (360 / n))
        circle(d, 216 + 96 * math.cos(a), 200 + 96 * math.sin(a), 19)
    d.line([(sc(216 + 96 * math.cos(math.radians(-90))), sc(200 + 96 * math.sin(math.radians(-90)))),
            (sc(216), sc(150))], fill=255, width=sc(10))
    circle(d, 216, 146, 15)
    round_rect(d, 208, 300, 224, 342, 6)
    circle(d, 216, 302, 11)
    paste_grad(m, g, base)
    glass(base, m)


def motif_lantern(base):
    """فانوس: إطار ذهبي، زجاج مضيء، وقاعدة."""
    g = gold_grad()
    body = canvas()
    d = ImageDraw.Draw(body)
    d.polygon([(sc(176), sc(158)), (sc(256), sc(158)), (sc(266), sc(286)), (sc(166), sc(286))], fill=255)
    round_rect(d, 162, 282, 270, 306, 9)
    round_rect(d, 182, 138, 250, 160, 9)
    paste_grad(body, g, base)
    inner = canvas()
    ImageDraw.Draw(inner).polygon([(sc(188), sc(172)), (sc(244), sc(172)), (sc(252), sc(274)), (sc(180), sc(274))], fill=255)
    base.paste(Image.new("RGB", (B, B), (46, 32, 18)), (0, 0), inner)
    panes = canvas()
    pd = ImageDraw.Draw(panes)
    for x0, x1 in ((190, 208), (212, 230), (234, 250)):
        pd.polygon([(sc(x0), sc(176)), (sc(x1), sc(176)), (sc(x1 + 2), sc(270)), (sc(x0 - 1), sc(270))], fill=255)
    base.paste(Image.new("RGB", (B, B), (255, 252, 226)), (0, 0), panes)
    glow = panes.filter(ImageFilter.GaussianBlur(sc(8))).point(lambda v: int(v * 0.55))
    base.paste(Image.new("RGB", (B, B), (255, 226, 150)), (0, 0), glow)
    top = canvas()
    td = ImageDraw.Draw(top)
    circle(td, 216, 128, 11)
    td.line([(sc(216), sc(118)), (sc(216), sc(100))], fill=255, width=sc(7))
    paste_grad(top, g, base)
    glass(base, body)


def motif_rosette(base):
    """وردة زخرفية: ثمانية تويجات مفصولة، وإطار رفيع، وقلب ذهبي."""
    g = silver_grad()
    frame = canvas()
    ring(ImageDraw.Draw(frame), 216, 216, 128, 7)
    paste_grad(frame, g, base)
    m = canvas()
    d = ImageDraw.Draw(m)
    for i in range(8):
        a = math.radians(i * 45)
        circle(d, 216 + 84 * math.cos(a), 216 + 84 * math.sin(a), 32)
    paste_grad(m, g, base)
    core = canvas()
    circle(ImageDraw.Draw(core), 216, 216, 40)
    paste_grad(core, gold_grad(), base)
    glass(base, m)


def motif_closed_book(base):
    """مصحف مغلق: غلاف ذهبي الإطار وهلال على الغلاف."""
    cover = canvas()
    d = ImageDraw.Draw(cover)
    round_rect(d, 142, 118, 290, 318, 16)
    paste_grad(cover, Image.new("RGB", (B, B), IVORY), base)
    g = gold_grad()
    frame = canvas()
    fd = ImageDraw.Draw(frame)
    fd.rounded_rectangle([sc(142), sc(118), sc(290), sc(318)], radius=sc(16), outline=255, width=sc(12))
    fd.line([(sc(262), sc(122)), (sc(262), sc(314))], fill=255, width=sc(9))
    paste_grad(frame, g, base)
    mark = canvas()
    md = ImageDraw.Draw(mark)
    md.polygon(star_pts(196, 200, 30, 12, 8, -90), fill=255)
    paste_grad(mark, g, base)
    glass(base, cover)


ICONS = [
    # (n, name, bg1, bg2, motif, accent label)
    (1, "هلال ونجمة", (10, 74, 58), (4, 40, 32), motif_crescent, "ذهبي"),
    (2, "مصحف مفتوح", (94, 22, 40), (52, 10, 22), motif_book, "عاجي"),
    (3, "قبة ومآذن", (16, 34, 62), (7, 16, 34), motif_dome, "فضي"),
    (4, "محراب", (34, 36, 40), (14, 15, 18), motif_mihrab, "ذهبي"),
    (5, "نجمة ثمانية", (240, 236, 224), (206, 198, 178), motif_khatam, "ذهبي على عاجي"),
    (6, "ربع الحزب", (14, 78, 74), (6, 44, 42), motif_rubhizb, "ذهبي"),
    (7, "مسبحة", (52, 32, 24), (26, 15, 11), motif_misbaha, "نحاسي"),
    (8, "فانوس", (18, 18, 22), (6, 6, 8), motif_lantern, "ذهبي"),
    (9, "وردة زخرفية", (12, 56, 46), (5, 30, 25), motif_rosette, "فضي"),
    (10, "مصحف مغلق", (22, 30, 54), (10, 14, 28), motif_closed_book, "عاجي"),
]

DENS = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}


def mono_from(fg):
    """الطبقة الأحادية: نفس الصورة الظاهرة بلا خلفية، بيضاء."""
    a = fg.split()[-1]
    m = Image.new("RGBA", fg.size, (255, 255, 255, 0))
    m.putalpha(a)
    return m


def main():
    made = []
    for n, name, c1, c2, motif, accent in ICONS:
        bg = grad(c1, c2)
        fg_rgb = Image.new("RGB", (B, B), (0, 0, 0))
        motif(fg_rgb)
        # alpha = كل بكسل اتغيّر عن الأسود
        diff = ImageChops.difference(fg_rgb, Image.new("RGB", (B, B), (0, 0, 0))).convert("L")
        alpha = diff.point(lambda v: 255 if v > 6 else int(v * 42))
        fg = fg_rgb.convert("RGBA")
        fg.putalpha(alpha)
        bg_s = bg.resize((S, S), Image.LANCZOS).convert("RGBA")
        fg_s = fg.resize((S, S), Image.LANCZOS)
        mono_s = mono_from(fg_s)

        d = OUT
        os.makedirs(os.path.join(d, "drawable-nodpi"), exist_ok=True)
        bg_s.convert("RGB").save(os.path.join(d, "drawable-nodpi", "ic_v%d_bg.png" % n), optimize=True)
        fg_s.save(os.path.join(d, "drawable-nodpi", "ic_v%d_fg.png" % n), optimize=True)
        mono_s.save(os.path.join(d, "drawable-nodpi", "ic_v%d_mono.png" % n), optimize=True)

        full = Image.alpha_composite(bg_s, fg_s)
        for dens, px in DENS.items():
            dd = os.path.join(d, "mipmap-" + dens)
            os.makedirs(dd, exist_ok=True)
            sq = full.resize((px, px), Image.LANCZOS)
            sq.convert("RGB").save(os.path.join(dd, "ic_launcher_v%d.png" % n), optimize=True)
            # النسخة الدائرية
            r = full.resize((px * 4, px * 4), Image.LANCZOS)
            mask = Image.new("L", (px * 4, px * 4), 0)
            ImageDraw.Draw(mask).ellipse([0, 0, px * 4 - 1, px * 4 - 1], fill=255)
            rd = Image.new("RGBA", (px * 4, px * 4), (0, 0, 0, 0))
            rd.paste(r, (0, 0), mask)
            rd.resize((px, px), Image.LANCZOS).save(os.path.join(dd, "ic_launcher_v%d_round.png" % n), optimize=True)

        anydpi = os.path.join(d, "mipmap-anydpi-v26")
        os.makedirs(anydpi, exist_ok=True)
        xml = ('<?xml version="1.0" encoding="utf-8"?>\n'
               '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
               '    <background android:drawable="@drawable/ic_v%d_bg"/>\n'
               '    <foreground android:drawable="@drawable/ic_v%d_fg"/>\n'
               '    <monochrome android:drawable="@drawable/ic_v%d_mono"/>\n'
               '</adaptive-icon>\n') % (n, n, n)
        open(os.path.join(anydpi, "ic_launcher_v%d.xml" % n), "w", encoding="utf-8").write(xml)
        open(os.path.join(anydpi, "ic_launcher_v%d_round.xml" % n), "w", encoding="utf-8").write(xml)
        made.append((n, name, accent))
    print("ICONS=%d" % len(made))
    for n, name, accent in made:
        print("  v%d %s (%s)" % (n, name, accent))


if __name__ == "__main__":
    main()
