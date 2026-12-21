#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""apple8 — ثماني قواعد من نهج آبل، كل واحدة بوابة على الشجرة، لكل بوابة **رقم مقيس** و**كاناري**.

الفكرة: نهج آبل مش ذوق. كل قاعدة هنا ليها عدّاد بيقرا الشجرة، ورقم مستهدف، وحد أدنى
للقياس (البوابة اللي بترجّع PASS من غير ما تقيس حاجة أسوأ من بوابة حمرا — MEASUREMENT_RULES §٥).

    python3 tools/apple8.py <tree>              # يقيس الثمانية ويطبع الجدول (rc=1 لو فيه FAIL)
    python3 tools/apple8.py <tree> --only A1    # بوابة واحدة
    python3 tools/apple8.py <tree> --json       # نفس القياس كـJSON في RESULTS/apple8.json
    python3 tools/apple8.py <tree> --selftest   # يزرع عطل في كل بوابة ويشترط إنها تفشل/يزيد عدّها

الكاناري بيعدّل **نفس العرض النصّي** اللي البوابة بتقيس عليه (dict مسار⇒نص)، فالزرع والقياس
بيمشّوا على نفس الكود بالحرف — مفيش نسختين تتفارقوا (زي regression_gates.py).

القواعد:
  A1  لمس ٤٤×٤٤ لكل هدف، من غير استثناء
  A2  خط واحد بمقاسات من سلّم واحد، صفر مقاس مكتوب بالإيد
  A3  قاموس واحد: كل مفهوم بكلمة واحدة في التطبيق كله
  A4  فعل بطل واحد لكل شاشة
  A5  مفيش طريق مسدود: كل حالة فاضية ليها خطوة، وكل خطأ له حل
  A6  إذن في لحظة الحاجة، وبسبب عربي مكتوب قبل الطلب
  A7  رد فعل سريع (≤١٠٠ مللي) وحركة بتتقطع
  A8  الوصول: الخط بيكبر مع النظام، وكل أيقونة ليها وصف
