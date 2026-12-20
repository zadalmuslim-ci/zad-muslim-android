# -*- coding: utf-8 -*-
"""يولّد أيقونات الأقسام الناقصة بنفس نظام الـ١١ الموجودة (بلاطة متدرّجة + نقش أبيض).
كل أيقونة بتترسم من أشكال هندسية، فمفيش صورة مكتوبة بالإيد ولا ملف ثنائي في الپاتش."""
import math
import os
from PIL import Image, ImageDraw

S = 160
R = 34
INSET = 8
W = 7          # سماكة النقش — نفس وزن الـ١١
WHITE = (255, 255, 255, 255)

# عائلات اللون (فاتح → غامق) — نفس عائلات الـ١١ الموجودة
PAL = {
    'green':  ((126, 196, 168), (18, 110, 78)),
    'teal':   ((120, 196, 198), (16, 96, 104)),
    'blue':   ((122, 174, 214), (24, 74, 132)),
    'indigo': ((146, 150, 206), (52, 50, 116)),
    'amber':  ((226, 190, 120), (150, 100, 24)),
    'orange': ((232, 168, 128), (158, 74, 34)),
    'rose':   ((216, 148, 176), (126, 36, 82)),
    'brown':  ((186, 164, 140), (92, 70, 48)),
    'slate':  ((150, 156, 166), (54, 60, 70)),
}


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def tile(col):
    lo, hi = PAL[col]
    im = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for y in range(INSET, S - INSET):
        t = (y - INSET) / float(S - 2 * INSET)
        d.line([(INSET, y), (S - INSET, y)], fill=mix(lo, hi, t ** 0.9) + (255,))
    gloss = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    gd = ImageDraw.Draw(gloss)
    for y in range(INSET, INSET + 46):
        t = (y - INSET) / 46.0
        gd.line([(INSET, y), (S - INSET, y)], fill=(255, 255, 255, int(46 * (1 - t))))
    im = Image.alpha_composite(im, gloss)
    mask = Image.new('L', (S, S), 0)
    ImageDraw.Draw(mask).rounded_rectangle([INSET, INSET, S - INSET - 1, S - INSET - 1], radius=R, fill=255)
    out = Image.new('RGBA', (S, S), (0, 0, 0, 0))
    out.paste(im, (0, 0), mask)
    return out


def cap(d, p, r=None):
    r = W / 2.0 if r is None else r
    d.ellipse([p[0] - r, p[1] - r, p[0] + r, p[1] + r], fill=WHITE)


def pl(d, pts, w=W):
    d.line([tuple(p) for p in pts], fill=WHITE, width=w, joint='curve')
    cap(d, pts[0], w / 2.0)
    cap(d, pts[-1], w / 2.0)


def ring(d, cx, cy, r, w=W):
    d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=WHITE, width=w)


def dot(d, cx, cy, r):
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=WHITE)


def box(d, x0, y0, x1, y1, r=6, w=W):
    d.rounded_rectangle([x0, y0, x1, y1], radius=r, outline=WHITE, width=w)


def arc(d, cx, cy, r, a0, a1, w=W):
    d.arc([cx - r, cy - r, cx + r, cy + r], a0, a1, fill=WHITE, width=w)


# ---------- النقوش ----------
def g_stories(d):
    pl(d, [(46, 62), (76, 54), (76, 112), (46, 118)], 6)
    pl(d, [(114, 62), (84, 54), (84, 112), (114, 118)], 6)
    pl(d, [(80, 44), (86, 50), (80, 56), (74, 50), (80, 44)], 4)


def g_storyTimeline(d):
    pl(d, [(42, 84), (118, 84)], 6)
    for x in (56, 80, 104):
        dot(d, x, 84, 9)
    pl(d, [(104, 84), (104, 58)], 6)
    pl(d, [(104, 58), (122, 64), (104, 70)], 5)


def g_topics(d):
    for (x, y) in ((46, 46), (88, 46), (46, 88), (88, 88)):
        box(d, x, y, x + 26, y + 26, 7, 6)


