#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""content_hero — «المحتوى هو البطل» مقيس على شاشة المصحف، مش بالتقدير.

القياس من التوكنز نفسها اللي الشاشة بترسم بيها (DesignSpec + ThemeV2)، والفحص
بيقرا كتلة الورقة من QuranScreens.kt وبيتحقق إن مفيش واجهة جوّاها.

  H1 عرض النص على الورقة      : PAGE_TEXT_W_F ≥ 0.82 (النص واخد عرض الورقة)
  H2 ارتفاع النص على الورقة    : 1 − PAGE_TEXT_TOP_F − (PAGE_INSET+PAGE_PAD)/طول الورقة ≥ 0.78
  H3 شريط السورة جوّه الورقة   : PAGE_BOX_H_F ≤ 0.10 (تزيين صغير، مش بانر)
  H4 الكروم برّه الورقة        : (شريط التنقّل + هوامشه) / شاشة ٦٤٠dp ≤ 0.18
  H5 دور المحتوى أكبر دور      : حجم دور النص (QURAN×١٫٢١) أكبر من كل أدوار الكروم على الشاشة
  H6 صفر واجهة جوّه الورقة     : مفيش زر/ضغط/عنصر عائم داخل كتلة الورقة

usage:
  content_hero.py <tree>                    # يقيس ويطبع H1..H6
  content_hero.py <tree> --only H4          # فحص واحد
  content_hero.py <tree> --inject-fixture H4  # يزرع عطل في شجرة مؤقتة ويشترط إن H4 تفشل
