# -*- coding: utf-8 -*-
"""الأساس: قراءة النص من الشجرة، خطوط الشجرة، قياس وتقسيم الأسطر.

القاعدة الحاكمة: **صفر حرف مكتوب يدوي**. كل نص هنا مقروء من
`app/src/main/assets/vol/data/mutun.js` و`arbaeen_sharh.js` — نفس الملفين المشحونين.
"""
import json
import os
import re

try:
    from . import markers
except ImportError:  # تشغيل مباشر: python3 tools/carousel/build.py
    import markers

try:
    from PIL import Image, ImageDraw, ImageFont
    HAVE_PIL = True
except Exception:  # رانر بلا Pillow: الفحوص البصرية تبقى «غير مقيسة» مش خضرا
    Image = ImageDraw = ImageFont = None
    HAVE_PIL = False


def tree_root():
    """جذر الشجرة: ZAD_TREE، وإلا نصعد من مكان الملف لحد ما نلاقي app/src/main/assets."""
    env = os.environ.get("ZAD_TREE")
    if env:
        return os.path.abspath(env)
    d = os.path.dirname(os.path.abspath(__file__))
    for _ in range(6):
        if os.path.isdir(os.path.join(d, "app", "src", "main", "assets")):
            return d
        d = os.path.dirname(d)
    return os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


ROOT = ASSETS = MUTUN_JS = SHARH_JS = NASKH = SANS = None


def configure(tree=None):
    """يضبط مسارات الشجرة (البوابة بتمرّر الشجرة المصنوعة، والسكربت بيقرأ الشجرة الحقيقية)."""
    global ROOT, ASSETS, MUTUN_JS, SHARH_JS, NASKH, SANS
    ROOT = os.path.abspath(tree) if tree else tree_root()
    ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
    MUTUN_JS = os.path.join(ASSETS, "vol", "data", "mutun.js")
    SHARH_JS = os.path.join(ASSETS, "vol", "data", "arbaeen_sharh.js")
    NASKH = os.path.join(ASSETS, "fonts", "NotoNaskhArabicVar.ttf")
    SANS = os.path.join(ASSETS, "fonts", "ReadexProVar.ttf")
    globals().get('_fc', {}).clear()
    return ROOT


configure()

PAPER = (246, 241, 231); INK = (26, 24, 21); RED = (150, 38, 30)
MUTE = (126, 117, 102); FAINT = (176, 166, 150); GRID = (237, 230, 216)
RULE = (214, 204, 184); TINT = (240, 233, 219)

DIAC = re.compile(r"[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")


def bare(s):
    return DIAC.sub("", s)


def norm(s):
    return re.sub(r"\s+", " ", s).strip()


def fonts_ready():
    return HAVE_PIL and os.path.isfile(NASKH) and os.path.isfile(SANS)


_fc = {}


def nk(s):
    if s not in _fc:
        _fc[s] = ImageFont.truetype(NASKH, s)
    return _fc[s]


def sn(s):
    if s not in _fc:
        try:
            _fc[s] = ImageFont.truetype(SANS, s)
        except Exception:
            _fc[s] = ImageFont.truetype(NASKH, s)
    return _fc[s]


# ---------- data ----------
def read_mutun_raw(path=None):
    """القراءة المستقلة: قائمة {n, t} كما هي في الملف، بلا تفكيك ولا تطبيع."""
    s = open(path or MUTUN_JS, encoding="utf-8").read()
    s = s[s.index("["):s.rindex("]") + 1]
    return json.loads(s)[0]["items"]


def read_sharh_raw(path=None):
    s = open(path or SHARH_JS, encoding="utf-8").read()
    s = s[s.index("["):s.rindex("]") + 1]
    return json.loads(s)


def load(mutun_path=None, sharh_path=None):
    mutun = read_mutun_raw(mutun_path)
    sharh = read_sharh_raw(sharh_path)
    out = []
    for k, it in enumerate(mutun):
        raw = it["t"]
        m = re.match(r"\s*«(.*?)»\s*(.*)$", raw, re.S)
        body, tail = (m.group(1), m.group(2)) if m else (raw, "")
        body = norm(markers.resolve(body))
        tail = norm(markers.resolve(tail))
        sanad, matn = split_isnad(body)
        out.append({
            "n": int(it["n"]), "sanad": sanad, "matn": matn,
            "takhrij": tail, "byline": byline(sanad),
            "sharh_title": norm(markers.resolve(sharh[k]["t"])),
            "sharh": norm(markers.resolve(sharh[k]["x"])),
        })
    return out