def g_surahmap(d):
    box(d, 44, 44, 100, 118, 8, 6)
    pl(d, [(104, 62), (104, 96), (94, 106)], 6)
    ring(d, 72, 78, 13, 6)
    dot(d, 72, 78, 5)
    pl(d, [(72, 91), (72, 104)], 6)


def g_places(d):
    pl(d, [(80, 116), (58, 84), (58, 70)], 6)
    pl(d, [(80, 116), (102, 84), (102, 70)], 6)
    ring(d, 80, 62, 18, 6)
    dot(d, 80, 62, 6)


def g_placeDetail(d):
    pl(d, [(80, 108), (64, 84), (64, 74)], 6)
    pl(d, [(80, 108), (96, 84), (96, 74)], 6)
    ring(d, 80, 66, 14, 6)
    dot(d, 80, 66, 5)
    ring(d, 80, 66, 24, 4)


def g_whereAmI(d):
    ring(d, 80, 80, 22, 6)
    for (a, b) in (((80, 44), (80, 56)), ((80, 104), (80, 116)), ((44, 80), (56, 80)), ((104, 80), (116, 80))):
        pl(d, [a, b], 6)
    dot(d, 80, 80, 7)


def g_masjid(d):
    arc(d, 80, 84, 26, 180, 360, 6)
    pl(d, [(54, 84), (54, 112)], 6)
    pl(d, [(106, 84), (106, 112)], 6)
    pl(d, [(44, 112), (116, 112)], 6)
    pl(d, [(80, 50), (80, 58)], 6)


def g_hajj(d):
    box(d, 54, 52, 106, 114, 6, 6)
    pl(d, [(54, 74), (106, 74)], 6)
    pl(d, [(80, 92), (80, 106)], 5)


def g_hifz(d):
    box(d, 46, 46, 100, 114, 7, 6)
    pl(d, [(58, 62), (88, 62)], 5)
    pl(d, [(58, 76), (88, 76)], 5)
    pl(d, [(104, 56), (118, 56), (118, 96), (111, 90), (104, 96), (104, 56)], 5)


def g_talqeen(d):
    box(d, 42, 52, 96, 96, 10, 6)
    pl(d, [(58, 108), (58, 96)], 6)
    arc(d, 108, 74, 12, -60, 60, 5)
    arc(d, 108, 74, 22, -60, 60, 5)


def g_takhrij(d):
    ring(d, 64, 80, 17, 6)
    ring(d, 96, 80, 17, 6)
    pl(d, [(64, 63), (64, 55)], 6)
    pl(d, [(96, 97), (96, 105)], 6)


def g_gharib(d):
    box(d, 44, 48, 98, 114, 7, 6)
    pl(d, [(56, 66), (86, 66)], 5)
    pl(d, [(56, 80), (76, 80)], 5)
    pl(d, [(112, 58), (112, 86)], 5)
    pl(d, [(100, 66), (124, 66)], 5)
    pl(d, [(103, 59), (121, 79)], 4)
    pl(d, [(121, 59), (103, 79)], 4)


def g_tafsirList(d):
    for y in (58, 80, 102):
        pl(d, [(52, y), (60, y)], 5)
        pl(d, [(68, y), (112, y)], 6)


def g_tafsirCompare(d):
    box(d, 42, 50, 74, 112, 6, 5)
    box(d, 86, 50, 118, 112, 6, 5)
    pl(d, [(80, 46), (80, 116)], 4)


def g_tafsirMokhtasar(d):
    box(d, 46, 50, 114, 112, 7, 6)
    pl(d, [(58, 68), (102, 68)], 5)
    pl(d, [(58, 82), (86, 82)], 5)


def g_tafsirMuyassar(d):
    pl(d, [(44, 60), (78, 52), (78, 110), (44, 116)], 6)
    pl(d, [(116, 60), (82, 52), (82, 110), (116, 116)], 6)


def g_hadithBooks(d):
    for i, y in enumerate((54, 76, 98)):
        box(d, 48 + i * 4, y, 112 - i * 4, y + 16, 4, 5)


def g_deeds(d):
    for y in (58, 80, 102):
        box(d, 46, y - 8, 62, y + 8, 4, 5)
        pl(d, [(70, y), (114, y)], 6)


