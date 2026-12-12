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
# قوس الصبغة لكل علم: بيتقاس بعدد كتبه على ٣٦٠ درجة (١ كتاب ≈ ٢٫٩°)، فالهيستوجرام مسطّح.
ARC = {'sunna': (339.6, 92.9), 'lugha': (72.5, 5.8), 'tibb': (78.2, 14.5), 'tafsir': (92.8, 29.0),
       'aqida': (121.8, 5.8), 'fiqh': (127.5, 40.6), 'soul': (168.2, 31.9), 'ibnqy': (200.1, 116.1),
       'sira': (316.1, 17.4), 'hist': (333.5, 5.8), 'adab': (72.5, 5.8), 'tajwid': (92.8, 29.0),
       'legacy': (339.6, 92.9)}

TONE_STEPS = 12
TONE_HUE_STEP = 3.0
TONE_S = [0.420, 0.433, 0.446, 0.459, 0.472, 0.485, 0.498, 0.511, 0.524, 0.537, 0.550, 0.563]
TONE_L = [0.975, 0.950, 0.925, 0.900, 0.875, 0.850, 0.825, 0.800, 0.775, 0.750, 0.725, 0.700]
ORNAMENTS = 10
TONE_ORDER = [0, 6, 1, 7, 2, 8, 3, 9, 4, 10, 5, 11]
TONE_DARK_S = [0.12, 0.1545, 0.1891, 0.2236, 0.2582, 0.2927, 0.3273, 0.3618, 0.3964, 0.4309, 0.4655, 0.5]
TONE_DARK_L = [0.32, 0.2991, 0.2782, 0.2573, 0.2364, 0.2155, 0.1945, 0.1736, 0.1527, 0.1318, 0.1109, 0.09]
BAND_DARK_L = [0.46, 0.4233, 0.3867, 0.35, 0.3133, 0.2767, 0.24, 0.2033, 0.1667, 0.13]
BAND_DARK_S = [0.300] * 10
ORNA_TOP0, ORNA_TOP1 = 0.062, 0.150
ORNA_BOT0, ORNA_BOT1 = 0.888, 0.952
_ART = {}


def hash_slot(key):
    """Java String.hashCode (نفس اللي في Kotlin)."""
    h = 0
    for ch in key:
        h = (31 * h + ord(ch)) & 0xFFFFFFFF
    if h >= 0x80000000:
        h -= 0x100000000
    return h & 0x7FFFFFFF


