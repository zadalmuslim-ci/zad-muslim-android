#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""pngdiff — قراءة/كتابة PNG ومقارنة بكسل ببكسل بلا أي مكتبة خارجية.

المقارنة هي أساس G82: المرجع المحفوظ مقابل اللي Robolectric رسمه فعلًا.
مفيش هنا «تشابه كافٍ» — أي بكسل فوق العتبة = فرق. العتبة موجودة لضجيج الترميز
(نفس اللقطة بتتكتب PNG وتتقري بنفس القيم، بس GPU/AA على جهاز تاني بيزحزح ±1–2/255).

الاستعمال من بايثون:
    import pngdiff
    d = pngdiff.compare("golden/a.png", "render/a.png", tol=2)
    d["مختلف"] , d["نسبة"], d["أقصى_فرق"], d["مربع"]
"""
import struct
import zlib


def read_png(path):
    """(w, h, channels, pixels: bytearray) — يدعم 8-bit RGB/RGBA/Gray بلا interlace."""
    with open(path, "rb") as f:
        data = f.read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("مش PNG: " + path)
    pos, w, h, bitd, ctype, idat = 8, 0, 0, 0, 0, bytearray()
    while pos < len(data):
        ln = struct.unpack(">I", data[pos:pos + 4])[0]
        typ = data[pos + 4:pos + 8]
        body = data[pos + 8:pos + 8 + ln]
        if typ == b"IHDR":
            w, h, bitd, ctype, comp, filt, inter = struct.unpack(">IIBBBBB", body)
            if inter:
                raise ValueError("interlaced مش مدعوم")
            if bitd != 8:
                raise ValueError("bit depth %d مش مدعوم" % bitd)
        elif typ == b"IDAT":
            idat += body
        elif typ == b"IEND":
            break
        pos += 12 + ln
    ch = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}.get(ctype)
    if ch is None:
        raise ValueError("color type %d مش مدعوم" % ctype)
    raw = zlib.decompress(bytes(idat))
    stride = w * ch
    out = bytearray(stride * h)
    prev = bytearray(stride)
    p = 0
    for y in range(h):
        ft = raw[p]; p += 1
        line = bytearray(raw[p:p + stride]); p += stride
        if ft == 1:
            for i in range(ch, stride):
                line[i] = (line[i] + line[i - ch]) & 0xFF
        elif ft == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif ft == 3:
            for i in range(stride):
                a = line[i - ch] if i >= ch else 0
                line[i] = (line[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif ft == 4:
            for i in range(stride):
                a = line[i - ch] if i >= ch else 0
                b = prev[i]
                c = prev[i - ch] if i >= ch else 0
                pp = a + b - c
                pa, pb, pc = abs(pp - a), abs(pp - b), abs(pp - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        elif ft != 0:
            raise ValueError("filter %d مش معروف" % ft)
        out[y * stride:(y + 1) * stride] = line
        prev = line
    return w, h, ch, out


def write_png(path, w, h, ch, pixels):
    """يكتب PNG بلا فلترة — للمراجع المصنوعة في الاختبار وتصوير الفرق."""
    ctype = {1: 0, 2: 4, 3: 2, 4: 6}[ch]
    raw = bytearray()
    stride = w * ch
    for y in range(h):
        raw.append(0)
        raw += pixels[y * stride:(y + 1) * stride]

    def chunk(t, b):
        return struct.pack(">I", len(b)) + t + b + struct.pack(">I", zlib.crc32(t + b) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, ctype, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(bytes(raw), 6)) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)
    return path


def compare(a, b, tol=2):
    """مقارنة بكسل ببكسل. بيرجّع قاموس بالأرقام + مربع أول اختلاف."""
    wa, ha, ca, pa = read_png(a)
    wb, hb, cb, pb = read_png(b)
    if (wa, ha) != (wb, hb):
        return {"مختلف": wa * ha, "نسبة": 1.0, "أقصى_فرق": 255, "مربع": [0, 0, wa, ha],
                "السبب": "المقاس مختلف %dx%d مقابل %dx%d" % (wa, ha, wb, hb), "مقاس": (wa, ha)}
    diff = 0
    worst = 0
    x0 = y0 = 10 ** 9
    x1 = y1 = -1
    n = wa * ha
    for i in range(n):
        o = i * ca
        o2 = i * cb
        d = 0
        for k in range(min(ca, cb)):
            v = pa[o + k] - pb[o2 + k]
            if v < 0:
                v = -v
            if v > d:
                d = v
        if d > worst:
            worst = d
        if d > tol:
            diff += 1
            x, y = i % wa, i // wa
            if x < x0:
                x0 = x
            if y < y0:
                y0 = y
            if x > x1:
                x1 = x
            if y > y1:
                y1 = y
    return {"مختلف": diff, "نسبة": (diff / float(n)) if n else 0.0, "أقصى_فرق": worst,
            "مربع": [x0, y0, x1 + 1, y1 + 1] if diff else [0, 0, 0, 0], "مقاس": (wa, ha),
            "السبب": ""}


def diff_image(ref, ren, out, tol=2):
    """صورة فرق: الأبيض = متطابق، الأحمر = مختلف فوق العتبة. بتتحفظ جنب التقرير."""
    w, h, c, pa = read_png(ref)
    w2, h2, c2, pb = read_png(ren)
    if (w, h) != (w2, h2):
        return None
    px = bytearray(w * h * 3)
    for i in range(w * h):
        o, o2 = i * c, i * c2
        d = max(abs(pa[o + k] - pb[o2 + k]) for k in range(min(c, c2)))
        if d > tol:
            px[i * 3:i * 3 + 3] = bytes((255, 0, 0))
        else:
            px[i * 3:i * 3 + 3] = bytes((255, 255, 255))
    return write_png(out, w, h, 3, px)


if __name__ == "__main__":
    import sys
    if len(sys.argv) < 3:
        print(__doc__)
        sys.exit(2)
    r = compare(sys.argv[1], sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else 2)
    for k, v in r.items():
        print("%s = %s" % (k, v))