def g_prayerWeek(d):
    box(d, 44, 54, 116, 112, 8, 6)
    pl(d, [(44, 72), (116, 72)], 5)
    pl(d, [(62, 44), (62, 60)], 5)
    pl(d, [(98, 44), (98, 60)], 5)
    for i in range(7):
        dot(d, 56 + i * 9, 90, 3)


def g_clock(d):
    ring(d, 80, 80, 30, 6)
    pl(d, [(80, 80), (80, 60)], 6)
    pl(d, [(80, 80), (94, 88)], 6)


def g_clockdate(d):
    ring(d, 72, 74, 26, 6)
    pl(d, [(72, 74), (72, 58)], 5)
    pl(d, [(72, 74), (84, 80)], 5)
    box(d, 92, 92, 122, 120, 5, 5)
    pl(d, [(92, 102), (122, 102)], 4)


def g_numbersVault(d):
    arc(d, 80, 68, 18, 180, 360, 6)
    pl(d, [(62, 68), (62, 78)], 6)
    pl(d, [(98, 68), (98, 78)], 6)
    box(d, 52, 78, 108, 116, 8, 6)
    dot(d, 80, 94, 6)


def g_ruler(d):
    pl(d, [(48, 110), (110, 48)], 7)
    for t in (0.25, 0.5, 0.75):
        x = 48 + (110 - 48) * t
        y = 110 - (110 - 48) * t
        pl(d, [(x, y), (x + 9, y - 9)], 4)


def g_bigclear(d):
    pl(d, [(60, 108), (80, 52), (100, 108)], 7)
    pl(d, [(68, 88), (92, 88)], 6)


def g_blindReader(d):
    pl(d, [(46, 80), (64, 62), (96, 62), (114, 80), (96, 98), (64, 98), (46, 80)], 5)
    dot(d, 80, 80, 8)
    arc(d, 80, 80, 26, -50, 50, 4)
    arc(d, 80, 80, 34, -45, 45, 4)


def g_recovery(d):
    arc(d, 80, 80, 26, 40, 320, 6)
    pl(d, [(80, 46), (96, 56), (80, 66)], 6)


def g_repair(d):
    ring(d, 96, 64, 16, 6)
    pl(d, [(84, 76), (56, 108)], 8)
    pl(d, [(52, 104), (60, 112)], 6)


def g_autostart(d):
    arc(d, 80, 84, 26, 300, 240, 6)
    pl(d, [(80, 44), (80, 76)], 7)


def g_situation(d):
    ring(d, 80, 80, 30, 6)
    pl(d, [(80, 56), (90, 80), (80, 104), (70, 80), (80, 56)], 5)


def g_skinPreviews(d):
    for (x, y) in ((50, 54), (78, 54), (64, 82)):
        box(d, x, y, x + 30, y + 30, 8, 5)


def g_shareApp(d):
    dot(d, 96, 52, 9)
    dot(d, 96, 108, 9)
    dot(d, 60, 80, 9)
    pl(d, [(60, 80), (96, 52)], 4)
    pl(d, [(60, 80), (96, 108)], 4)


def g_guides(d):
    pl(d, [(80, 46), (80, 116)], 7)
    pl(d, [(58, 60), (102, 60)], 6)
    pl(d, [(102, 60), (112, 68), (102, 76)], 5)
    pl(d, [(58, 96), (94, 96)], 6)


def g_unifiedSearch(d):
    box(d, 44, 52, 92, 108, 7, 5)
    ring(d, 96, 88, 18, 6)
    pl(d, [(108, 100), (120, 112)], 7)


def g_rootSearch(d):
    pl(d, [(80, 52), (80, 82)], 6)
    pl(d, [(80, 82), (60, 104)], 5)
    pl(d, [(80, 82), (100, 104)], 5)
    ring(d, 80, 52, 10, 5)
    ring(d, 96, 100, 16, 6)
    pl(d, [(108, 112), (118, 122)], 6)


def g_answer(d):
    box(d, 42, 52, 112, 96, 12, 6)
    pl(d, [(60, 96), (60, 112)], 6)
    pl(d, [(62, 76), (72, 86), (92, 64)], 6)