"""
import glob
import json
import os
import re
import sys

APP = "app/src/main/java/com/zadmuslim/app2"
MANIFEST = "app/src/main/AndroidManifest.xml"
GLOSSARY = "tools/GLOSSARY.tsv"
HERO = "tools/HERO_ACTIONS.tsv"
DEADEND = "tools/DEADEND_EXEMPT.tsv"
PERF = "RESULTS/perf.json"
MOTION = "RESULTS/motion.json"
BASELINE = "tools/APPLE8_BASELINE.txt"
A2EXC = "tools/A2_EXCEPTIONS.tsv"

TOUCH_MIN = 44          # حد القاعدة (نقطة)
TOUCH_TOKEN = 48        # توكن التطبيق
ROLE_COUNT = 7          # أدوار الخط في ZadIdentity

# أسماء الملفات اللي فيها التوكنات نفسها — مش شاشات، فالمقاس فيها مسموح بالتعريف.
TOKEN_FILES = {"DesignSpec.kt"}


# ─────────────────────────────── قراءة الشجرة ───────────────────────────────

def rd(p):
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def code(t):
    """الشيفرة بلا تعليقات وبلا سطور import — تعليق بيذكر نداء مش نداء (MEASUREMENT_RULES §٤).

    عدد السطور بيتحفظ زي ما هو: التعليق وسطر الـimport بيتشال نصّهم ويفضل سطرهم.
    2026-12-12: قبل كده كانوا بيتشالوا بالكامل، فكل `file:line` البوابة كانت بتطبعه
    مزحوم بعدد سطور الـimport اللي فوقه — السطر اللي بيتقال مش السطر اللي فيه العطل.
    """
    t = re.sub(r"/\*.*?\*/", lambda m: "\n" * m.group(0).count("\n"), t, flags=re.S)
    out = []
    for l in t.splitlines():
        out.append("" if l.strip().startswith("import ") else re.sub(r"//[^\n]*", "", l))
    return "\n".join(out)


def load(root):
    """العرض النصّي للشجرة: مسار نسبي ⇒ نص. البوابات بتقرا ده، والكاناري بيعدّله في الذاكرة."""
    view = {}
    for p in sorted(glob.glob(os.path.join(root, APP, "*.kt"))):
        rel = os.path.relpath(p, root).replace("\\", "/")
        view[rel] = rd(p)
    for rel in (MANIFEST, GLOSSARY, HERO, DEADEND, PERF, MOTION, A2EXC):
        p = os.path.join(root, rel)
        if os.path.isfile(p):
            view[rel] = rd(p)
    return view


def app_files(view):
    return [k for k in view if k.startswith(APP + "/")]


def kcode(view, rel):
    return code(view[rel])


def lineno(t, i):
    return t.count("\n", 0, i) + 1


def args_of(t, open_paren):
    """نص الأقواس المتوازنة من قوس فاتح (شامل الأقواس نفسها)."""
    depth = 0
    for i in range(open_paren, len(t)):
        if t[i] == "(":
            depth += 1
        elif t[i] == ")":
            depth -= 1
            if depth == 0:
                return t[open_paren + 1:i]
    return t[open_paren + 1:]


def block_of(t, open_brace):
    depth = 0
    for i in range(open_brace, len(t)):
        if t[i] == "{":
            depth += 1
        elif t[i] == "}":
            depth -= 1
            if depth == 0:
                return t[open_brace:i + 1]
    return t[open_brace:]


def funcs(view):
    """اسم كل دالة Composable ⇒ جسمها. المفتاح أول تعريف (الملفات مرتّبة)."""
    out = {}
    for rel in app_files(view):
        t = kcode(view, rel)
        for m in re.finditer(r"\bfun\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(", t):
            op = t.index("(", m.start())
            after = op + len(args_of(t, op)) + 2
            b = t.find("{", after)
            if b < 0 or b - after > 2500:
                continue
            out.setdefault(m.group(1), block_of(t, b))
    return out


def screens(view):
    """(id, نص الاستدعاء) لكل ScreenDef في السجل — السجل هو مصدر الشاشات، مش أسماء الملفات."""
    out = []
    rel = APP + "/Screens.kt"
    if rel not in view:
        return out
    t = kcode(view, rel)
    for m in re.finditer(r'\bScreenDef\(\s*"([^"]+)"', t):
        op = t.index("(", m.start())
        args = args_of(t, op)
        end = op + len(args) + 2
        tail = t[end:end + 400]
        lam = ""
        if tail.lstrip().startswith("{"):
            lam = block_of(t, t.index("{", end))
        out.append((m.group(1), args + " " + lam))
    return out


def rows(view, rel):
    """سجل TSV: صفوف مش فارغة ومش تعليق ⇒ قائمة أعمدة."""
    if rel not in view:
        return []
    out = []
    for line in view[rel].splitlines():
        s = line.strip()
        if not s or s.startswith("#"):
            continue
        out.append([c.strip() for c in s.split("|")])
    return out


def is_arabic(s):
    return re.search(r"[\u0621-\u064A]", s) is not None


def arabic_literals(t):
    """نصوص الواجهة العربية من الشيفرة: بلا تعليقات، و${...} كود مش نص."""
    t = re.sub(r"\$\{[^}]*\}", "X", t)
    out = []
    for m in re.finditer(r'"((?:[^"\\]|\\.)*)"', t):
        s = m.group(1)
        if is_arabic(s) and "http" not in s:
            out.append((s, m.start()))
    return out


# ─────────────────────────────── A1 · ٤٤ نقطة ───────────────────────────────

# مسارات الضغط: كل مكان بيقدر المستخدم يدوس عليه.
PRESS_OWN = [".zadClickable(", ".clickable(", ".combinedClickable(", ".toggleable("]
# الشكل التاني: لامدا زائدة بلا أقواس — `Modifier.clickable { }`. المسبار لازم يمسك الاتنين.
PRESS_OWN_RE = r"\.(zadClickable|clickable|combinedClickable|toggleable)\s*[({]"
# مكوّنات التطبيق اللي بتحقن التوكن بنفسها (كلها sizeIn/defaultMinSize/heightIn بالتوكن جوّاها).
PRESS_COMPONENTS = ["ZadRow(", "ZadTile(", "ZadFilledButton(", "ZadButton(", "ZadBottomAction("]
# مكوّنات Material: بتاخد minimumInteractiveComponentSize (٤٨dp) من المكتبة نفسها.
PRESS_MATERIAL = ["ZadTextButton(", "ZadOutlinedButton(", "IconButton(", "TextButton(", "OutlinedButton("]

MIN_EVIDENCE = re.compile(r"(sizeIn|defaultMinSize|heightIn|widthIn)\s*\(|\.size\s*\(|TOUCH_TARGET_DP|ROW_MIN_DP|BIG_TOUCH_DP")


def chain_before(t, i):
    """سلسلة الموديفاير حوالين النداء: من آخر `}` (حدّ العبارة) لحد نهاية العبارة.
    الحد الأدنى ممكن ييجي قبل `.clickable` (sizeIn) أو بعده (heightIn/defaultMinSize) —
    الاتنين بيوسّعوا مساحة اللمس، فالسلسلة بتتقري في الاتجاهين."""
    w = t[max(0, i - 1500):i]
    head = w.rsplit("}", 1)[-1]
    # النداء ممكن يكون بأقواس `.clickable(...)` أو بلامدا زائدة `.clickable { ... }`
    mopen = re.compile(r"\.(?:zadClickable|clickable|combinedClickable|toggleable)\s*([({])").search(t, i)
    if not mopen:
        return head
    opener = mopen.group(1)
    closer = ")" if opener == "(" else "}"
    depth = 0
    k = mopen.start(1)
    while k < len(t):
        if t[k] == opener:
            depth += 1
        elif t[k] == closer:
            depth -= 1
            if depth == 0:
                break
        k += 1
    end = k
    while True:
        m = re.match(r"\s*\.[A-Za-z]+\(", t[end + 1:])
        if not m:
            break
        depth = 0
        e = end + m.end()
        while e < len(t):
            if t[e] == "(":
                depth += 1
            elif t[e] == ")":
                depth -= 1
                if depth == 0:
                    break
            e += 1
        end = e
    return head + t[i:end + 1]


# موديفايرات التطبيق اللي هي **تنفيذ** مساحة اللمس نفسها — بتتقاس من جوّاها مش من سلسلتها.
PRESS_IMPL = ("zadClickable", "zadPress", "skinPress", "ZadButtonSurface", "zadTouchRipple")


def A1(view):
    """كل مسار ضغط: هل الحد ٤٤×٤٤ مثبت في المصدر؟
    - zadClickable/المكوّنات = التوكن (مثبت).
    - Material = المكتبة بتحقن ٤٨dp (مثبت في المكتبة، مش في شجرة التطبيق).
    - .clickable الخام = مثبت بس لو السلسلة فيها حد من التوكن أو fillMaxWidth + حد ارتفاع.
    """
    stats = {"paths": 0, "token": 0, "material": 0, "proven": 0, "unproven": 0}
    bad = []
    bad_material = []
    # هل المكوّن نفسه بيحقن الحد؟ (heightIn/sizeIn/defaultMinSize بالتوكن أو برقم ≥٤٤)
    fns = funcs(view)
    comp_declares_min = {}
    for name in PRESS_MATERIAL:
        body = fns.get(name.rstrip("(")) or ""
        comp_declares_min[name] = bool(re.search(
            r"(heightIn|sizeIn|defaultMinSize)\s*\([^)]*(TOUCH_MIN_DP|TOUCH_TARGET_DP|[4-9][0-9])", body))
    stats["components_with_min"] = sum(1 for v in comp_declares_min.values() if v)
    for rel in app_files(view):
        t = kcode(view, rel)
        for name in PRESS_COMPONENTS:
            stats["paths"] += len(re.findall(r"(?<![\w.])" + re.escape(name), t))
            stats["token"] += len(re.findall(r"(?<![\w.])" + re.escape(name), t))
        for name in PRESS_MATERIAL:
            n = len(re.findall(r"(?<![\w.])" + re.escape(name), t))
            stats["paths"] += n
            stats["material"] += n
            if comp_declares_min.get(name):
                # التعريف نفسه بيحقن الحد (heightIn بالتوكن) — فالنداء كله مثبت.
                stats["proven"] += n
                continue
            for m in re.finditer(r"(?<![\w.])" + re.escape(name), t):
                # النداء اللي جوّه غلاف التطبيق نفسه (ZadTextButton/ZadOutlinedButton) مش مخالفة:
                # الغلاف بيحقن الحد على الـmodifier اللي بيتمرّر للمكوّن ده بالظبط.
                enclosing = None
                for fm in re.finditer(r"\bfun\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(", t[:m.start()]):
                    enclosing = fm.group(1)
                if enclosing in ("ZadTextButton", "ZadOutlinedButton"):
                    continue
                # 2026-12-12 (A1): النداء نفسه ممكن يحدّد الحد في الـ`modifier` (heightIn/sizeIn/
                # defaultMinSize بالتوكن أو برقم ≥٤٤). قبل كده البوابة كانت بتقول «Material ٤٠dp»
                # على نداء محدَّد بـ٤٨ — SigBlockedScreen.kt:91 كانت الحالة الحية.
                args = args_of(t, m.end() - 1)
                if re.search(r"(heightIn|sizeIn|defaultMinSize|requiredHeightIn|requiredSizeIn)"
                             r"\s*\([^)]*(TOUCH_MIN_DP|TOUCH_TARGET_DP|[4-9][0-9])", args):
                    stats["proven"] += 1
                    continue
                bad_material.append("%s:%d %s — مفيش حد في التعريف، وMaterial الافتراضي ٤٠dp (material3 1.3.0، Button.kt:531)"
                                    % (os.path.basename(rel), lineno(t, m.start()), name.rstrip("(")))
        for m in re.finditer(PRESS_OWN_RE, t):
                stats["paths"] += 1
                if m.group(1) == "zadClickable":
                    stats["token"] += 1
                    continue
                enclosing = None
                for fm in re.finditer(r"\bfun\s+(?:Modifier\.)?([A-Za-z_][A-Za-z0-9_]*)\s*\(", t[:m.start()]):
                    enclosing = fm.group(1)
                if enclosing in PRESS_IMPL:
                    stats["proven"] += 1
                    continue
                chain = chain_before(t, m.start())
                height = re.search(r"(heightIn\s*\([^)]*min\s*=\s*dpx\([^)]*\)|heightIn\s*\([^)]*min\s*=\s*[0-9])", chain)
                width = ("fillMaxWidth" in chain) or re.search(r"(widthIn\s*\([^)]*min|sizeIn\s*\()", chain)
                sized = re.search(r"\.size\s*\(\s*dpx\(\s*([0-9]+)", chain)
                big_enough = sized and float(sized.group(1)) >= TOUCH_MIN
                if (height and width) or big_enough:
                    stats["proven"] += 1
                else:
                    stats["unproven"] += 1
                    bad.append("%s:%d %s" % (os.path.basename(rel), lineno(t, m.start()),
                                             "ارتفاع بس بلا عرض" if height else "بلا حد في السلسلة"))
    if stats["paths"] == 0:
        return ("N/A", "مفيش مسار ضغط في الشجرة — القياس أعمى", stats, bad)
    stats["material_40dp"] = len(bad_material)
    bad = bad + bad_material
    stats["violations"] = len(bad)
    ok = stats["unproven"] == 0 and not bad_material
    stats["violations"] = len(bad)
    return ("PASS" if ok else "FAIL",
            "%d مسار · %d بالتوكن ٤٨ · %d من تعريف المكوّن (٤٤) · %d غير مثبت ≥٤٤ · %d مكوّن بلا حد"
            % (stats["paths"], stats["token"], stats["proven"], stats["unproven"], len(bad_material)),
            stats, bad)


# ───────────────────────── A2 · خط واحد بسلّم واحد ─────────────────────────

# مقاس خط/ارتفاع سطر مكتوب بالإيد: `.sp` رقمي.
SP_LITERAL = re.compile(r"(?<![A-Za-z0-9_.])([0-9]+(?:\.[0-9]+)?)\.sp\b")
SNAP_MAX = 2.0   # فرق ≤ ٢ درجة ⇒ يتقرب للسلّم (قرار الوكيل 2026-12-12)
EXC_MAX = 3      # بحد أقصى ٣ استثناءات مكتوبة بسبب


def type_scale(view):
    """سلّم الخط من DesignSpec.kt: ٧ أدوار × ٣ اتجاهات، (حجم، ارتفاع سطر) لكل دور.
    بيرجّع مجموعتين منفصلتين: الأحجام وارتفاعات السطر — كل توكن/رقم بيتقارن بعمودُه."""
    rel = APP + "/DesignSpec.kt"
    sizes, lhs = set(), set()
    if rel not in view:
        return sizes, lhs
    t = kcode(view, rel)
    for name in ("TYPE_A", "TYPE_B", "TYPE_C"):
        m = re.search(name + r"\s*=\s*floatArrayOf\((.*?)\)", t, re.S)
        if not m:
            continue
        nums = [float(x) for x in re.findall(r"([0-9]+(?:\.[0-9]+)?)f", m.group(1))]
        sizes.update(nums[0::2])
        lhs.update(nums[1::2])
    return sizes, lhs


def type_scale_values(view):
    return type_scale(view)[0]


# مقاسات أنماط Material3 الافتراضية — من الـartifact المثبّت نفسه:
# material3-android/1.3.0/material3-android-1.3.0-sources.jar →
# commonMain/androidx/compose/material3/tokens/TypeScaleTokens.kt (VERSION: v0_103).
# المفتاح = اسم النمط، القيمة = (حجم، ارتفاع سطر).
M3_TYPESCALE = {
    "displayLarge": (57, 64), "displayMedium": (45, 52), "displaySmall": (36, 44),
    "headlineLarge": (32, 40), "headlineMedium": (28, 36), "headlineSmall": (24, 32),
    "titleLarge": (22, 28), "titleMedium": (16, 24), "titleSmall": (14, 20),
    "bodyLarge": (16, 24), "bodyMedium": (14, 20), "bodySmall": (12, 16),
    "labelLarge": (14, 20), "labelMedium": (12, 16), "labelSmall": (11, 16),
}
TYPO_REF = re.compile(r"MaterialTheme\.typography\.([a-zA-Z]+)")


def material_typography_use(view):
    """المصدر التالت للمقاسات: `MaterialTheme.typography.<style>`. الشجرة فيها ٢٤١ موضع
    ومفيش `Typography(` بيغطّيها، يعني اللي بيترسم مقاسات Material الافتراضية مش سلّم التطبيق.
    الوحدة هنا = **نمط** مش موضع: ١٢ نمط = سلّم تاني، مش ٢٤١ مخالفة."""
    used = {}
    for rel in app_files(view):
        t = kcode(view, rel)
        for m in TYPO_REF.finditer(t):
            st = m.group(1)
            if st in M3_TYPESCALE:
                used[st] = used.get(st, 0) + 1
    return used


def typography_override(view):
    """هل فيه تعريف Typography واحد **مربوط** في MaterialTheme وبيقرا من سلّم الاتجاه؟
    الشرطين مع بعض: `typography = zadTypography(` في الشجرة، والدالة نفسها فيها `ZadStyle(`/`d.type.of(`.
    من غير الشرط التاني، `Typography()` فاضي كان هيقفل البوابة وهو مش بيغيّر أي مقاس."""
    rel = APP + "/ZadTypography.kt"
    wired = False
    for f in app_files(view):
        if re.search(r"typography\s*=\s*zadTypography\(", kcode(view, f)):
            wired = True
            break
    if not wired or rel not in view:
        return False
    t = kcode(view, rel)
    return bool(re.search(r"fun zadTypography\(", t)) and ("ZadStyle(" in t or "d.type.of(" in t)


def min_text_floor(view):
    """الحد الأدنى لمقاس النص — من **مصدر واحد** في الشجرة: `DesignTokens.MIN_TEXT_SP`.
    البوابة مبتكتبش الرقم جوّاها: لو الحد اتغيّر في التصميم، البوابة بتغيّر معاه.
    (Apple HIG: الافتراضي 17pt والحد الأدنى 11pt — والتطبيق معلن 12، أشد من حد Apple.)"""
    rel = APP + "/DesignSpec.kt"
    if rel not in view:
        return None
    m = re.search(r"const val MIN_TEXT_SP\s*=\s*([0-9]+(?:\.[0-9]+)?)", kcode(view, rel))
    return float(m.group(1)) if m else None


def nearest(v, vals):
    best = min(vals, key=lambda s: (abs(v - s), s))
    return best, abs(best - v)


def a2_exceptions(view):
    out = {}
    for r in rows(view, A2EXC):
        if len(r) >= 3 and r[0].strip() and not r[0].startswith("#"):
            out[r[0].strip()] = r[2].strip()
    return out


def literal_column(pre):
    """العمود اللي الرقم بيتقاس عليه: ارتفاع سطر ولا حجم خط."""
    return "lh" if re.search(r"lineHeight\s*=\s*$", pre) else "size"


def off_scale_tokens(view):
    """توكنات مقاس مسمّاة برّه السلّم — كل توكن بيتقارن بعمودُه: `*_LINE_SP` بارتفاع السطر،
    والباقي بالحجم. (قبل 2026-12-12 كان كله بيتقارن بالأحجام، فارتفاع سطر ٢٨ كان بيتحسب
    برّه السلّم وهو درجة QURAN نفسها.)"""
    rel = APP + "/DesignSpec.kt"
    out = []
    if rel not in view:
        return out
    sizes, lhs = type_scale(view)
    t = kcode(view, rel)
    for m in re.finditer(r"const val ([A-Z0-9_]+_SP)\s*(?::\s*\w+\s*)?=\s*([0-9]+(?:\.[0-9]+)?)", t):
        name, val = m.group(1), float(m.group(2))
        # «ارتفاع سطر» = توكن فيه كلمة LINE لوحدها. `BIG_HEADLINE_SP` مش ارتفاع سطر
        # (فيه HEADLINE) — الفحص بـ`in` كان بيوديه لعمود الارتفاع ويخفي ٤٠ عن الحكم.
        col = "lh" if re.search(r"(?:^|_)LINE(?:_|\d)", name) else "size"
        near, delta = nearest(val, lhs if col == "lh" else sizes)
        if delta == 0:
            continue  # التوكن على درجة من السلّم: مفيش مخالفة، مش محتاج قرار
        out.append({"key": name, "value": val, "column": col, "nearest": near, "delta": delta})
    return out


def A2(view):
    """مقاسات الخط: كل رقم مكتوب بالإيد يتقرب لأقرب درجة في السلّم، والتوكنات اللي برّه السلّم
    تتردّ لدرجات السلّم — إلا ٣ استثناءات بحد أقصى، كل واحد مكتوب في A2_EXCEPTIONS.tsv بسببه."""
    sizes, lhs = type_scale(view)
    exc = a2_exceptions(view)
    lit = []
    for rel in app_files(view):
        if os.path.basename(rel) in TOKEN_FILES:
            continue
        t = kcode(view, rel)
        for m in SP_LITERAL.finditer(t):
            v = float(m.group(1))
            ln = lineno(t, m.start())
            col = literal_column(t[max(0, m.start() - 40):m.start()])
            near, delta = nearest(v, lhs if col == "lh" else sizes)
            lit.append({"key": "%s:%d:%s" % (os.path.basename(rel), ln, col),
                        "column": col, "value": v, "nearest": near, "delta": delta})
    off = off_scale_tokens(view)
    typo = material_typography_use(view)
    on_scale = [x for x in lit if x["delta"] == 0]
    snap = [x for x in lit if 0 < x["delta"] <= SNAP_MAX]
    hard = [x for x in lit if x["delta"] > SNAP_MAX]
    tok_snap = [x for x in off if x["delta"] <= SNAP_MAX]
    tok_hard = [x for x in off if x["delta"] > SNAP_MAX]
    bad = []
    for x in on_scale:
        bad.append("%s %s=%g (على درجة من السلّم — يتحوّل لتوكن)" % (x["key"], x["column"], x["value"]))
    for x in snap:
        bad.append("%s %s=%g ← %g (فرق %g، يتقرب)" % (x["key"], x["column"], x["value"], x["nearest"], x["delta"]))
    for x in hard:
        if x["key"] not in exc:
            bad.append("%s %s=%g ← أقرب %g (فرق %g، محتاج استثناء مكتوب)" % (x["key"], x["column"], x["value"], x["nearest"], x["delta"]))
    for x in tok_snap:
        bad.append("token %s=%g ← %g (فرق %g، يتقرب)" % (x["key"], x["value"], x["nearest"], x["delta"]))
    for x in tok_hard:
        if x["key"] not in exc:
            bad.append("token %s=%g ← %g (فرق %g، محتاج استثناء مكتوب)" % (x["key"], x["value"], x["nearest"], x["delta"]))
    floor = min_text_floor(view)
    if floor is None:
        bad.append("الحد الأدنى لمقاس النص مش معلن (MIN_TEXT_SP في DesignSpec.kt) — القاعدة دي عميا")
    else:
        for x in lit:
            if x["value"] < floor:
                bad.append("%s %s=%g أقل من الحد الأدنى %g" % (x["key"], x["column"], x["value"], floor))
        for x in off:
            if x["value"] < floor:
                bad.append("token %s=%g أقل من الحد الأدنى %g" % (x["key"], x["value"], floor))
        for sv in sorted(sizes):
            if sv < floor:
                bad.append("درجة في السلّم نفسها = %g أقل من الحد الأدنى %g" % (sv, floor))
    wired = typography_override(view)
    if not wired:
        for st, cnt in sorted(typo.items()):
            size, lh = M3_TYPESCALE[st]
            bad.append("MaterialTheme.typography.%s = %dsp في %d موضع (نمط Material الافتراضي مش من السلّم، ومفيش تعريف Typography مربوط)"
                       % (st, size, cnt))
    used = len([k for k in exc if any(k == x["key"] for x in lit + off)])
    if used > EXC_MAX:
        bad.append("استثناءات مقاسات الخط %d > الحد %d" % (used, EXC_MAX))
    stats = {"scale_sizes": sorted(sizes), "scale_lineheights": sorted(lhs), "roles": ROLE_COUNT,
             "literals": len(lit), "literals_on_scale": len(on_scale),
             "literals_snap": len(snap), "literals_hard": len(hard),
             "off_scale_tokens": len(off), "tokens_snap": len(tok_snap), "tokens_hard": len(tok_hard),
             "exceptions": used, "min_text_floor": floor, "m3_styles_used": len(typo), "typography_wired": wired,
             "m3_call_sites": sum(typo.values()),
             "distinct_sizes_ui": sorted(set(sizes) | {M3_TYPESCALE[k][0] for k in typo})}
    if not sizes:
        return ("N/A", "مفيش سلّم خط في DesignSpec.kt — القياس أعمى", stats, bad)
    ok = not bad
    return ("PASS" if ok else "FAIL",
            "%d مقاس بالإيد (%d على درجة أصلاً · %d يتقربوا · %d استثناء) · %d توكن برّه السلّم (%d يتقربوا · %d استثناء) · استثناءات %d/%d · %d نمط Material في %d موضع %s"
            % (len(lit), len(on_scale), len(snap), len(hard), len(off), len(tok_snap), len(tok_hard), used, EXC_MAX,
               len(typo), sum(typo.values()), "= سلّم تاني" if not wired else "(مقفولين بتعريف Typography واحد)"),
            stats, bad)


# ───────────────────────── A3 · قاموس واحد ─────────────────────────

def A3(view):
    """كلمة واحدة لكل مفهوم، على محورين ميكانيكيين بلا ذوق:
    (أ) **اسم الشاشة الواحدة**: العنوان في السجل لازم يطابق اسم البحث (واللي بيظهر في «بحث شامل»)،
        وإلا الشاشة ليها اسمين.
    (ب) **المصطلحات المحسومة** في GLOSSARY.tsv: مفهوم، الكلمة المعتمدة، والبدائل الممنوعة.
    """
    reg = rows(view, GLOSSARY)
    lits = []
    for rel in app_files(view):
        for s, i in arabic_literals(kcode(view, rel)):
            lits.append((rel, s))
    # (أ) اسم واحد للشاشة
    two_names, with_search = [], 0
    rel_s = APP + "/Screens.kt"
    if rel_s in view:
        t = kcode(view, rel_s)
        for m in re.finditer(r'\bScreenDef\(\s*"([^"]+)"\s*,\s*"([^"]+)"', t):
            sid, title = m.group(1), m.group(2)
            op = t.index("(", m.start())
            rest = args_of(t, op)
            sm = re.search(r'ScreenSearch\(\s*"[^"]+"\s*,\s*"([^"]+)"', rest)
            if not sm:
                continue
            with_search += 1
            if sm.group(1) != title:
                two_names.append("%s: «%s» في السجل و«%s» في البحث" % (sid, title, sm.group(1)))
    # (ب) المصطلحات الممنوعة
    concepts, banned_hits, per = 0, [], {}
    for r in reg:
        if len(r) < 3:
            continue
        concept, canonical = r[0], r[1]
        banned = [x for x in re.split(r"[,،]", r[2]) if x.strip()]
        concepts += 1
        n = 0
        for rel, s in lits:
            if any(b.strip() and b.strip() in s for b in banned):
                n += 1
                banned_hits.append("%s: «%s» بدل «%s»" % (os.path.basename(rel), s[:50], canonical))
        per[concept] = n
    bad = two_names + banned_hits
    stats = {"concepts": concepts, "banned_hits": len(banned_hits), "per_concept": per,
             "screens_with_search": with_search, "two_names": len(two_names),
             "ui_strings": len(lits)}
    ok = not bad
    return ("PASS" if ok else "FAIL",
            "%d شاشة باسمين من %d · %d مفهوم محسوم · %d نص بكلمة ممنوعة"
            % (len(two_names), with_search, concepts, len(banned_hits)),
            stats, bad)


# ───────────────────────── A4 · فعل بطل واحد ─────────────────────────

SCOPE_OPEN = re.compile(r"\b(if|when|for|forEach)\b|->\s*\{?$")


def cta_scope_signatures(t):
    """بصمة نطاق كل زرار ممتلئ في نص دالة: الشروط/الفروع/اللوبات اللي حواليه.

    النطاق بيتقري من الأقواس المعقوفة: كل `{` بيتفتح بنبذة من اللي قبله (`if (…)`, `when (…)`,
    `is X ->`, `forEach {`, أو بلوك عادي)، والبصمة = سلسلة النبذات المفتوحة عند موضع الزرار.
    """
    stack, out, labels = [], [], []
    i = 0
    n = len(t)
    # نمشي على النص مرة واحدة: نقفل/نفتح أقواس ونسجّل مواضع الأزرار.
    hits = [(m.start(), m.group(0)) for m in re.finditer(re.escape(CTA[0]), t)]
    hi = 0
    while i < n:
        ch = t[i]
        if ch == "{":
            pre = t[max(0, i - 90):i]
            lab = "block"
            m = None
            for m in re.finditer(r"\b(if|when|for|forEach)\b", pre):
                pass
            if m:
                lab = m.group(1) + ":" + re.sub(r"\s+", " ", pre[m.start():])[:40]
            elif "->" in pre:
                head = pre.rsplit("->", 1)[0].strip()
                last = (head.splitlines() or [""])[-1][-30:]
                lab = "branch:" + last
            stack.append(lab)
        elif ch == "}":
            if stack:
                stack.pop()
        while hi < len(hits) and hits[hi][0] <= i:
            out.append(tuple(stack))
            hi += 1
        i += 1
    while hi < len(hits):
        out.append(tuple(stack))
        hi += 1
    return out


# الفعل البطل = زرار ممتلئ. `ZadBottomAction` **مش** فعل: هو حاوية الـdock
# (`ZadHaptic.kt:140` → Column > Row > content)، فعدّه مع اللي جواه كان بيحسب
# الزرار الواحد اتنين — وبكده ٣ شاشات اتقال عليها «فعلين بيتنافسوا» وعندها زرار واحد.
CTA = ["ZadFilledButton("]


def spec_heroes(view):
    """الشاشات المسجّلة عبر SpecScreen: فعلها البطل هو `SpecBlock.Run` في SpecRegistry (label).
    من غير ده كل شاشات المواصفات بتتحسب «بلا فعل» وهي ليها زرار تنفيذ متولّد."""
    rel = APP + "/SpecRegistry.kt"
    out = {}
    if rel not in view:
        return out
    t = kcode(view, rel)
    for m in re.finditer(r'ScreenSpec\(\s*id\s*=\s*"([^"]+)"', t):
        sid = m.group(1)
        seg = t[m.start():m.start() + 6000]
        run = re.search(r'SpecBlock\.Run\(\s*"([^"]+)"', seg)
        if run:
            out[sid] = run.group(1)
    return out


def A4(view):
    """كل شاشة مسجّلة: فعل بطل واحد معلن في السجل، موجود في كودها، ومفيش فعل تاني بينافسه."""
    scr = screens(view)
    reg = {r[0]: r for r in rows(view, HERO) if r and not r[0].startswith("#")}
    fns = funcs(view)
    bad = []
    declared = 0
    competing = []
    specs = spec_heroes(view)
    competing_names = set()
    for sid, call in scr:
        r = reg.get(sid)
        # عدّ الأزرار الممتلئة **مع نطاقها**: زرّين في نطاقين مختلفين (حالة/حالة أو فرع/فرع)
        # عمرهم ما بيظهروا مع بعض، فمش بيتنافسوا. اللي بيتنافس هو اللي في نفس النطاق.
        sigs = cta_scope_signatures(call)
        for c in set(re.findall(r"(?<![\w.])([A-Z][A-Za-z0-9_]*)\s*\(", call)):
            body = fns.get(c)
            if body:
                sigs += [("in:" + c,) + x for x in cta_scope_signatures(body)]
        if sid in specs:
            sigs.append(("spec_run",))  # شاشة مواصفات: زرار التنفيذ بيتولد من SpecBlock.Run
        same_scope = len(sigs) - len(set(sigs))
        if same_scope > 0 and sid not in competing_names:
            competing_names.add(sid)
            competing.append(sid)
        if not r:
            bad.append("%s: مش معلن في %s" % (sid, HERO))
            continue
        hero = r[1] if len(r) > 1 else ""
        reason = r[2].strip() if len(r) > 2 else ""
        # التصنيفات اللي مش «فعل بطل»: قراءة · إعدادات/معلومات · مش محتاجة · فعل واحد سليم.
        # كلها لازم يكون معاها سبب مكتوب، وإلا بتتحسب ناقصة.
        if hero.startswith("one:") and reason:
            tag = hero[4:].strip()
            called = set(re.findall(r"(?<![\w.])([A-Z][A-Za-z0-9_]*)\s*\(", call))
            seen = (tag in call) or any(tag in (fns.get(c) or "") for c in called)
            if not seen:
                bad.append("%s: الفعل المعلن «%s» مش في كود الشاشة" % (sid, tag))
            else:
                declared += 1
            continue
        if hero in ("exempt", "read", "info", "one", "لا") and reason:
            declared += 1
            continue
        if hero == "competing":
            if sid not in competing_names:
                competing_names.add(sid)
                competing.append(sid)
            continue
        if not hero:
            bad.append("%s: صف بلا فعل" % sid)
            continue
        if hero not in call and not any(hero in (fns.get(c) or "") for c in
                                        set(re.findall(r"(?<![\w.])([A-Z][A-Za-z0-9_]*)\s*\(", call))):
            bad.append("%s: الفعل المعلن «%s» مش في كود الشاشة" % (sid, hero))
            continue
        declared += 1
    bad += ["فعلين بيتنافسوا: " + x for x in competing]
    undeclared = [x for x in bad if "مش معلن" in x or "صف بلا فعل" in x or "مش في كود" in x]
    stats = {"screens": len(scr), "declared": declared, "undeclared": len(undeclared),
             "competing": len(competing)}
    if not scr:
        return ("N/A", "مفيش شاشات مسجّلة — القياس أعمى", stats, bad)
    ok = not bad
    return ("PASS" if ok else "FAIL",
            "%d شاشة · %d مصنّفة (قراءة/معلومات/فعل واحد/بفعل بطل) · %d بلا تصنيف · %d فيها فعلين بيتنافسوا"
            % (len(scr), declared, len(undeclared), len(competing)),
            stats, bad)


# ───────────────────── A5 · مفيش طريق مسدود ─────────────────────

def A5(view):
    """الحالة الفاضية لازم يكون فيها خطوة تالية، والخطأ لازم يكون فيه حل (retry أو إصلاح).
    الاستثناء لازم يكون مكتوب في DEADEND_EXEMPT.tsv بسبب — وإلا بيتحسب."""
    exempt = {r[0]: r for r in rows(view, DEADEND)}
    empty, err, bad = 0, 0, []
    for rel in app_files(view):
        t = kcode(view, rel)
        for m in re.finditer(r"(?<![\w.])(ZadListState|ZadStateView|ZadStateMessage)\(", t):
            a = args_of(t, m.start() + len(m.group(1)))
            key = "%s:%s" % (os.path.basename(rel), m.group(1))
            has_empty = (m.group(1) == "ZadListState") or ("EMPTY" in a)
            has_err = ("error" in a) or ("ERROR" in a)
            has_action = any(k in a for k in ("emptyAction", "retry =", "action =")) and "null" not in a.split("emptyAction")[-1][:40]
            if has_empty:
                empty += 1
                if not has_action and key not in exempt:
                    bad.append("%s:%d حالة فاضية بلا خطوة تالية" % (os.path.basename(rel), lineno(t, m.start())))
            if has_err:
                err += 1
                if not has_action and key not in exempt:
                    bad.append("%s:%d خطأ بلا حل (retry/action)" % (os.path.basename(rel), lineno(t, m.start())))
    # المكوّن المشترك نفسه: EMPTY بيمرّر action = null؟
    zs = APP + "/ZadStates.kt"
    if zs in view:
        t = kcode(view, zs)
        m = re.search(r"ZadStateKind\.EMPTY\s*->\s*ZadStateMessage\((.*?)\n\s*\)", t, re.S)
        if m and re.search(r"action\s*=\s*null", m.group(1)):
            bad.append("ZadStates.kt: المكوّن المشترك بيمرّر action = null في EMPTY — كل حالة فاضية بلا فعل بالبناء")
    # هدف تنقّل حرفي مش مسجّل كشاشة = ضغطة بتروح لمكان فاضي: طريق مسدود من غير رسالة ولا رجوع.
    # (الاتجاه التاني — شاشة مسجّلة ومش موصولة — مقيس صفر بالبناء: الفهرس بيتبني من نفس السجل.)
    ids = set()
    for rel in app_files(view):
        src = kcode(view, rel)
        ids.update(re.findall(r'ScreenDef\(\s*"([^"]+)"', src))
        # 2026-12-12 (A5): الشاشات المسجّلة عبر `SpecRegistry.of("id")` هي `ScreenDef` كاملة
        # (`SpecRegistry.of` بترجّع `ScreenDef` من `BY_ID`)، وكانت بتتحسب «مش مسجّلة» —
        # فالبوابة كانت بتقول «الضغطة بتروح لمكان فاضي» وهي بتروح لشاشة حقيقية. `qibla` كانت الحالة الحية.
        ids.update(re.findall(r'SpecRegistry\.of\(\s*"([^"]+)"', src))
        # 2026-12-21 (A5): نفس الحالة بالحرف لشاشات بيانات المستخدم: `UserData.defs()` بتبني
        # `ScreenDef` لكل `UDSpec` (UserData.kt:213)، و`Showable.yes` بترجّعها في السجل. كانت
        # بتتحسب «مش مسجّلة» فالبوابة كانت تقول على `goals · b3Prio · program · health · tracker`
        # «الضغطة بتروح لمكان فاضي» وهي بتروح لشاشة سجل حقيقية.
        ids.update(re.findall(r'UDSpec\(\s*"([^"]+)"', src))
    nav = 0
    for rel in app_files(view):
        t = kcode(view, rel)
        for m in re.finditer(r'Nav\.go\(\s*"([^"]+)"', t):
            nav += 1
            if m.group(1) not in ids:
                bad.append("%s:%d هدف تنقّل «%s» مش مسجّل كشاشة — الضغطة بتروح لمكان فاضي"
                           % (os.path.basename(rel), lineno(t, m.start()), m.group(1)))
    stats = {"empty_states": empty, "error_states": err, "with_next_step": empty + err - len(bad),
             "nav_targets": nav, "screens_registered": len(ids), "violations": len(bad)}
    ok = not bad
    return ("PASS" if ok else "FAIL",
            "%d حالة فاضية · %d حالة خطأ · %d هدف تنقّل كلهم مسجّلين · %d مخالفة"
            % (empty, err, nav, len(bad)), stats, bad)


# ───────────────── A6 · إذن لحظة الحاجة ─────────────────

def A6(view):
    """كل طلب إذن: لازم يكون من فعل المستخدم (مش من LaunchedEffect عند الإقلاع)،
    وقبل الطلب نص عربي بيقول ليه."""
    sites, bad, with_reason_later = 0, [], 0
    for rel in app_files(view):
        t = kcode(view, rel)
        for m in re.finditer(r"\.launch\(\s*(?:NotificationGate\.PERMISSION|\"android\.permission\.[A-Z_]+\")", t):
            sites += 1
            before = t[max(0, m.start() - 1200):m.start()]
            startup = ("LaunchedEffect(" in before.split("fun ")[-1]) and not re.search(
                r"(onClick|onCheckedChange|onValueChange|onRequestForTest|askNotification\b\s*=)", before[-400:])
            if startup:
                bad.append("%s:%d الإذن مطلوب عند الإقلاع مش عند الحاجة"
                           % (os.path.basename(rel), lineno(t, m.start())))
            reason_before = [s for s, _ in arabic_literals(t[:m.start()])
                             if ("إذن" in s or "الإشعارات" in s or "صلاحية" in s)]
            reason_file = [s for s, _ in arabic_literals(t)
                           if ("إذن" in s or "الإشعارات" in s or "صلاحية" in s)]
            if not reason_file:
                bad.append("%s:%d مفيش سبب عربي مكتوب قبل الطلب (ولا في الملف)"
                           % (os.path.basename(rel), lineno(t, m.start())))
            elif not reason_before:
                with_reason_later += 1
    stats = {"request_sites": sites, "violations": len(bad), "reason_after_call_only": with_reason_later}
    if sites == 0:
        return ("N/A", "مفيش طلب إذن في الشجرة", stats, bad)
    ok = not bad
    return ("PASS" if ok else "FAIL", "%d طلب إذن · %d مخالفة" % (sites, len(bad)), stats, bad)


# ───────────────── A7 · رد فعل وحركة ─────────────────

ANIM = ["animateFloatAsState(", "animateDpAsState(", "animateColorAsState(", "Animatable(",
        "rememberInfiniteTransition(", "AnimatedVisibility(", "AnimatedContent(", "animateContentSize("]
LATENCY_TARGET_MS = 100


def A7(view):
    """الحركة: صفر أنيميشن بلا شرط إلغاء (لانهائي)، صفر مدة مكتوبة بالإيد،
    وزمن الاستجابة من آخر قياس في RESULTS/perf.json (p95 لكل الشاشات)."""
    stats = {"animations": 0, "infinite": 0, "hand_durations": 0,
             "latency_p95": None, "screens_measured": None, "over_target": None}
    bad = []
    for rel in app_files(view):
        t = kcode(view, rel)
        for name in ANIM:
            stats["animations"] += len(re.findall(re.escape(name), t))
        for m in re.finditer(r"rememberInfiniteTransition\(", t):
            stats["infinite"] += 1
            bad.append("%s:%d حركة لانهائية بلا شرط إلغاء" % (os.path.basename(rel), lineno(t, m.start())))
        for m in re.finditer(r"\b(?:tween|keyframes|snap)\s*\(\s*([0-9]+)\s*[,)]", t):
            stats["hand_durations"] += 1
            bad.append("%s:%d مدة مكتوبة بالإيد %sms"
                       % (os.path.basename(rel), lineno(t, m.start()), m.group(1)))
    # الحركة المقيسة على جهاز: `rig/MotionPerfTest` بيكتب motion.tsv،
    # و`tools/motion_publish.py <tsv> --device` بينشره في RESULTS/motion.json.
    # قبل 2026-12-12 البوابة كانت بتقرا perf.json بس (قياس JVM)، فحتى لو الجهاز قاس، A7 مكانتش هتشوفه.
    motion_device = False
    motion = {}
    if MOTION in view:
        try:
            m = json.loads(view[MOTION])
            motion = m.get("transitions") or {}
            motion_device = bool(m.get("device_measured")) and bool(motion)
            stats["motion_transitions"] = len(motion)
            stats["motion_device_measured"] = bool(m.get("device_measured"))
            stats["motion_measured_at"] = m.get("measured_at")
            if motion_device:
                worst = max(motion.items(), key=lambda kv: kv[1].get("p95_ms", 0))
                stats["motion_worst_id"] = worst[0]
                stats["motion_p95_worst"] = worst[1].get("p95_ms")
                if worst[1].get("p95_ms", 0) > LATENCY_TARGET_MS:
                    bad.append("انتقال %s p95 = %sms > %dms على جهاز"
                               % (worst[0], worst[1].get("p95_ms"), LATENCY_TARGET_MS))
        except Exception as e:
            bad.append("motion.json مش مقروء: %s" % e.__class__.__name__)
    device = False
    if PERF in view:
        try:
            d = json.loads(view[PERF])
            device = bool(d.get("device_measured"))
            stats["latency_p95"] = d.get("screen_ms_p95")
            stats["screens_measured"] = d.get("screens_measured")
            stats["device_measured"] = d.get("device_measured")
            top = [x for x in (d.get("top5") or []) if x.get("ms", 0) > LATENCY_TARGET_MS]
            stats["over_target"] = len(top)
            # 2026-12-12: قياس JVM مش قياس أداء. الرقم بيتكتب، بس البوابة بتبقى «غير مقيسة»
            # لحد ما يجي قياس من جهاز (device_measured=true). مش PASS ومش FAIL.
            if d.get("screen_ms_p95") and d["screen_ms_p95"] > LATENCY_TARGET_MS and device:
                bad.append("p95 = %sms > %dms على %s شاشة (%s)"
                           % (d["screen_ms_p95"], LATENCY_TARGET_MS, d.get("screens_measured"),
                              d.get("measured_at")))
        except Exception as e:  # قياس مش مقروء = مش مقيس
            bad.append("perf.json مش مقروء: %s" % e.__class__.__name__)
    else:
        bad.append("مفيش RESULTS/perf.json — الزمن غير مقيس")
    # الحركة الثابتة بتتقاس على الشجرة (لانهائي/مدة بالإيد) — والزمن بيتقاس على جهاز.
    # عيب ثابت في الحركة = FAIL حتى لو الزمن مش مقيس (المسبار ما يبقاش أعمى).
    if bad:
        return ("FAIL",
                "%d حركة · %d لانهائية · %d مدة بالإيد — والزمن %s"
                % (stats["animations"], stats["infinite"], stats["hand_durations"],
                   "غير مقيس على جهاز" if not device else "مقيس على جهاز"),
                stats, bad)
    if not device and not motion_device:
        stats["latency_measured_on"] = "JVM (أول رسم) — مش جهاز"
        return ("N/A",
                "%d حركة · %d لانهائية · %d مدة بالإيد · الزمن **غير مقيس على جهاز** (JVM أول رسم: p95 %sms / %s شاشة)"
                % (stats["animations"], stats["infinite"], stats["hand_durations"],
                   stats["latency_p95"], stats["screens_measured"]),
                stats, bad)
    ok = not bad
    if motion_device:
        return ("PASS" if ok else "FAIL",
                "%d حركة · %d لانهائية · %d مدة بالإيد · %d انتقال مقيس على جهاز · أسوأ p95 = %sms (%s)"
                % (stats["animations"], stats["infinite"], stats["hand_durations"],
                   len(motion), stats.get("motion_p95_worst"), stats.get("motion_worst_id")),
                stats, bad)
    return ("PASS" if ok else "FAIL",
            "%d حركة · %d لانهائية · %d مدة بالإيد · p95 %sms على %s شاشة (جهاز)"
            % (stats["animations"], stats["infinite"], stats["hand_durations"],
               stats["latency_p95"], stats["screens_measured"]),
            stats, bad)


# ───────────────── A8 · الوصول ─────────────────

def A8(view):
    """كل أيقونة ليها وصف، صفر contentDescription = null، صفر نص بمقاس dp ثابت (مش بيكبر مع النظام)،
    وكل دور خط له سقف تكبير."""
    icons, no_desc, cd_null, fixed_text = 0, 0, 0, 0
    bad = []
    for rel in app_files(view):
        t = kcode(view, rel)
        for name in ("IconV2", "ZadIconSlot"):
            for m in re.finditer(r"(?<![\w])" + name + r"\(", t):
                if t[max(0, m.start() - 5):m.start()].endswith("fun "):
                    continue
                icons += 1
                a = args_of(t, m.start() + len(name))
                if not re.search(r"desc\s*=", a):
                    no_desc += 1
                    bad.append("%s:%d أيقونة بلا وصف" % (os.path.basename(rel), lineno(t, m.start())))
        for m in re.finditer(r"contentDescription\s*=\s*null", t):
            cd_null += 1
            bad.append("%s:%d contentDescription = null" % (os.path.basename(rel), lineno(t, m.start())))
        for m in re.finditer(r"fontSize\s*=\s*dpx\(", t):
            fixed_text += 1
            bad.append("%s:%d نص بمقاس dp ثابت (مش بيكبر مع إعدادات النظام)"
                       % (os.path.basename(rel), lineno(t, m.start())))
    caps = 0
    rel = APP + "/DesignSpec.kt"
    if rel in view:
        m = re.search(r"TYPE_SCALE_CAP\s*=\s*floatArrayOf\((.*?)\)", kcode(view, rel), re.S)
        if m:
            caps = len([x for x in m.group(1).split(",") if x.strip()])
    if caps != ROLE_COUNT:
        bad.append("سقوف تكبير الخط %d مش %d دور" % (caps, ROLE_COUNT))
    stats = {"icon_calls": icons, "without_desc": no_desc, "cd_null": cd_null,
             "fixed_dp_text": fixed_text, "role_caps": caps}
    if icons == 0:
        return ("N/A", "مفيش نداءات أيقونة — القياس أعمى", stats, bad)
    ok = not bad
    return ("PASS" if ok else "FAIL",
            "%d أيقونة · %d بلا وصف · %d contentDescription=null · %d نص بمقاس ثابت · %d/%d دور مسقوف"
            % (icons, no_desc, cd_null, fixed_text, caps, ROLE_COUNT), stats, bad)


GATES = [
    ("A1", "لمس ٤٤×٤٤ لكل هدف", A1),
    ("A2", "خط واحد بمقاسات من سلّم واحد", A2),
    ("A3", "قاموس واحد: كلمة واحدة لكل مفهوم", A3),
    ("A4", "فعل بطل واحد لكل شاشة", A4),
    ("A5", "مفيش طريق مسدود", A5),
    ("A6", "إذن لحظة الحاجة بسبب مكتوب", A6),
    ("A7", "رد فعل ≤١٠٠ مللي وحركة بتتقطع", A7),
    ("A8", "الوصول: خط بيكبر ووصف لكل أيقونة", A8),
]

# الكاناري: كل عطل مزروع في نفس العرض النصّي اللي البوابة بتقيس عليه.
CANARY = {
    "A1": ("append", APP + "/CanaryPress.kt",
           'package com.zadmuslim.app2\n\n@Composable\nprivate fun canaryPlainPress() { Box(Modifier.clickable(onClick = { })) { Text("كاناري") } }\n'),
    "A2": ("append", APP + "/AdhkarScreen.kt",
           '\n@Composable\nprivate fun canaryHandSize() { Text("كاناري", fontSize = 13.sp) }\n'),
    "A3": ("append", APP + "/Screens.kt",
           '\nval canaryTwoNames = ScreenDef("canary_two", "الاسم الأول", { "كاناري" }, search = ScreenSearch("canary", "الاسم التاني")) { Text("كاناري") }\n'),
    # عطلين في نفس القاعدة: شاشة بلا فعل، وشاشة بفعلين ممتلئين **في نفس النطاق** (بيتنافسوا فعلاً).
    "A4": ("append", APP + "/Screens.kt",
           '\nval canaryNoHero = ScreenDef("canary_no_hero", "كاناري", { "كاناري" }) { Text("بلا فعل") }\n'
           'val canaryTwoCta = ScreenDef("canary_two_cta", "كاناري ٢", { "كاناري" }) { Column { ZadFilledButton({ }) { Text("أ") }; ZadFilledButton({ }) { Text("ب") } } }\n'),
    "A5": ("append", APP + "/Books.kt",
           '\n@Composable\nprivate fun canaryDeadEnd() { ZadListState(count = 0) { } }\n'),
    "A6": ("append", APP + "/AdhkarScreen.kt",
           '\n@Composable\nprivate fun canaryStartupPerm() { LaunchedEffect(Unit) { askNotif.launch("android.permission.POST_NOTIFICATIONS") } }\n'),
    "A7": ("append", APP + "/AdhkarScreen.kt",
           '\n@Composable\nprivate fun canaryInfinite() { val t = rememberInfiniteTransition(); animateFloatAsState(1f, tween(999)) }\n'),
    "A8": ("append", APP + "/AdhkarScreen.kt",
           '\n@Composable\nprivate fun canaryIcon() { IconV2(VIcon.HOME, Color.Red) }\n'),
}


def inject(view, rel, text):
    v = dict(view)
    v[rel] = v.get(rel, "") + text
    return v


def inject_canary(view, spec):
    """(نوع، ملف، نص) أو (replace، ملف، قديم، جديد)."""
    if spec[0] == "replace":
        _, rel, old, new = spec
        v = dict(view)
        v[rel] = v.get(rel, "").replace(old, new, 1)
        return v
    _, rel, text = spec
    return inject(view, rel, text)


def run(root, only=None):
    view = load(root)
    out = []
    for gid, name, fn in GATES:
        if only and gid not in only:
            continue
        verdict, summary, stats, bad = fn(view)
        out.append({"id": gid, "name": name, "verdict": verdict, "summary": summary,
                    "stats": stats, "violations": bad[:40], "violation_count": len(bad)})
    return out


def selftest(root):
    view = load(root)
    rc = 0
    print("كاناري: كل بوابة لازم تمسك العطل المزروع (تقلب FAIL أو يزيد عدّ المخالفات)\n")
    for gid, name, fn in GATES:
        v0, s0, _, b0 = fn(view)
        v1, s1, _, b1 = fn(inject_canary(view, CANARY[gid]))
        caught = (v1 == "FAIL") and (len(b1) > len(b0) or v0 != "FAIL")
        print("%-3s %-38s نظيف=%-4s (%d) · مزروع=%-4s (%d) · %s"
              % (gid, name[:38], v0, len(b0), v1, len(b1), "PASS" if caught else "FAIL"))
        if not caught:
            rc = 1
            print("    العطل المزروع عدّى — البوابة دي مش بوابة")
    return rc


def main(argv):
    if not argv or argv[0].startswith("--"):
        print(__doc__)
        return 2
    root = argv[0]
    rest = argv[1:]
    if "--selftest" in rest:
        return selftest(root)
    only = None
    if "--commit" in rest:
        globals()["FORCED_SHA"] = rest[rest.index("--commit") + 1]
    if "--only" in rest:
        only = {x.strip().upper() for x in rest[rest.index("--only") + 1].split(",")}
    res = run(root, only)
    width = max(len(r["summary"]) for r in res) if res else 0
    print("%-3s %-34s %-5s %s" % ("#", "القاعدة", "", "القياس @ %s" % short_sha(root)))
    for r in res:
        print("%-3s %-34s %-5s %s" % (r["id"], r["name"][:34], r["verdict"], r["summary"]))
        for b in r["violations"][:6]:
            print("      · %s" % b)
        if r["violation_count"] > 6:
            print("      … +%d" % (r["violation_count"] - 6))
    if "--ratchet" in rest:
        base = {}
        bp = os.path.join(root, BASELINE)
        if os.path.isfile(bp):
            for line in rd(bp).splitlines():
                if "=" in line and not line.strip().startswith("#"):
                    k, v = line.split("=", 1)
                    try:
                        base[k.strip()] = int(v.split("#")[0].strip())
                    except ValueError:
                        pass
        worse = []
        print("\nراتشيت (ممنوع يزيد، مسموح يقل):")
        for r in res:
            cur = r["violation_count"]
            b = base.get(r["id"])
            if r["verdict"] == "N/A":
                # قاعدة غير مقيسة مش صفر: متتحسبش «قل»، ومتتحسبش نجاح في الراتشيت.
                print("  %s: غير مقيس — مش صفر ومش داخل الراتشيت (خط الأساس %s)" % (r["id"], b))
                continue
            mark = "—" if b is None else ("قل" if cur < b else ("ثابت" if cur == b else "زاد"))
            print("  %s: %d %s (خط الأساس %s)" % (r["id"], cur, mark, b))
            if b is not None and cur > b:
                worse.append("%s %d>%d" % (r["id"], cur, b))
        if worse:
            print("  زيادة: " + " · ".join(worse))
            return 1
    if "--json" in rest:
        os.makedirs(os.path.join(root, "RESULTS"), exist_ok=True)
        p = os.path.join(root, "RESULTS", "apple8.json")
        with open(p, "w", encoding="utf-8") as f:
            json.dump({"commit": short_sha(root), "gates": res}, f, ensure_ascii=False, indent=2)
        print("\nكتب: %s" % p)
    return 0 if all(r["verdict"] in ("PASS", "N/A") for r in res) else 1


def short_sha(root):
    """الرقم ما يمشيش بلا شجرته (MEASUREMENT_RULES §١)."""
    if globals().get("FORCED_SHA"):
        return globals()["FORCED_SHA"]
    try:
        import subprocess
        return subprocess.check_output(["git", "-C", root, "rev-parse", "--short", "HEAD"],
                                       stderr=subprocess.DEVNULL).decode().strip()
    except Exception:
        return "بلا-git"


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
