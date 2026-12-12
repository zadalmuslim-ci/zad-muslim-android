#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""book_cover_preview — معاينة أغلفة الكتب كصور، بنفس تصميم [BookCover.kt].

الأداة دي بترسم الغلاف ببايثون من نفس بيانات الكتاب (oi_books.json) وبنفس التوكنز في DesignSpec.kt،
بخط التطبيق نفسه (Readex Pro) — مش بديل عن التطبيق، لكنها الوسيلة الوحيدة لفحص الشكل بالبكسل
من غير SDK. أي تغيير في التصميم لازم يتغيّر هنا كمان، وإلا المعاينة بقت كدّابة.

الاستخدام:
    python3 tools/book_cover_preview.py                        # كتاب من كل علم، ١٤٨/٢٤٠/٤٨
    python3 tools/book_cover_preview.py --keys daud,usul --dp 148 --out /tmp/covers
    python3 tools/book_cover_preview.py --all --dp 148         # كل الكتب المشحونة
"""
import json, colorsys, os, re, math, sys
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "tools/cover_preview_out")
UI = os.path.join(ROOT, "app/src/main/assets/fonts/ReadexProVar.ttf")

ILM = {'tafsir': ('تفسير', 158), 'sunna': ('حديث', 26), 'fiqh': ('فقه', 222), 'aqida': ('عقيدة', 190),
       'sira': ('سيرة وتاريخ', 350), 'hist': ('سيرة وتاريخ', 350), 'lugha': ('لغة', 78),
       'soul': ('رقائق', 292), 'ibnqy': ('رقائق', 292), 'adab': ('أدب', 45), 'tajwid': ('تجويد', 168),
       'tibb': ('طب', 105), 'legacy': ('متن', 42)}
GOLD = 42

TONE_STEPS = 8
TONE_HUE_STEP = 3.0
TONE_S = [0.45, 0.46, 0.47, 0.48, 0.49, 0.50, 0.51, 0.52]
TONE_L = [0.945, 0.912, 0.879, 0.846, 0.813, 0.780, 0.747, 0.714]
ORNAMENTS = 8
TONE_ORDER = [0, 4, 1, 5, 2, 6, 3, 7]
ORNA_TOP0, ORNA_TOP1 = 0.062, 0.104
ORNA_BOT0, ORNA_BOT1 = 0.896, 0.938
_ART = {}


def hash_slot(key):
    """Java String.hashCode (نفس اللي في Kotlin)."""
    h = 0
    for ch in key:
        h = (31 * h + ord(ch)) & 0xFFFFFFFF
    if h >= 0x80000000:
        h -= 0x100000000
    return h & 0x7FFFFFFF


def prepare(books):
    """نفس منطق BookCoverArt.assign: خانة من هاش المفتاح مع أول خانة فاضية، جوه مجموعة الدرجة."""
    _ART.clear()
    slots = TONE_STEPS * ORNAMENTS
    groups = {}
    for b in books:
        groups.setdefault(ILM[b['cat']][1], []).append(b)
    for hue, group in groups.items():
        taken = {}
        for b in sorted(group, key=lambda x: x['key']):
            s = hash_slot(b['key']) % slots
            guard = 0
            while s in taken and guard < slots:
                s = (s + 1) % slots
                guard += 1
            taken[s] = b['key']
            _ART[b['key']] = (TONE_ORDER[s % len(TONE_ORDER)], (s // len(TONE_ORDER)) % ORNAMENTS)
    return _ART


def art_of(b):
    if not _ART:
        d = json.load(open(os.path.join(ROOT, 'app/src/main/assets/oi_books.json'), encoding='utf-8'))
        prepare([x for x in d['books'] if 'alias' not in x and not (x.get('hidden') in (True, 'true'))])
    return _ART.get(b['key'], (0, 0))


def hsl(h, s, l):
    r, g, b = colorsys.hls_to_rgb((h % 360) / 360.0, l, s)
    return tuple(int(round(v * 255)) for v in (r, g, b))


def over(fg, bg, a):
    return tuple(int(round(fg[i] * a + bg[i] * (1 - a))) for i in range(3))


def colors(ilm, dark, tone=0):
    t = max(0, min(TONE_STEPS - 1, tone))
    h = ILM[ilm][1] + TONE_HUE_STEP * (t - (TONE_STEPS - 1) / 2.0)
    if dark:
        ds = [0.16, 0.17, 0.18, 0.19, 0.20, 0.21, 0.22, 0.23]
        dl = [0.205, 0.190, 0.175, 0.160, 0.145, 0.130, 0.115, 0.100]
        return hsl(h, ds[t], dl[t]), hsl(h, 0.12, 0.95), hsl(h, 0.45, 0.52 + 0.01 * t), hsl(GOLD, 0.55, 0.66)
    return hsl(h, TONE_S[t], TONE_L[t]), hsl(h, 0.62, 0.11), hsl(h, 0.60, 0.26 + 0.02 * t), hsl(GOLD, 0.68, 0.42)


def name_or_empty(raw):
    s = raw.strip().lstrip(':').strip().strip('،؛ ')
    for sep in (' — ', ' · ', '؛', '،'):
        i = s.find(sep)
        if i > 0:
            s = s[:i].strip()
    m = re.match(r'^(\S+ بن \S+)', s)
    if m and len(s.split()) > 5:
        s = m.group(1)
    if s in ('مؤلف الكتاب', 'المؤلف') or len(s) < 3 or len(s) > 40 or len(s.split()) > 5:
        return ''
    return s


def author_from_lic(lic):
    head = lic.split(' والنص')[0].split('، والنص')[0]
    tag = head.find('المؤلف:')
    if tag >= 0:
        head = head[tag + len('المؤلف:'):]
    else:
        i = head.rfind(' - ')
        if i >= 0:
            head = head[i + 3:]
    return name_or_empty(re.sub(r'\(ت[^)]*\)', '', head))


def author_from_note(note):
    m = re.match(r'^\(ت[^)]*\)\s*(.+)$', note)
    if m:
        return name_or_empty(m.group(1))
    m = re.match(r'^(.*?)\(ت[^)]*\)', note)
    if not m or not m.group(1).strip():
        return ''
    return name_or_empty(m.group(1).strip().rsplit(' — ', 1)[-1])


TITLE_PREFIXES = ('سنن الإمام ', 'موطأ الإمام ', 'سنن ', 'موطأ ')


def strip_title_prefix(s):
    p = next((x for x in TITLE_PREFIXES if s.startswith(x)), None)
    if p is None:
        return None
    t = s[len(p):].strip()
    for sep in (' · ', ' — ', 'برواية', '،', '؛', '(', ':'):
        i = t.find(sep)
        if i > 0:
            t = t[:i].strip()
    return t


def author_from_title(b):
    n = strip_title_prefix(b.get('note', '') or '')
    if n and ' بن ' not in n and 3 <= len(n) <= 40:
        return n
    n = strip_title_prefix(b.get('name', '') or '')
    return n if n and 3 <= len(n) <= 40 else ''


def author_of(b):
    # نفس منطق BookCoverArt.authorOf بالحرف: الرخصة، وبعدها الهامش، وبعدها العنوان.
    return author_from_lic(b.get('lic', '')) or author_from_note(b.get('note', '') or '') or author_from_title(b)


def years_of(b):
    for s in (b.get('note', ''), b.get('lic', '')):
        m = re.search(r'\(ت\s*([0-9٠-٩][^)]*)\)', s)
        if m:
            t = m.group(1).strip().replace(' هـ', 'هـ')
            return 'توفي ' + ''.join('٠١٢٣٤٥٦٧٨٩'[int(c)] if c.isdigit() else c for c in t)
    return ''


def _orna(d, W, H, spw, inset, orna, paint, px):
    x0, x1 = inset, W - spw - inset * 0.6
    if x1 <= x0:
        return
    step = (x1 - x0) / 9.0
    for (ya, yb) in ((H * ORNA_TOP0, H * ORNA_TOP1), (H * ORNA_BOT0, H * ORNA_BOT1)):
        cy = (ya + yb) / 2.0
        q = (yb - ya) * 0.45
        k = orna % ORNAMENTS
        if k == 0:
            x = x0
            while x <= x1:
                d.line([x, ya, x, yb], fill=paint, width=px); x += step
        elif k == 1:
            pts = [(x, ya if (int((x - x0) / step) % 2 == 0) else yb) for x in [x0 + i * step for i in range(12)] if x <= x1]
            d.line(pts, fill=paint, width=px)
        elif k == 2:
            x = x0
            while x <= x1:
                d.ellipse([x - px * 1.6, cy - px * 1.6, x + px * 1.6, cy + px * 1.6], fill=paint); x += step
        elif k == 3:
            x = x0
            while x <= x1:
                d.polygon([(x, cy - q), (x + q, cy), (x, cy + q), (x - q, cy)], outline=paint, width=px); x += step * 1.2
        elif k == 4:
            d.line([x0, yb, x1, ya], fill=paint, width=px)
            d.line([x0, ya, x1, yb], fill=paint, width=px)
        elif k == 5:
            x = x0
            while x <= x1:
                d.line([x, ya, x + step * 0.5, yb], fill=paint, width=px)
                d.line([x + step * 0.5, ya, x, yb], fill=paint, width=px); x += step
        elif k == 6:
            d.rectangle([x0, ya, x1, yb], outline=paint, width=px)
            d.rectangle([x0 + step * 0.3, ya + q * 0.4, x1 - step * 0.3, yb - q * 0.4], outline=paint, width=px)
        else:
            x = x0
            while x <= x1:
                d.line([x, cy, x + step * 0.35, ya, x + step * 0.7, cy], fill=paint, width=px)
                d.line([x, cy, x + step * 0.35, yb, x + step * 0.7, cy], fill=paint, width=px); x += step * 0.9


def wrap(dr, text, font, maxw, maxlines):
    words = text.split()
    lines, cur = [], ''
    for w in words:
        t = (cur + ' ' + w).strip()
        if dr.textlength(t, font=font) <= maxw or not cur:
            cur = t
        else:
            lines.append(cur)
            cur = w
            if len(lines) == maxlines:
                break
    if cur and len(lines) < maxlines:
        lines.append(cur)
    if len(lines) == maxlines and ' '.join(lines) != text:
        last = lines[-1]
        while last and dr.textlength(last + '…', font=font) > maxw:
            last = last[:-1]
        lines[-1] = last + '…'
    return lines


def cover(b, W, dark=False, big=False):
    H = int(round(W / 0.66))
    compact = W <= 72
    ilm = b['cat']
    tone, orna = art_of(b)
    bg, ink, spine, gold = colors(ilm, dark, tone)
    im = Image.new('RGB', (W, H), bg)
    d = ImageDraw.Draw(im, 'RGBA')
    s = W / 148.0
    spw = W * 0.075
    d.rectangle([W - spw, 0, W, H], fill=spine)
    d.line([W - spw, 0, W - spw, H], fill=over(gold, bg, 0.55), width=max(1, int(s)))
    f1 = int(W * 0.055)
    f2 = int(W * 0.078)
    d.rectangle([f1, f1, W - f1 - 1, H - f1], outline=over(gold, bg, 0.85), width=max(1, int(s)))
    d.rectangle([f2, f2, W - f2 - 1, H - f2], outline=over(gold, bg, 0.45), width=max(1, int(s)))
    r = max(2, int(W * 0.045))
    for (cx, cy, sx, sy) in ((f1 + r, f1 + r, 1, 1), (W - f1 - 1 - r, f1 + r, -1, 1),
                             (f1 + r, H - f1 - 1 - r, 1, -1), (W - f1 - 1 - r, H - f1 - 1 - r, -1, -1)):
        box = [cx - r, cy - r, cx + r, cy + r]
        start = 180 if (sx > 0 and sy > 0) else (270 if (sx < 0 and sy > 0) else (90 if sx > 0 else 0))
        d.arc(box, start, start + 90, fill=over(gold, bg, 0.8), width=max(1, int(s)))
    _orna(d, W, H, spw, f2, orna, over(gold, bg, 0.95), max(1, int(s)))
    mr = int(W * 0.10)
    cxm = (W - spw) / 2
    cym = H * 0.60
    if compact:
        word = b['name'].split()[0]
        fs = max(9, int(round(W * 0.20)))
        f_c = ImageFont.truetype(UI, fs)
        while d.textlength(word, font=f_c) > (W - 2 * int(W * 0.13)) and fs > 8:
            fs -= 1
            f_c = ImageFont.truetype(UI, fs)
        wd = d.textlength(word, font=f_c)
        d.text(((W - spw - wd) / 2, H * 0.40), word, font=f_c, fill=ink, direction='rtl')
        return im
    ps = W * 0.10
    pe = W * (0.10 + 0.075)
    tw = W - ps - pe
    f_t = ImageFont.truetype(UI, max(11, int(round((20 if big else 17) * s))))
    f_a = ImageFont.truetype(UI, max(9, int(round(12 * s))))
    f_y = ImageFont.truetype(UI, max(8, int(round(11 * s))))
    cap_line = int(round(17 * s))
    lines = wrap(d, b['name'], f_t, tw, 4)
    tl = int(round((25 if big else 23) * s))
    y = H * 0.13
    for ln in lines:
        wd = d.textlength(ln, font=f_t)
        d.text((W - pe - wd, y), ln, font=f_t, fill=ink, direction='rtl')
        y += tl
    y += int(6 * s)
    d.rectangle([W - pe - tw, y, W - pe, y + max(1, int(1.5 * s))], fill=over(gold, bg, 0.9))
    y += int(9 * s)
    a = author_of(b)
    if a:
        # نفس TextOverflow.Ellipsis في التطبيق: سطر واحد، ولو أعرض من الصندوق بيتقصّر بـ«…».
        if d.textlength(a, font=f_a) > tw:
            while a and d.textlength(a + '…', font=f_a) > tw:
                a = a[:-1].rstrip()
            a = a + '…'
        if a:
            wd = d.textlength(a, font=f_a)
            d.text((W - pe - wd, y), a, font=f_a, fill=ink, direction='rtl')
        y += cap_line
    chip_label = ILM[ilm][0]
    f_ch = ImageFont.truetype(UI, max(8, int(round(11 * s))))
    ch_h = max(9, int(round(18 * s)))
    ch_w = int(d.textlength(chip_label, font=f_ch)) + int(22 * s)
    ch_x = cxm - ch_w / 2
    ch_y = max(y + int(10 * s), cym - ch_h / 2)
    if ch_y + ch_h < H - f2 - int(34 * s):
        d.rounded_rectangle([ch_x, ch_y, ch_x + ch_w, ch_y + ch_h], radius=ch_h / 2, fill=hsl(ILM[ilm][1], 0.60, 0.28))
        lw = d.textlength(chip_label, font=f_ch)
        d.text((ch_x + (ch_w - lw) / 2, ch_y + (ch_h - int(14 * s)) / 2), chip_label, font=f_ch,
               fill=(255, 255, 255), direction='rtl')
    yy = years_of(b)
    if yy:
        wd = d.textlength(yy, font=f_y)
        d.text((W - pe - wd, H - f2 - int(30 * s)), yy, font=f_y, fill=over(ink, bg, 0.85), direction='rtl')
    return im


def _parse():
    import argparse
    p = argparse.ArgumentParser(description="معاينة أغلفة الكتب من بيانات الفهرس.")
    p.add_argument("--out", default=os.path.join(ROOT, "tools/cover_preview_out"))
    p.add_argument("--dp", default="148,240,48")
    p.add_argument("--keys", default="")
    p.add_argument("--all", action="store_true")
    return p.parse_args()


def main():
    global OUT
    a = _parse()
    OUT = a.out
    d = json.load(open(os.path.join(ROOT, "app/src/main/assets/oi_books.json"), encoding='utf-8'))
    books = [b for b in d['books'] if 'alias' not in b and not (b.get('hidden') in (True, 'true'))]
    books.sort(key=lambda b: b['key'])
    prepare(books)
    os.makedirs(OUT, exist_ok=True)
    if a.keys:
        want = [k.strip() for k in a.keys.split(',') if k.strip()]
        picks = [next((b for b in books if b['key'] == k), None) for k in want]
        missing = [k for k, b in zip(want, picks) if b is None]
        if missing:
            raise SystemExit("مش في الفهرس المشحون: " + ", ".join(missing))
    elif a.all:
        picks = books
    else:
        picks, seen = [], set()
        for b in books:
            if b['cat'] not in seen:
                seen.add(b['cat'])
                picks.append(b)
    dps = [int(x) for x in a.dp.split(',') if x.strip()]
    for b in picks:
        for dp in dps:
            cover(b, dp, big=(dp >= 240)).save(os.path.join(OUT, '%s_%s_%d.png' % (b['cat'], b['key'], dp)))
    print('rendered %d books x %d sizes -> %s' % (len(picks), len(dps), OUT))


if __name__ == '__main__':
    main()