"""
import glob
import os
import re
import sys
import tempfile

PKG = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")

SCREEN_H_DP = 640.0      # مرجع: شاشة صغيرة شائعة (٦٤٠dp طول)
PAPER_H_DP = 581.0       # مرجع نسبة الورقة ٣٧٩:٥٨١
QURAN_BOOST = 1.21       # مضاعف نص الصفحة فوق دور QURAN (زي QuranScreens.kt)
CHROME_ROLES = ("CAPTION", "LABEL", "BODY")


def rd(p):
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def code_only(t):
    t = re.sub(r"/\*.*?\*/", "", t, flags=re.S)
    return "\n".join(re.sub(r"//.*$", "", l) for l in t.splitlines())


def find(root, name):
    hits = [p for p in glob.glob(os.path.join(root, "**", name), recursive=True)
            if "/build/" not in p.replace("\\", "/")]
    return hits[0] if hits else None


# ------------------------------------------------------------------ قراءة التوكنز

def tokens(root):
    p = find(root, "DesignSpec.kt")
    if not p:
        return None
    t = code_only(rd(p))
    out = {}

    def num(name):
        m = re.search(r"const\s+val\s+" + name + r"\s*(?::\s*Float)?\s*=\s*([0-9.]+)f?", t)
        return float(m.group(1)) if m else None

    for n in ("PAGE_TEXT_W_F", "PAGE_TEXT_TOP_F", "PAGE_INSET_DP", "PAGE_PAD_DP",
              "PAGE_BOX_H_F", "ROW_MIN_DP"):
        out[n] = num(n)
    m = re.search(r"const\s+val\s+PAGE_PAPER_RATIO\s*=\s*([0-9.]+)f?\s*/\s*([0-9.]+)f?", t)
    if m:
        out["PAPER_RATIO"] = float(m.group(1)) / float(m.group(2))
    else:
        out["PAPER_RATIO"] = None
    return out if all(out[n] is not None for n in
                      ("PAGE_TEXT_W_F", "PAGE_TEXT_TOP_F", "PAGE_INSET_DP", "PAGE_PAD_DP",
                       "PAGE_BOX_H_F", "ROW_MIN_DP")) else None


def theme(root):
    p = find(root, "ThemeV2.kt")
    if not p:
        return None
    t = code_only(rd(p))
    m = re.search(r"object\s+Space\s*\{(.*?)\}", t, flags=re.S)
    s1 = None
    if m:
        mm = re.search(r"const\s+val\s+S1\s*=\s*([0-9]+)", m.group(1))
        if mm:
            s1 = int(mm.group(1))
    roles = {}
    for name, size in re.findall(r"^\s*([A-Z][A-Z0-9]*)\(([0-9.]+)f\s*[,)]", t, flags=re.M):
        roles[name] = float(size)
    if s1 is None or "QURAN" not in roles:
        return None
    return {"S1": s1, "roles": roles}


def paper_block(root):
    """كتلة الورقة: BoxWithConstraints(paper) { ... } مع مطابقة الأقواس."""
    p = find(root, "QuranScreens.kt")
    if not p:
        return None
    t = code_only(rd(p))
    i = t.find("BoxWithConstraints(paper)")
    if i < 0:
        return None
    j = t.find("{", i)
    if j < 0:
        return None
    depth = 0
    for k in range(j, len(t)):
        if t[k] == "{":
            depth += 1
        elif t[k] == "}":
            depth -= 1
            if depth == 0:
                return t[j:k + 1]
    return None


# ------------------------------------------------------------------ الفحوص

def h1(root):
    tk = tokens(root)
    if not tk:
        return None, "التوكنز مش مقروءة"
    v = tk["PAGE_TEXT_W_F"]
    return (v >= 0.82), "عرض النص على الورقة=%.2f من عرضها (الحد 0.82)" % v


def h2(root):
    tk = tokens(root)
    if not tk:
        return None, "التوكنز مش مقروءة"
    frac = 1.0 - tk["PAGE_TEXT_TOP_F"] - (tk["PAGE_INSET_DP"] + tk["PAGE_PAD_DP"]) / PAPER_H_DP
    return (frac >= 0.78), "ارتفاع النص=%.1f%% من طول الورقة (الحد 78%%) · فوقه %.1f%% · تحته %.1f%%" % (
        frac * 100, tk["PAGE_TEXT_TOP_F"] * 100,
        (tk["PAGE_INSET_DP"] + tk["PAGE_PAD_DP"]) / PAPER_H_DP * 100)


def h3(root):
    tk = tokens(root)
    if not tk:
        return None, "التوكنز مش مقروءة"
    v = tk["PAGE_BOX_H_F"]
    return (v <= 0.10), "شريط السورة جوّه الورقة=%.1f%% من طولها (الحد 10%%)" % (v * 100)


def h4(root):
    tk = tokens(root)
    th = theme(root)
    if not tk or not th:
        return None, "التوكنز/السمة مش مقروءة"
    s1 = th["S1"]
    chrome = tk["ROW_MIN_DP"] + 2 * s1 + 2 * s1   # شريط التنقّل + هوامشه + هامش صندوق الورقة
    share = chrome / SCREEN_H_DP
    return (share <= 0.18), "الكروم برّه الورقة=%.0fdp من %.0fdp = %.1f%% (الحد 18%%)" % (
        chrome, SCREEN_H_DP, share * 100)


def h5(root):
    th = theme(root)
    if not th:
        return None, "السمة مش مقروءة"
    roles = th["roles"]
    if "QURAN" not in roles:
        return None, "دور QURAN مش موجود"
    content = roles["QURAN"] * QURAN_BOOST
    chrome = {r: roles[r] for r in CHROME_ROLES if r in roles}
    if not chrome:
        return None, "أدوار الكروم مش مقروءة"
    worst = max(chrome.values())
    return (content > worst), "نص المحتوى=%.1fsp · أكبر دور كروم=%.0fsp (%s)" % (
        content, worst, max(chrome, key=chrome.get))


def h6(root):
    b = paper_block(root)
    if b is None:
        return None, "كتلة الورقة مش ملاقاة"
    bad = []
    for pat, label in (("ZadButton", "زر"), ("IconButton", "زر أيقونة"), ("FloatingActionButton", "زر عائم"),
                       (".clickable", "ضغط"), ("zadClickable", "ضغط")):
        if pat in b:
            bad.append(label)
    if bad:
        return False, "واجهة جوّه الورقة: " + " · ".join(sorted(set(bad)))
    return True, "صفر زر/ضغط جوّه الورقة — الورقة نص بس"


CHECKS = (("H1", h1), ("H2", h2), ("H3", h3), ("H4", h4), ("H5", h5), ("H6", h6))


def run(root, only=None):
    fails = 0
    for cid, fn in CHECKS:
        if only and cid != only:
            continue
        ok, msg = fn(root)
        if ok is None:
            print("%s N/A %s" % (cid, msg))
            fails += 1
            continue
        print("%s %s %s" % (cid, "PASS" if ok else "FAIL", msg))
        if not ok:
            fails += 1
    return 0 if fails == 0 else 1


# ------------------------------------------------------------------ كاناري

BASE = {
    "PAGE_TEXT_W_F": 0.84, "PAGE_TEXT_TOP_F": 0.1311, "PAGE_INSET_DP": 6, "PAGE_PAD_DP": 14,
    "PAGE_BOX_H_F": 0.0799, "ROW_MIN_DP": 48, "S1": 8,
    "QURAN": 18, "CAPTION": 11, "LABEL": 12, "BODY": 13,
}

SPEC = """object DesignTokens {
    const val PAGE_TEXT_W_F = %(PAGE_TEXT_W_F)sf
    const val PAGE_TEXT_TOP_F = %(PAGE_TEXT_TOP_F)sf
    const val PAGE_INSET_DP = %(PAGE_INSET_DP)sf
    const val PAGE_PAD_DP = %(PAGE_PAD_DP)sf
    const val PAGE_BOX_H_F = %(PAGE_BOX_H_F)sf
    const val ROW_MIN_DP = %(ROW_MIN_DP)sf
    const val PAGE_PAPER_RATIO = 379f / 581f
}
"""

THEME = """object V2 {
    object Space {
        const val S1 = %(S1)d
    }
    enum class Role(val size: Float) {
        H1(26f),
        BODY(%(BODY)sf),
        LABEL(%(LABEL)sf),
        CAPTION(%(CAPTION)sf),
        QURAN(%(QURAN)sf),
    }
}
"""

SCREEN = """fun MushafScreen() {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(vertical = dpx(V2.Space.S1.toFloat()))) { Text("‹") }
        BoxWithConstraints(Modifier.weight(1f)) {
            BoxWithConstraints(paper) {
                ZadSurahBand(name = "الفاتحة")
                Column {
                    MushafPageText(tag = "mpage")%s
                }
            }
        }
    }
}
"""

INJECT = {
    "H1": {"PAGE_TEXT_W_F": 0.50},
    "H2": {"PAGE_TEXT_TOP_F": 0.40},
    "H3": {"PAGE_BOX_H_F": 0.25},
    "H4": {"S1": 40},
    "H5": {"QURAN": 9},
    "H6": {},
}


def _write_tree(root, over=None, extra=""):
    d = os.path.join(root, PKG)
    os.makedirs(d, exist_ok=True)
    vals = dict(BASE)
    vals.update(over or {})
    with open(os.path.join(d, "DesignSpec.kt"), "w", encoding="utf-8") as f:
        f.write(SPEC % vals)
    with open(os.path.join(d, "ThemeV2.kt"), "w", encoding="utf-8") as f:
        f.write(THEME % vals)
    with open(os.path.join(d, "QuranScreens.kt"), "w", encoding="utf-8") as f:
        f.write(SCREEN % extra)


def inject_fixture(cid):
    if cid not in INJECT:
        print("كاناري مش معروف: " + cid)
        return 2
    extra = "\n                    ZadButton(onClick = {}) { Text(\"x\") }" if cid == "H6" else ""
    tmp = tempfile.mkdtemp(prefix="hero-")
    try:
        _write_tree(tmp, INJECT[cid], extra)
        fn = dict(CHECKS)[cid]
        ok, msg = fn(tmp)
        others = []
        for oid, ofn in CHECKS:
            if oid == cid:
                continue
            o = ofn(tmp)[0]
            if o is False:
                others.append(oid)
        hit = (ok is False)
        print("fixture inject %s: اتمسك=%s%s" % (cid, hit, (" · أضرار: " + ",".join(others)) if others else ""))
        return 0 if hit else 1
    finally:
        import shutil
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv):
    if "--inject-fixture" in argv:
        return inject_fixture(argv[argv.index("--inject-fixture") + 1])
    if len(argv) < 2:
        print(__doc__)
        return 2
    root = argv[1]
    only = argv[argv.index("--only") + 1] if "--only" in argv else None
    return run(root, only)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