def g_askCalc(d):
    box(d, 52, 46, 108, 116, 8, 6)
    pl(d, [(64, 62), (96, 62)], 5)
    for y in (80, 96, 108):
        for x in (66, 80, 94):
            dot(d, x, y, 4)


def g_ayahNow(d):
    ring(d, 80, 80, 26, 6)
    dot(d, 80, 80, 7)
    for (x, y) in ((80, 44), (80, 116), (44, 80), (116, 80)):
        dot(d, x, y, 5)


def g_ayahComplete(d):
    ring(d, 74, 80, 24, 6)
    dot(d, 74, 80, 6)
    pl(d, [(96, 96), (106, 106), (124, 82)], 7)


def g_ayahframe(d):
    box(d, 44, 44, 116, 116, 8, 6)
    box(d, 56, 56, 104, 104, 6, 4)
    dot(d, 80, 80, 6)


def g_adhkarHisn(d):
    ring(d, 80, 76, 24, 5)
    for a in range(0, 360, 36):
        x = 80 + 24 * math.cos(math.radians(a))
        y = 76 + 24 * math.sin(math.radians(a))
        dot(d, x, y, 5)
    pl(d, [(80, 100), (80, 112)], 5)
    dot(d, 80, 118, 6)


def g_aboutApp(d):
    ring(d, 80, 80, 30, 6)
    dot(d, 80, 62, 5)
    pl(d, [(80, 74), (80, 100)], 7)


GLYPHS = {
    'stories': ('amber', g_stories), 'storyTimeline': ('amber', g_storyTimeline),
    'topics': ('indigo', g_topics), 'surahmap': ('green', g_surahmap),
    'places': ('blue', g_places), 'placeDetail': ('blue', g_placeDetail), 'whereAmI': ('blue', g_whereAmI),
    'masjid': ('teal', g_masjid), 'hajj': ('teal', g_hajj), 'hifz': ('green', g_hifz),
    'talqeen': ('green', g_talqeen), 'takhrij': ('indigo', g_takhrij), 'gharib': ('indigo', g_gharib),
    'tafsirList': ('indigo', g_tafsirList), 'tafsirCompare': ('indigo', g_tafsirCompare),
    'tafsirMokhtasar': ('indigo', g_tafsirMokhtasar), 'tafsirMuyassar': ('indigo', g_tafsirMuyassar),
    'hadithBooks': ('brown', g_hadithBooks), 'deeds': ('rose', g_deeds), 'prayerWeek': ('teal', g_prayerWeek),
    'clock': ('teal', g_clock), 'clockdate': ('teal', g_clockdate), 'numbersVault': ('slate', g_numbersVault),
    'ruler': ('blue', g_ruler), 'bigclear': ('slate', g_bigclear), 'blindReader': ('slate', g_blindReader),
    'recovery': ('orange', g_recovery), 'repair': ('orange', g_repair), 'autostart': ('orange', g_autostart),
    'situation': ('blue', g_situation), 'skinPreviews': ('rose', g_skinPreviews), 'shareApp': ('rose', g_shareApp),
    'guides': ('amber', g_guides), 'unifiedSearch': ('rose', g_unifiedSearch), 'rootSearch': ('rose', g_rootSearch),
    'answer': ('rose', g_answer), 'askCalc': ('slate', g_askCalc), 'ayahNow': ('green', g_ayahNow),
    'ayahComplete': ('green', g_ayahComplete), 'ayahframe': ('green', g_ayahframe),
    'adhkarHisn': ('rose', g_adhkarHisn), 'aboutApp': ('slate', g_aboutApp),
}


def make(name):
    col, fn = GLYPHS[name]
    im = tile(col)
    d = ImageDraw.Draw(im)
    fn(d)
    return im


def main():
    import sys
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(
        os.path.dirname(os.path.abspath(__file__)), '..', 'app/src/main/res/drawable')
    for name in GLYPHS:
        make(name).save(os.path.join(out, 'sec_%s.png' % name.lower()))
    print('wrote %d icons' % len(GLYPHS))


if __name__ == '__main__':
    main()