def split_isnad(t):
    i = t.find(":")
    if i < 0:
        return "", t
    after = t[i + 1:i + 110]
    j = -1
    m = re.search(r"(يقول|تقول)\s*:", after)
    if m:
        j = t.find(":", i + 1 + m.start())
    else:
        m = re.search(r"قال\s+رسول\s+الله.*?:", after)
        if m:
            j = t.find(":", i + 1 + m.start())
    b = j if j > 0 else i
    sanad = t[:b].strip()
    matn = t[b:].strip().lstrip(":").strip()
    if len(matn) < 40:
        return "", t
    return sanad, matn


BYL = re.compile(r"^عن\s+(.{3,90}?)\s+(?:رضي|رضى|قال|قالت|أن|أنه|انه|عن)\b")


def byline(sanad):
    if not sanad:
        return ""
    m = BYL.match(sanad)
    if not m:
        return ""
    return m.group(1).strip().rstrip("،").strip()


# ---------- text layout ----------
def wrap(t, f, maxw, d):
    out, cur = [], ""
    for w in t.split():
        c = (cur + " " + w).strip()
        if d.textlength(c, font=f, direction="rtl") <= maxw:
            cur = c
        else:
            if cur:
                out.append(cur)
            cur = w
    if cur:
        out.append(cur)
    return out


def fix_orphan(chunk):
    chunk = list(chunk); guard = 0
    while len(chunk) >= 2 and len(chunk[-1].split()) < 2 and guard < 6:
        if len(chunk[-2].split()) > 1:
            ws = chunk[-2].split()
            chunk[-2] = " ".join(ws[:-1])
            chunk[-1] = ws[-1] + " " + chunk[-1]
        else:
            chunk[-2] = chunk[-2] + " " + chunk[-1]
            chunk.pop()
        guard += 1
    return chunk


def choose(text, mkfont, maxw, maxh, d, sizes, lead, maxpages=6):
    """أكبر حجم خط يخلي النص في صفحة واحدة؛ ولو أطول، أكبر حجم يخلي الصفحات ≤ maxpages."""
    cand = []
    for s in sizes:
        f = mkfont(s); lh = max(1, int(s * lead))
        per = max(1, int(maxh // lh))
        ls = wrap(text, f, maxw, d)
        np = -(-len(ls) // per)
        if np <= 1:
            return s, ls, lh, per
        cand.append((np, s, ls, lh, per))
    for np, s, ls, lh, per in cand:
        if np <= maxpages:
            return s, ls, lh, per
    s = sizes[-1]; f = mkfont(s); lh = max(1, int(s * lead)); per = max(1, int(maxh // lh))
    return s, wrap(text, f, maxw, d), lh, per


def pages_of(text, mkfont, maxw, maxh, d, sizes, lead, maxpages=6):
    """[(size, [lines], lh)] + truncated — تقسيم على صفحات، ومنع صفحة بسطر يتيم."""
    s, ls, lh, per = choose(text, mkfont, maxw, maxh, d, sizes, lead, maxpages)
    need = -(-len(ls) // per)
    trunc = need > maxpages
    out = []; i = 0
    while i < len(ls) and len(out) < maxpages:
        chunk = ls[i:i + per]; i += per
        if 0 < len(ls) - i < 2 and len(chunk) > 2:
            chunk = chunk[:-1]; i -= 1
        guard = 0
        while len(chunk) >= 2 and len(chunk[-1].split()) < 2 and len(chunk[-2].split()) > 1 and guard < 6:
            ws = chunk[-2].split()
            chunk[-2] = " ".join(ws[:-1]); chunk[-1] = ws[-1] + " " + chunk[-1]
            guard += 1
        out.append((s, chunk, lh))
    return out, trunc
