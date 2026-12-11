#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""bottom_cta — «الإجراء الأساسي في النص السفلي» (نهج One UI / سامسونج)، مقيس على الشجرة.

القاعدة: كل زر أساسي (`ZadFilledButton`) في التطبيق لازم يكون **مصنّف**:
  - «bottom»: إجراء بيقفل الشاشة (استيراد · فحص) — لازم يكون جوّه `ZadBottomAction`،
    والشريط ده بيتثبّت على الحافة السفلية فوق المحتوى.
  - «exempt»: موقع تاني بسبب مكتوب (كارت · عنصر قائمة · شاشة فشل · نموذج · عدّاد).
مفيش موقع بيتفلت بالصمت: زر جديد من غير تصنيف = البوابة تفشل.

  B1 الشريط نفسه: fillMaxWidth + heightIn ≥ توكن اللمس + توسيط — يعني شريط سفلي مش صف عادي.
  B2 صفر موقع غير مصنّف.
  B3 كل موقع «bottom» جوّه ZadBottomAction فعلاً.
  B4 صفر تصنيف قديم بلا زر (مفيش سطر في السجل بيوصف حاجة مش موجودة).

usage:
  bottom_cta.py <tree>
  bottom_cta.py <tree> --only B3
  bottom_cta.py <tree> --inject B3      # يزرع عطل في نسخة مؤقتة ويشترط إن B3 تفشل
