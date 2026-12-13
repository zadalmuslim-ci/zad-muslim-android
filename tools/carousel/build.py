# -*- coding: utf-8 -*-
"""يولّد كل الشرائح: ٤٢ حديث × ٣ مقاسات. الاستخدام: python3 build.py [أرقام…]"""
import json
import os
import sys

try:
    from .lib import *
    from . import render as RD
except ImportError:
    from lib import *
    import render as RD

SIZES = [(1080, 1350, "feed"), (1080, 1920, "story"), (1080, 1080, "square")]
OUT = os.environ.get("CAROUSEL_OUT", "/tmp/carousel")


def main(which=None):
    H = load()
    if which:
        H = [x for x in H if x["n"] in which]
    allm = []
    for h in H:
        for W, Hh, tag in SIZES:
            od = os.path.join(OUT, "out", tag)
            os.makedirs(od, exist_ok=True)
            pages = RD.render(h, W, Hh, od)
            allm.append({"n": h["n"], "tag": tag, "pages": pages, "matn": h["matn"], "sharh": h["sharh"]})
    if os.environ.get("SHEET"):
        from PIL import Image
        for h in H:
            fs = sorted([p["file"] for p in allm[[i for i, m in enumerate(allm) if m["n"] == h["n"] and m["tag"] == "feed"][0]]["pages"]])
            ims = [Image.open(f).convert("RGB").resize((270, 338)) for f in fs]
            n = len(ims); cols = min(n, 6); rows = -(-n // cols)
            sh = Image.new("RGB", (cols * 278 + 10, rows * 346 + 10), (255, 255, 255))
            for i, im in enumerate(ims):
                sh.paste(im, (10 + (i % cols) * 278, 10 + (i // cols) * 346))
            sh.save(os.path.join(OUT, "out", "sheet-h%02d.png" % h["n"]))
    json.dump(allm, open(os.path.join(OUT, "meta.json"), "w", encoding="utf-8"), ensure_ascii=False)
    print("rendered", len(allm), "hadith-formats")
    return allm


if __name__ == "__main__":
    main([int(x) for x in sys.argv[1:]] or None)
