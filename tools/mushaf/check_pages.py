import sys, glob, os, hashlib
from PIL import Image
out, W, H = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
fs = sorted(glob.glob(out + "/*.webp"))
print("pages", len(fs))
seen = {}; bad = []; blank = []; tot = 0
for f in fs:
    s = os.path.getsize(f); tot += s
    im = Image.open(f); im.load()
    if im.size != (W, H) or s < 8000: bad.append(os.path.basename(f))
    if im.convert("L").getextrema()[1] < 200: blank.append(os.path.basename(f))
    h = hashlib.md5(open(f, "rb").read()).hexdigest(); seen.setdefault(h, []).append(f)
print("bad", len(bad), bad[:5], "blank", len(blank), blank[:5])
print("dups", sum(1 for v in seen.values() if len(v) > 1))
print("total_bytes", tot)