"""
import glob
import os
import re
import shutil
import sys
import tempfile

PKG = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")

# file:function  →  ("bottom" | "exempt", السبب)
# الشاشات الجديدة بتتضاف من `tools/bottom_cta_registry.txt` (سطر لكل موقع: key|bottom|السبب)
# من غير ما حد يعدّل الأداة نفسها.
REGISTRY = {
    "CorpusImport.kt:CorpusImportScreen": ("bottom", "زر الاستيراد بيقفل الشاشة — على الحافة السفلية"),
    "SelfCheckScreen.kt:SelfCheckScreen": ("bottom", "زر بدء الفحص بيقفل الخطوة — والتقرير بيتسكرول فوقه"),
    "MainActivity.kt:LoadFailedScreen": ("exempt", "شاشة فشل تحميل: رسالة قصيرة والزر معاها في نص الشاشة"),
    "MainActivity.kt:ScreenQuarantined": ("exempt", "شاشة عزل: رسالة قصيرة وزر واحد معاها"),
    "MainActivity.kt:ContentNotReadyLine": ("exempt", "كارت تحذير في الرئيسية — الزر جوه الكارت"),
    "QuranScreens.kt:SurahScreen": ("exempt", "تنقّل بين السور في آخر القائمة، بيتحرّك مع المحتوى"),
    "KhatmaScreen.kt:KhatmaScreen": ("exempt", "زر إنشاء الخطة بعد حقول النموذج، وزر التقدّم في عنصر قائمة"),
    "HifzReviewScreen.kt:HifzReviewScreen": ("exempt", "زر حفظ التقييم جوه عنصر المراجعة"),
    "SpecScreen.kt:SpecBlockView": ("exempt", "بلوك تشغيل جوه نموذج مواصفات"),
    "TalqeenScreen.kt:TalqeenScreen": ("exempt", "زر بعد الآية مباشرة في شاشة التلقين"),
    "LegacyRoutes.kt:TasbihCounterScreen": ("exempt", "عدّاد: الزر جوه مساحة الضغط المتكرّرة"),
}


def rd(p):
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def code_only(t):
    t = re.sub(r"/\*.*?\*/", "", t, flags=re.S)
    return "\n".join(re.sub(r"//.*$", "", l) for l in t.splitlines())


def kt_files(root):
    out = []
    for p in glob.glob(os.path.join(root, "**", "*.kt"), recursive=True):
        q = p.replace("\\", "/")
        if "/build/" in q or "/src/test/" in q:
            continue
        out.append(p)
    return out


def functions(t):
    """(اسم الدالة، نص الجسم) — الدوال اللي جسمها بلوك، مش تعبير."""
    for m in re.finditer(r"^(@Composable\s*)?(?:private |internal |public )?fun\s+([A-Za-z0-9_]+)\s*\(",
                         t, flags=re.M):
        close = m.end() - 1
        depth = 0
        for k in range(m.end() - 1, len(t)):
            if t[k] == "(":
                depth += 1
            elif t[k] == ")":
                depth -= 1
                if depth == 0:
                    close = k
                    break
        rest = t[close + 1:]
        if re.match(r"\s*(:\s*[^=]+)?=", rest):
            continue          # دالة تعبير: مفيش جسم بلوك
        i = t.find("{", close)
        if i < 0:
            continue
        d = 0
        for k in range(i, len(t)):
            if t[k] == "{":
                d += 1
            elif t[k] == "}":
                d -= 1
                if d == 0:
                    yield m.group(2), t[i:k + 1]
                    break


REGISTRY_FILE = os.path.join("tools", "bottom_cta_registry.txt")


def registry(root):
    """السجل الأساسي + سطور الشجرة (key|bottom|السبب) — الشاشات الجديدة بتتضاف هناك."""
    reg = dict(REGISTRY)
    p = os.path.join(root, REGISTRY_FILE)
    if os.path.isfile(p):
        with open(p, encoding="utf-8", errors="replace") as f:
            for line in f:
                line = line.strip()
                if not line or line.startswith("#"):
                    continue
                parts = [x.strip() for x in line.split("|")]
                if len(parts) < 2 or parts[1] not in ("bottom", "exempt"):
                    continue
                reg[parts[0]] = (parts[1], parts[2] if len(parts) > 2 else "")
    return reg


def sites(root):
    out = []
    for p in kt_files(root):
        name = os.path.basename(p)
        t = code_only(rd(p))
        for fn, body in functions(t):
            if fn == "ZadFilledButton":
                continue
            n = len(re.findall(r"\bZadFilledButton\s*\(", body))
            if n:
                out.append({"key": name + ":" + fn, "file": name, "func": fn, "n": n, "body": body})
    return out


def b1(root):
    p = os.path.join(root, PKG, "ZadHaptic.kt")
    if not os.path.isfile(p):
        return None, "ZadHaptic.kt مش موجود"
    t = code_only(rd(p))
    m = re.search(r"fun\s+ZadBottomAction\s*\(", t)
    if not m:
        return False, "الشريط السفلي ZadBottomAction مش موجود"
    i = t.find("{", m.end())
    d = 0
    for k in range(i, len(t)):
        if t[k] == "{":
            d += 1
        elif t[k] == "}":
            d -= 1
            if d == 0:
                body = t[i:k + 1]
                break
    need = ("fillMaxWidth", "heightIn", "TOUCH_TARGET_DP", "Arrangement.Center")
    missing = [n for n in need if n not in body]
    if missing:
        return False, "الشريط ناقص: " + " · ".join(missing)
    return True, "الشريط السفلي: عرض كامل · ارتفاع ≥ ٤٨dp · توسيط"


def b2(root):
    ss = sites(root)
    reg = registry(root)
    unknown = [s["key"] for s in ss if s["key"] not in reg]
    if unknown:
        return False, "زر أساسي من غير تصنيف: " + " · ".join(unknown[:6])
    return True, "كل الأزرار الأساسية مصنّفة (%d موقع)" % len(ss)


def b3(root):
    ss = sites(root)
    bad = []
    bottom = 0
    for s in ss:
        cls = registry(root).get(s["key"], (None, ""))[0]
        if cls != "bottom":
            continue
        bottom += 1
        if "ZadBottomAction" not in s["body"]:
            bad.append(s["key"])
    if bad:
        return False, "مصنّف «تحت» ومش جوّه الشريط: " + " · ".join(bad)
    return True, "كل المواقع المصنّفة «تحت» (%d) جوّه ZadBottomAction" % bottom


def b4(root):
    ss = {s["key"] for s in sites(root)}
    stale = [k for k in registry(root) if k not in ss]
    if stale:
        return False, "تصنيف بلا زر (سطر قديم في السجل): " + " · ".join(stale[:6])
    return True, "صفر تصنيف قديم · السجل مطابق للشجرة"


CHECKS = (("B1", b1), ("B2", b2), ("B3", b3), ("B4", b4))


def run(root, only=None):
    fails = 0
    for cid, fn in CHECKS:
        if only and cid != only:
            continue
        ok, msg = fn(root)
        if ok is None:
            print("%s N/A %s" % (cid, msg))
            fails += 1
        else:
            print("%s %s %s" % (cid, "PASS" if ok else "FAIL", msg))
            if not ok:
                fails += 1
    return 0 if fails == 0 else 1


# ------------------------------------------------------------------ كاناري

def _mut_b1(root):
    p = os.path.join(root, PKG, "ZadHaptic.kt")
    if not os.path.isfile(p):
        d = os.path.join(root, PKG)
        os.makedirs(d, exist_ok=True)
        open(p, "w", encoding="utf-8").write(
            "package com.zadmuslim.app2\n\n@Composable\nfun ZadBottomAction(modifier: Modifier = Modifier) {\n"
            "    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { }\n}\n")
        return
    t = rd(p)
    t = t.replace(".heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))", "")
    open(p, "w", encoding="utf-8").write(t)


def _mut_b2(root):
    p = os.path.join(root, PKG, "ZzInjected.kt")
    open(p, "w", encoding="utf-8").write(
        'package com.zadmuslim.app2\n\n@Composable\nfun _injectedScreen() {\n'
        '    ZadFilledButton({ }) { Text("زر من غير تصنيف") }\n}\n')


def _stub(root, with_button):
    """شجرة صناعية: ملف بالاسم والدالة اللي السجل بيشاور عليهم."""
    d = os.path.join(root, PKG)
    os.makedirs(d, exist_ok=True)
    body = ('    ZadFilledButton({ }) { Text("استيراد") }\n' if with_button else '    Text("مفيش زر")\n')
    open(os.path.join(d, "CorpusImport.kt"), "w", encoding="utf-8").write(
        "package com.zadmuslim.app2\n\n@Composable\nfun CorpusImportScreen() {\n"
        "    Column {\n" + body + "    }\n}\n")


def _mut_b3(root):
    """أول موقع مصنّف «تحت» في الشجرة: شيل الشريط من حواليه (أي مسافات، أي شجرة)."""
    reg = registry(root)
    for s0 in sites(root):
        if reg.get(s0["key"], (None, ""))[0] != "bottom":
            continue
        p = os.path.join(root, PKG, s0["file"])
        t = rd(p)
        if "ZadBottomAction {" not in t:
            continue
        open(p, "w", encoding="utf-8").write(t.replace("ZadBottomAction {", "Column {", 1))
        return
    _stub(root, with_button=True)


def _mut_b4(root):
    """كل زر أساسي في الشجرة بيبقى نصّي: السجل كله يبقى قديم، فالبوابة لازم تفشل."""
    hit = False
    for p in kt_files(root):
        if os.path.basename(p) == "ZadHaptic.kt":
            continue
        t = rd(p)
        if "ZadFilledButton(" not in t:
            continue
        open(p, "w", encoding="utf-8").write(t.replace("ZadFilledButton(", "ZadTextButton("))
        hit = True
    if not hit:
        _stub(root, with_button=False)


INJECT = {"B1": _mut_b1, "B2": _mut_b2, "B3": _mut_b3, "B4": _mut_b4}


def inject(root, cid):
    if cid not in INJECT:
        print("كاناري مش معروف: " + cid)
        return 2
    tmp = tempfile.mkdtemp(prefix="cta-")
    try:
        dst = os.path.join(tmp, "t")
        shutil.copytree(root, dst, ignore=shutil.ignore_patterns("build", ".git", "__pycache__"))
        INJECT[cid](dst)
        ok, msg = dict(CHECKS)[cid](dst)
        others = []
        for oid, ofn in CHECKS:
            if oid == cid:
                continue
            o = ofn(dst)[0]
            if o is False:
                others.append(oid)
        hit = (ok is False)
        print("inject %s: اتمسك=%s%s · %s" % (cid, hit, (" · أضرار: " + ",".join(others)) if others else "", msg[:120]))
        return 0 if hit else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv):
    if "--inject" in argv:
        return inject(argv[1], argv[argv.index("--inject") + 1])
    if len(argv) < 2:
        print(__doc__)
        return 2
    root = argv[1]
    only = argv[argv.index("--only") + 1] if "--only" in argv else None
    return run(root, only)


if __name__ == "__main__":
    sys.exit(main(sys.argv))
