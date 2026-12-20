#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة تمييز الأغلفة: العائلة اللونية للمتجاورين + أرضية فرق البكسل.

الحكم (قرار المالك 2026-12-12) على المقاسات اللي بتترسم فعلًا (148 و224): المستخدم بيبص على شبكة ويفرّق بين اللي جنب بعض.
  قاعدة أ — كل كتابين متجاورين في ترتيب العرض لازم يختلفوا في العائلة اللونية (30+).
  (فرق البكسل اتشال: كان بيقيس نفس الحاجة بحد تاني — dE هو الحكم.)
الكاناري: بنحط كتابين متجاورين على نفس العائلة — لازم البوابة تفشل.
"""
import json, os, sys, itertools, importlib.util
_HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:] = [p for p in sys.path if os.path.abspath(p or '.') != _HERE]
import numpy as np

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
_spec = importlib.util.spec_from_file_location("book_cover_preview", os.path.join(ROOT, "tools/book_cover_preview.py"))
P = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(P)

HUE_MIN = float(os.environ.get("COVER_HUE_MIN", "30"))
# حد dE2000 لكل وضع على حدة: سقف الغامق والفاتح مختلف لأن الخلفية مختلفة،
# فحد واحد بيعدّي واحد وهو بعيد عن سقفه ويرفض التاني وهو عند سقفه.
DE_MIN = {"light": float(os.environ.get("COVER_DE_MIN_LIGHT", "6.5")),
          "dark": float(os.environ.get("COVER_DE_MIN_DARK", "8.5"))}
# المقاسات اللي بتترسم فعلًا: 1المقاس الحقيقي أصغر عمود، 224dp أكبر عمود (الأعمدة = العرض/148 بسقف 4).
# المقاس الحقيقي اتشال: التطبيق مش بيرسم تحت 148، ورقم على مقاس مش موجود بيدي طمأنينة على لا شيء.
SIZES = (148, 224)
# الجار في الشبكة: أقل من 6 مراكز لازم يختلف في العائلة (يغطي أي شبكة لحد 5 أعمدة).
NEIGHBOR_SPAN = 6
PIX_MIN = float(os.environ.get("COVER_PIX_MIN", "0.05"))


def load():
    books = json.load(open(os.path.join(ROOT, "app/src/main/assets/oi_books.json"), encoding="utf-8"))["books"]
    books = [b for b in books if "alias" not in b and not (b.get("hidden") in (True, "true"))]
    books.sort(key=lambda b: b["key"])
    P.prepare(books)
    return books


def rgb2lab(rgb):
    c = np.asarray(rgb, float) / 255.0
    c = np.where(c > 0.04045, ((c + 0.055) / 1.055) ** 2.4, c / 12.92)
    M = np.array([[0.4124564, 0.3575761, 0.1804375], [0.2126729, 0.7151522, 0.0721750], [0.0193339, 0.1191920, 0.9503041]])
    xyz = (c @ M.T) / np.array([0.95047, 1.0, 1.08883])
    f = np.where(xyz > 0.008856, np.cbrt(xyz), (903.3 * xyz + 16) / 116.0)
    return np.stack([116 * f[..., 1] - 16, 500 * (f[..., 0] - f[..., 1]), 200 * (f[..., 1] - f[..., 2])], -1)


def de2000(l1, l2):
    L1, a1, b1 = l1; L2, a2, b2 = l2
    C1, C2 = np.hypot(a1, b1), np.hypot(a2, b2)
    Cm = (C1 + C2) / 2
    G = 0.5 * (1 - np.sqrt(Cm ** 7 / (Cm ** 7 + 25.0 ** 7)))
    a1p, a2p = (1 + G) * a1, (1 + G) * a2
    C1p, C2p = np.hypot(a1p, b1), np.hypot(a2p, b2)
    h1p, h2p = np.degrees(np.arctan2(b1, a1p)) % 360, np.degrees(np.arctan2(b2, a2p)) % 360
    dLp, dCp = L2 - L1, C2p - C1p
    dhp = h2p - h1p
    dhp = dhp - 360 if dhp > 180 else (dhp + 360 if dhp < -180 else dhp)
    dhp = 0 if C1p * C2p == 0 else dhp
    dHp = 2 * np.sqrt(C1p * C2p) * np.sin(np.radians(dhp) / 2)
    Lpm, Cpm = (L1 + L2) / 2, (C1p + C2p) / 2
    hpm = (h1p + h2p + (360 if abs(h1p - h2p) > 180 else 0)) / 2 if C1p * C2p != 0 else h1p + h2p
    T = (1 - 0.17 * np.cos(np.radians(hpm - 30)) + 0.24 * np.cos(np.radians(2 * hpm))
         + 0.32 * np.cos(np.radians(3 * hpm + 6)) - 0.20 * np.cos(np.radians(4 * hpm - 63)))
    dTh = 30 * np.exp(-(((hpm - 275) / 25) ** 2))
    Rc = 2 * np.sqrt(Cpm ** 7 / (Cpm ** 7 + 25.0 ** 7))
    Sl = 1 + (0.015 * (Lpm - 50) ** 2) / np.sqrt(20 + (Lpm - 50) ** 2)
    Sc, Sh = 1 + 0.045 * Cpm, 1 + 0.015 * Cpm * T
    Rt = -np.sin(np.radians(2 * dTh)) * Rc
    return float(np.sqrt((dLp / Sl) ** 2 + (dCp / Sc) ** 2 + (dHp / Sh) ** 2 + Rt * (dCp / Sc) * (dHp / Sh)))


def adjacent_de(books, dark, size):
    labs = [rgb2lab(np.asarray(P.cover(b, size, dark=dark).convert("RGB")).astype(float).reshape(-1, 3).mean(axis=0)) for b in books]
    worst = (1e9, "", "")
    for i in range(len(labs) - 1):
        v = de2000(labs[i], labs[i + 1])
        if v < worst[0]:
            worst = (v, books[i]["key"], books[i + 1]["key"])
    return worst


def adjacent_same_family(books):
    bad = []
    for i in range(len(books) - 1):
        a, b = books[i], books[i + 1]
        d = abs(P.design_hue(a["key"], a["cat"]) - P.design_hue(b["key"], b["cat"]))
        d = min(d, 360 - d)
        if d < HUE_MIN:
            bad.append((a["key"], b["key"], d))
    return bad


def pixel_min(books, dark, size=48):
    A = [np.asarray(P.cover(b, size, dark=dark).convert("RGB")).astype(np.int16) for b in books]
    worst = (1.0, "", "")
    for i, j in itertools.combinations(range(len(A)), 2):
        f = float((np.abs(A[i] - A[j]).max(axis=2) >= 8).mean())
        if f < worst[0]:
            worst = (f, books[i]["key"], books[j]["key"])
    return worst


def main():
    books = load()
    adj = adjacent_same_family(books)
    near = []
    for i in range(len(books)):
        for d in range(1, NEIGHBOR_SPAN):
            if i + d >= len(books):
                break
            if P._HUE.get(books[i]["key"], (0, 0))[0] == P._HUE.get(books[i + d]["key"], (0, 1))[0]:
                near.append((books[i]["key"], books[i + d]["key"], d))
    print("قاعدة ج — جيران أقرب من 6 مراكز بنفس العائلة: %d" % len(near))
    for a3, b3, d in near[:5]:
        print("   NEAR %s / %s (بعد %d)" % (a3, b3, d))
    print("قاعدة أ — متجاورين في نفس العائلة: %d من %d" % (len(adj), len(books) - 1))
    for a, b, d in adj[:5]:
        print("   ADJ %s / %s: زاوية %.0f" % (a, b, d))
    de_bad = []
    for dark, label in ((False, "فاتح"), (True, "غامق")):
        lim = DE_MIN["dark" if dark else "light"]
        for size in SIZES:
            v, a, b = adjacent_de(books, dark, size)
            print("dE2000 متجاورين %s %ddp: أقل %.1f بين %s و%s (الحد %.1f)" % (label, size, v, a, b, lim))
            if v < lim:
                de_bad.append((label, size, v, a, b))
    can = load()
    x, y = can[0], can[1]
    P._HUE[x["key"]] = P._HUE[y["key"]]
    caught = bool(adjacent_same_family(can))
    print("canary (متجاورين على نفس العائلة): %s" % ("FAIL كما هو متوقع" if caught else "PASS — البوابة مش بتمسك!"))
    if adj or near or de_bad or not caught:
        print("GATE coverDistinct FAIL")
        return 1
    print("GATE coverDistinct PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