# نفس استثناءات DesignTokens.COVER_ORNA_FIX (مفتاح الكتاب ← زخرفة).
ORNA_FIX = {'oja': 0, 'x037': 6}
_LABEL = {}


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
            _ART[b['key']] = (TONE_ORDER[s % len(TONE_ORDER)], ORNA_FIX.get(b['key'], (s // len(TONE_ORDER)) % ORNAMENTS))
    # لافتة الحجم الصغير: أول كلمة، ولو مشتركة بنزوّد كلمة لحد ما تبقى فريدة (نفس labelsByWords في الكوتلن).
    _LABEL.clear()
    words = {b['key']: b['name'].split() for b in books}
    counts = {}
    for n in range(1, 6):
        c = {}
        for w in words.values():
            k = ' '.join(w[:n])
            c[k] = c.get(k, 0) + 1
        counts[n] = c
    for k, w in words.items():
        if not w:
            _LABEL[k] = ''
            continue
        n = 1
        while n < len(w) and counts[n].get(' '.join(w[:n]), 0) > 1:
            n += 1
        _LABEL[k] = ' '.join(w[:n])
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


def _lum(c):
    def f(x):
        x = x / 255.0
        return x / 12.92 if x <= 0.03928 else ((x + 0.055) / 1.055) ** 2.4
    return 0.2126 * f(c[0]) + 0.7152 * f(c[1]) + 0.0722 * f(c[2])


def contrast(a, b):
    la, lb = _lum(a), _lum(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


INK_MIN = 4.5


def ink_on(page, h, s, l, dark):
    """حبر بيتعدّل لحد ما يعدّي حد التباين: قاعدة واحدة، صفر أغلفة بتتغيّر."""
    step = -0.02 if not dark else 0.02
    cur = l
    for _ in range(60):
        cand = hsl(h, s, max(0.0, min(1.0, cur)))
        if contrast(cand, page) >= INK_MIN:
            return cand
        cur += step
    return hsl(h, s, 0.0 if not dark else 1.0)


def colors(ilm, dark, tone=0, orna=0):
    t = max(0, min(TONE_STEPS - 1, tone))
    a0, aw = ARC.get(ilm, (ILM[ilm][1], 30.0))
    slot = ((t * ORNAMENTS + orna) * 37) % (TONE_STEPS * ORNAMENTS)
    h = a0 + (slot + 0.5) / float(TONE_STEPS * ORNAMENTS) * aw
    if dark:
        ds, dl = TONE_DARK_S, TONE_DARK_L
        page = hsl(h, ds[t], dl[t])
        return page, ink_on(page, h, 0.12, 0.95, True), hsl(h, 0.45, 0.52 + 0.01 * t), hsl(GOLD, 0.55, 0.66)
    page = hsl(h, TONE_S[t], TONE_L[t])
    return page, ink_on(page, h, 0.62, 0.11, False), hsl(h, 0.60, 0.26 + 0.02 * t), hsl(GOLD, 0.68, 0.42)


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



def _blit_center(im, text, font, x0, x1, y, fill):
    """يرسم نص عربي في منتصف [x0,x1] بمقاسه الحقيقي (bbox) مش بتقدير advance."""
    pad = int(font.size * 1.5)
    cw = int(max(1, x1 - x0)) + 2 * pad
    tmp = Image.new('RGBA', (cw, int(font.size * 2.6)), (0, 0, 0, 0))
    td = ImageDraw.Draw(tmp)
    td.text((pad, 0), text, font=font, fill=fill, direction='rtl')
    bb = tmp.getbbox()
    if not bb:
        return
    w = bb[2] - bb[0]
    if w > (x1 - x0):
        return
    x = int(round(x0 + ((x1 - x0) - w) / 2.0)) - bb[0]
    im.alpha_composite(tmp, (x, int(round(y))))


def _text_w(text, font):
    tmp = Image.new('RGBA', (int(font.size * max(4, len(text))), int(font.size * 2.2)), (0, 0, 0, 0))
    ImageDraw.Draw(tmp).text((0, 0), text, font=font, fill=(255, 255, 255, 255), direction='rtl')
    bb = tmp.getbbox()
    return (bb[2] - bb[0]) if bb else 0


def _orna(d, W, H, spw, inset, orna, paint, px, band=None):
    x0, x1 = inset, W - spw - inset * 0.6
    if x1 <= x0:
        return
    step = (x1 - x0) / 9.0
    for (ya, yb) in ((H * ORNA_TOP0, H * ORNA_TOP1), (H * ORNA_BOT0, H * ORNA_BOT1)):
        if band is not None:
            d.rectangle([0, ya, W - spw, yb], fill=band)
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
        elif k == 7:
            x = x0
            while x <= x1:
                d.line([x, cy, x + step * 0.35, ya, x + step * 0.7, cy], fill=paint, width=px)
                d.line([x, cy, x + step * 0.35, yb, x + step * 0.7, cy], fill=paint, width=px); x += step * 0.9
        elif k == 8:
            x = x0
            while x <= x1:
                r = (yb - ya) * 0.22
                d.ellipse([x - r, cy - r, x + r, cy + r], outline=paint, width=px); x += step * 1.1
        else:
            x = x0
            while x <= x1:
                r = (yb - ya) * 0.30
                for q in range(5):
                    a1 = math.pi * 2 * q / 5 - math.pi / 2
                    a2 = a1 + math.pi * 2 / 5
                    d.line([x + r * math.cos(a1), cy + r * math.sin(a1), x + r * math.cos(a2), cy + r * math.sin(a2)],
                           fill=paint, width=px)
                x += step * 1.3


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
    """غلاف كتاب: كعب بحزم، حافتان، طاقية رأس وذيل، عنوان/مؤلف/تصنيف بترتيب طباعي، وظل خفيف."""
    from PIL import ImageFilter
    H = int(round(W / 0.66))
    compact = W <= 72
    ilm = b['cat']
    tone, orna = art_of(b)
    bg, ink, spine, gold = colors(ilm, dark, tone, orna)
    hh = ARC.get(ilm, (ILM[ilm][1], 30.0))[0]
    bs, bl = (BAND_DARK_S, BAND_DARK_L) if dark else (TONE_S, TONE_L)
    bi = orna % len(bs)
    band = hsl(hh + (orna - (ORNAMENTS - 1) / 2.0) * 2.0, bs[bi], bl[bi])
    s = W / 148.0
    spw = W * 0.085                     # الكعب على اليمين (كتاب عربي)
    rad = int(round(W * 0.055))
    im = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(im, 'RGBA')

    # ظل خفيف تحت الغلاف
    sh = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(sh).rounded_rectangle(
        [int(W * 0.015), int(W * 0.03), W - int(W * 0.015), H - int(W * 0.008)],
        radius=rad, fill=(0, 0, 0, 46))
    im = Image.alpha_composite(im, sh.filter(ImageFilter.GaussianBlur(max(1, int(W * 0.022)))))
    d = ImageDraw.Draw(im, 'RGBA')

    # صفحة الكتاب: زوايا مستديرة يمين، حافة مستقيمة شمال
    d.rectangle([0, 0, W - spw, H], fill=bg)
    d.rounded_rectangle([0, 0, W - 1, H - 1], radius=rad, fill=bg)

    # حافة الأوراق على الشمال: خطوط رقيقة بتقول «أوراق»
    for k in range(3):
        x = int(round(W * 0.012)) + k
        d.line([(x, int(H * 0.03)), (x, H - int(H * 0.03))], fill=over((255, 255, 255), bg, 0.28), width=1)

    # الكعب: لون غامق + حزم ذهبية + حافة داخلية
    d.rectangle([W - spw, 0, W, H], fill=spine)
    d.line([(W - spw, 0), (W - spw, H)], fill=over((0, 0, 0), spine, 0.35), width=max(1, int(s)))
    d.line([(W - spw + 1, 0), (W - spw + 1, H)], fill=over(gold, spine, 0.55), width=max(1, int(round(s))))
    for fy in (0.20, 0.50, 0.80):
        y = int(H * fy)
        d.line([(W - spw + int(spw * 0.18), y), (W - int(spw * 0.18), y)],
               fill=over(gold, spine, 0.85), width=max(1, int(round(1.6 * s))))
        d.line([(W - spw + int(spw * 0.18), y + max(1, int(2 * s))), (W - int(spw * 0.18), y + max(1, int(2 * s)))],
               fill=over((0, 0, 0), spine, 0.35), width=1)

    # طاقية الرأس والذيل: شريط بلون الكعب
    caph = int(round(H * 0.026))
    d.rectangle([0, 0, W - spw, caph], fill=spine)
    d.rectangle([0, H - caph, W - spw, H], fill=spine)

    # إطار ذهبي رقيق داخل الصفحة
    f1 = int(round(W * 0.045))
    f2 = int(round(W * 0.062))
    d.rectangle([f1, f1, W - spw - f1, H - f1], outline=over(gold, bg, 0.62), width=1)

    # زخرفة الرأس والذيل (الشريط المصبوغ + النقش)
    _orna(d, W, H, spw, f2, orna, over(gold, bg, 0.95), max(1, int(s)), None if compact else band)

    cxm = (W - spw) / 2.0
    if compact:
        label = _LABEL.get(b['key']) or b['name'].split()[0]
        wparts = label.split()
        mx = max(2, int(round(W * 0.07)))
        x0, x1 = mx, W - spw - mx
        avail = x1 - x0
        top = ORNA_TOP1 * H + 1.5
        bot = ORNA_BOT0 * H - 1.5
        a = author_of(b) or 'مؤلف غير معروف'
        best = None
        for fs in range(max(8, int(round(W * 0.235))), 6, -1):
            f_t = ImageFont.truetype(UI, fs)
            lines = [wparts[0]] + ([' '.join(wparts[1:])] if len(wparts) > 1 else [])
            lh = fs * 1.22
            fa = max(8, int(round(fs * 0.62)))
            f_a = ImageFont.truetype(UI, fa)
            shows_a = _text_w(a, f_a) <= avail
            total = lh * len(lines) + (fa * 1.45 if shows_a else 0)
            if all(_text_w(x, f_t) <= avail for x in lines) and total <= (bot - top):
                best = (f_t, lines, lh, f_a, fa, shows_a, total)
                break
        if best is None:
            f_t = ImageFont.truetype(UI, 8)
            f_a = ImageFont.truetype(UI, 7)
            best = (f_t, [' '.join(wparts)], 9.8, f_a, 8, False, 9.8)
        f_t, lines, lh, f_a, fa, shows_a, total = best
        y = top + ((bot - top) - total) / 2.0
        for ln in lines:
            _blit_center(im, ln, f_t, x0, x1, y, ink)
            y += lh
        if shows_a:
            _blit_center(im, a, f_a, x0, x1, y + fa * 0.1, over(ink, bg, 0.78))
        return im

    # ---- ١٤٨dp: ترتيب طباعي واضح ----
    ps = int(round(W * 0.105))
    pe = int(round(W * 0.105)) + int(round(spw * 0.55))
    tw = W - ps - pe
    f_t = ImageFont.truetype(UI, max(11, int(round((22 if big else 20) * s))))
    try:
        f_t.set_variation_by_name('Bold')
    except Exception:
        pass
    f_a = ImageFont.truetype(UI, max(9, int(round(13 * s))))
    f_y = ImageFont.truetype(UI, max(8, int(round(10 * s))))
    lines = wrap(d, b['name'], f_t, tw, 4)
    tl = int(round(f_t.size * 1.32))
    y = H * 0.145
    for ln in lines:
        wd = d.textlength(ln, font=f_t)
        d.text((W - pe - wd, y), ln, font=f_t, fill=ink, direction='rtl')
        y += tl
    # خط ذهبي تحت العنوان
    y += int(round(4 * s))
    d.rectangle([W - pe - tw, y, W - pe, y + max(1, int(round(1.6 * s)))], fill=over(gold, bg, 0.9))
    y += int(round(9 * s))
    # المؤلف: سطر واحد، ولو مش موجود الاسم صريح
    a = author_of(b) or 'مؤلف غير معروف'
    if d.textlength(a, font=f_a) > tw:
        while a and d.textlength(a + '…', font=f_a) > tw:
            a = a[:-1].rstrip()
        a = a + '…'
    wd = d.textlength(a, font=f_a)
    d.text((W - pe - wd, y), a, font=f_a,
           fill=(over(ink, bg, 0.72) if not author_of(b) else over(ink, bg, 0.88)), direction='rtl')
    y += int(round(f_a.size * 1.5))
    # التصنيف: شيب صغير
    chip_label = ILM[ilm][0]
    f_ch = ImageFont.truetype(UI, max(8, int(round(9 * s))))
    ch_h = max(8, int(round(15 * s)))
    ch_w = int(d.textlength(chip_label, font=f_ch)) + int(18 * s)
    ch_y = max(y + int(8 * s), H * 0.80)
    if ch_y + ch_h < H * 0.872:
        d.rounded_rectangle([cxm - ch_w / 2, ch_y, cxm + ch_w / 2, ch_y + ch_h], radius=ch_h / 2, fill=hsl(ILM[ilm][1], 0.60, 0.28))
        lw = d.textlength(chip_label, font=f_ch)
        d.text((cxm - lw / 2, ch_y + (ch_h - f_ch.size * 1.25) / 2), chip_label, font=f_ch,
               fill=(255, 255, 255, 235), direction='rtl')
    # السنة: أصغر سطر، فوق شريط الذيل
    yy = years_of(b)
    if yy:
        wd = d.textlength(yy, font=f_y)
        d.text((W - pe - wd, H * 0.838, ), yy, font=f_y,
               fill=over(ink, bg, 0.8), direction='rtl')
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
