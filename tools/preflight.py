#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""فحص ما قبل الدفع — الأصناف اللي خلّت الشجرة ما تتبنيش ٦ مرات في 2026-12-12.

كل فحص هنا اتعمل لأنه حصل فعلًا وكسر رن كامل:
  P1  `+` في أول سطر والسطر اللي قبله مش منتهي بعامل  → RepairPass:47 · RepairScreen:185
  P2  `by mutableStateOf/remember/animate*` بلا getValue/setValue → PaperTone:39
  P3  Int/Long بيتعدّى لدالة بتاخد Float/String            → COVER_CHIP_RADIUS_DP · COVER_CHIP_INK
  P4  `.toPx()` برّه Density scope                        → BookCover:414
  P5  علامات تعارض دمج                                    → Guard.kt · RepairPass.kt
  P6  ملف صفر بايت                                        → qurt20.lzma
  P7  `Name.Member` وMember مش معرّف في `Name`             → Themes22.ALL · DesignTokens.AYAH_TEXT_SP

الاستخدام:  python3 tools/preflight.py [--root .] [--selftest]
كود الخروج: 0 = نضيف · 1 = فيه BLOCK · 2 = استخدام غلط
WARN ما بيوقفش الدفع؛ BLOCK بيوقفه.
"""
import argparse
import glob
import os
import re
import sys

KT_GLOBALS = ("app/src/main/java", "core/src/main/kotlin", "app/src/test/java")
SKIP = ("/build/", "/.git/", "/__pycache__/")
BIN_OPS = ("+", "-", "*", "/", "%", "&&", "||", "=", "(", ",", "?:", "==", "!=", ">", "<", "&", "|", "->", "{", "[")


def kt_files(root):
    out = []
    for d in KT_GLOBALS:
        out += glob.glob(os.path.join(root, d, "**", "*.kt"), recursive=True)
    return [p for p in out if not any(s in p.replace("\\", "/") for s in SKIP)]


def read(p):
    try:
        return open(p, encoding="utf-8", errors="replace").read()
    except OSError:
        return ""


# ---------- P1 ----------
def _open_depth(text):
    """عمق الأقواس المفتوحة اللي لسه ما اتقفلتش في النص (بلا نصوص)."""
    depth = 0
    instr = False
    esc = False
    for ch in text:
        if esc:
            esc = False
            continue
        if ch == "\\":
            esc = True
            continue
        if ch == '"':
            instr = not instr
            continue
        if instr:
            continue
        if ch in "([{":
            depth += 1
        elif ch in ")]}":
            depth -= 1
    return depth


def _open_paren_depth(text):
    """عمق `(` و`[` اللي لسه مفتوحين في النص (بلا نصوص). `{` مش محسوب — انظر P1."""
    depth = 0
    instr = False
    esc = False
    for ch in text:
        if esc:
            esc = False
            continue
        if ch == "\\":
            esc = True
            continue
        if ch == '"':
            instr = not instr
            continue
        if instr:
            continue
        if ch in "([":
            depth += 1
        elif ch in ")]":
            depth -= 1
    return depth


def p1_leading_plus(files):
    hits = []
    for p in files:
        lines = read(p).splitlines()
        for i in range(1, len(lines)):
            cur, prev = lines[i], lines[i - 1].strip()
            if not re.match(r'^\s*\+\s*"', cur):
                continue
            if prev.endswith(BIN_OPS):
                continue  # التعبير مكمّل — سليم
            # أو السطر اللي قبله جوّه قوس/قائمة مفتوحة: التعبير مكمّل برضه.
            # (النسخة الأولى ما كانتش بتحسب دي، فطلعت ٣ إنذارات كاذبة على الشجرة.)
            # 2026-12-13 (كاناري B.kt كان بيفلت): العمق كان بيعدّ `{` كمان، وأي كود جوّه دالة
            # أو كلاس عمقه > 0 دايمًا ⇒ P1 كانت ميتة على كل الكود الحقيقي. الأقواس اللي فعلاً
            # بتكمّل التعبير هي `(` و`[` بس؛ `{` بيفتح جسم دالة/كلاس والجملة بتنتهي عادي جوّاه.
            if _open_paren_depth("".join(lines[:i])) > 0:
                continue
            hits.append("%s:%d  %s" % (os.path.relpath(p), i + 1, cur.strip()[:60]))
    return hits


# ---------- P2 ----------
DELEGATE = re.compile(r"\bby\s+(mutableStateOf|remember|rememberSaveable|animate[A-Za-z]*|derivedStateOf)\b")


def p2_delegates(files):
    hits = []
    for p in files:
        txt = read(p)
        if not DELEGATE.search(txt):
            continue
        if "import androidx.compose.runtime.*" in txt:
            continue
        has_get = "import androidx.compose.runtime.getValue" in txt
        has_set = "import androidx.compose.runtime.setValue" in txt
        needs_set = re.search(r"\bvar\s+\w+\s+by\s+(mutableStateOf|remember|rememberSaveable)", txt)
        if not has_get or (needs_set and not has_set):
            missing = []
            if not has_get:
                missing.append("getValue")
            if needs_set and not has_set:
                missing.append("setValue")
            hits.append("%s  ناقص import: %s" % (os.path.relpath(p), " + ".join(missing)))
    return hits


# ---------- P3 ----------
SIG = re.compile(r"fun\s+(\w+)\s*\(([^)]*)\)")
PARAM = re.compile(r"(\w+)\s*:\s*(Float|Double|String|Int|Long)")
CONST = re.compile(r"const val\s+(\w+)\s*(?::\s*(Int|Long|Float|Double|String))?\s*=\s*([^;\n]+)")
VAL = re.compile(r"\bval\s+(\w+)\s*:\s*(Int|Long|Float|Double|String)\b")


def p3_types(files):
    texts = {p: read(p) for p in files}
    sigs, consts = {}, {}
    for p, t in texts.items():
        for m in SIG.finditer(t):
            name = m.group(1)
            for pm in PARAM.finditer(m.group(2)):
                sigs.setdefault(name, {})[pm.group(1)] = pm.group(2)
        for m in CONST.finditer(t):
            name, typ, val = m.group(1), m.group(2), m.group(3).strip()
            if typ:
                consts[name] = typ
            elif re.fullmatch(r"-?\d+", val):
                consts[name] = "Int"
            elif re.fullmatch(r"-?\d+[fF]", val):
                consts[name] = "Float"
            elif re.fullmatch(r"-?\d+[lL]", val):
                consts[name] = "Long"
        for m in VAL.finditer(t):
            consts.setdefault(m.group(1), m.group(2))
    hits = []
    for p, t in texts.items():
        for fname, params in sigs.items():
            for argname, want in params.items():
                if want not in ("Float", "String"):
                    continue
                for m in re.finditer(r"\b%s\s*\(\s*([A-Za-z_][\w.]*)" % re.escape(fname), t):
                    arg = m.group(1).split(".")[-1]
                    got = consts.get(arg)
                    if got and got != want and {got, want} <= {"Int", "Long", "Float", "Double", "String"}:
                        line = t[:m.start()].count("\n") + 1
                        hits.append("%s:%d  %s(%s) — %s هو %s والدالة بتاخد %s"
                                    % (os.path.relpath(p), line, fname, arg, arg, got, want))
    return hits


# ---------- P4 ----------
def p4_todp(files):
    hits = []
    for p in files:
        for i, line in enumerate(read(p).splitlines(), 1):
            if ".toPx()" not in line:
                continue
            if any(k in line for k in ("LocalDensity", "Density", "with(", "density.")):
                continue
            hits.append("%s:%d  %s" % (os.path.relpath(p), i, line.strip()[:70]))
    return hits


# ---------- P5 ----------
def p5_markers(files):
    hits = []
    for p in files:
        for i, line in enumerate(read(p).splitlines(), 1):
            if line.startswith(("<<<<<<<", ">>>>>>>", "|||||||")):
                hits.append("%s:%d  %s" % (os.path.relpath(p), i, line[:40]))
    return hits


# ---------- P6 ----------
def p6_empty(root):
    hits = []
    for base in ("app/src/main/assets",):
        for dirpath, dirnames, filenames in os.walk(os.path.join(root, base)):
            for n in filenames:
                f = os.path.join(dirpath, n)
                if os.path.getsize(f) == 0:
                    hits.append("%s — ٠ بايت" % os.path.relpath(f, root))
    return hits


# ---------- P7 ----------
OBJ = re.compile(r"^(?:internal |private |public )?(?:object|class)\s+(\w+)", re.M)
MEMBER = re.compile(r"^\s{0,8}(?:@\w+\s+)?(?:(?:private|internal|public|override|const|lateinit|inline|suspend)\s+)*"
                    r"(?:val|var|fun|class|object)\s+(\w+)", re.M)


def _code_mask(text):
    """قناع على طول النص: True = كود حقيقي، False = تعليق أو نص.

    ليه: P7 كانت بتعدّ `Guard.kt` في تعليق كأنه `Guard.kt` عضو ناقص، و`"..."` كأنه كود.
    ولما اتصلحت الفلترة القديمة (اللي كانت بتدوّر على اسم العضو في الملف كله) ظهر ٢١٠ إنذار
    كاذب كله من تعليقات فيها أسماء ملفات (Guard.kt · MushafFlow.kt) — بوابة بتفشل دايمًا ميتة.
    """
    n = len(text)
    m = bytearray(n)
    i = 0
    while i < n:
        c = text[i]
        if c == "/" and i + 1 < n and text[i + 1] == "/":
            while i < n and text[i] != "\n":
                i += 1
            continue
        if c == "/" and i + 1 < n and text[i + 1] == "*":
            i += 2
            while i + 1 < n and not (text[i] == "*" and text[i + 1] == "/"):
                i += 1
            i += 2
            continue
        if c == '"':
            if text.startswith('"""', i):
                i += 3
                while i + 2 < n and not text.startswith('"""', i):
                    i += 1
                i += 3
                continue
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == '"':
                    i += 1
                    break
                i += 1
            continue
        if c == "'":
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == "'":
                    i += 1
                    break
                i += 1
            continue
        m[i] = 1
        i += 1
    return m


IDENT = re.compile(r"[A-Za-z_]\w*")


STDLIB = {'let', 'run', 'apply', 'also', 'takeIf', 'takeUnless', 'toString', 'equals',
          'hashCode', 'copy', 'iterator', 'invoke', 'compareTo', 'component1', 'component2'}


def p7_members(files):
    """`Obj.Member` والاسم Member مش متعرّف في أي مكان في الشجرة.

    تاريخ البوابة (كل نسخة اتولدت من عطل حقيقي):
    · النسخة ١: استخراج أعضاء بمستوى واحد ⇒ ١٦٥٦ إنذار كاذب (Guard.safe · Assets.oi).
    · النسخة ٢: البحث `\bMember\b` في ملف الكائن ⇒ **الاستخدام نفسه** بيطابق ⇒ البوابة ميتة
      (كاناري I.kt: `object Themes22 { val SPEC = 1 }` و`Themes22.ALL` عدّت نضيفة).
    · النسخة ٣ (هنا): التعريف = الاسم ظاهر في **أي** ملف كوتلن في الشجرة **ككود** (مش تعليق/نص)
      وغير مسبوق بنقطة. النطاق بقى الشجرة كلها مش ملف الكائن، لأن العضو ممكن يكون متعرّف في
      ملف تاني (AdhanPrefs.voice مثلًا) — النطاق الضيّق هو اللي ولّد الإنذارات الكاذبة.
    """
    texts = {p: read(p) for p in files}
    masks = {p: _code_mask(t) for p, t in texts.items()}
    declared = set()
    for p, t in texts.items():
        m = masks[p]
        for mm in IDENT.finditer(t):
            if not m[mm.start()]:
                continue
            j = mm.start() - 1
            while j >= 0 and t[j] in " \t":
                j -= 1
            if j >= 0 and t[j] == ".":
                # 2026-12-13: الامتداد `var Obj.member` / `fun Obj.member` تعريف كمان مش استخدام.
                # من غير السطر ده الشجرة كلها بتطلع 10 انذارات كاذبة (Assets.worldZ03).
                if not re.search(r"\b(?:val|var|fun)\s+(?:<[^>]*>\s*)?[A-Z]\w*$", t[:j]):
                    continue
            declared.add(mm.group(0))
    objs = set()
    for p, t in texts.items():
        m = masks[p]
        for mm in OBJ.finditer(t):
            if m[mm.start(1)]:
                objs.add(mm.group(1))
    hits = []
    for p, t in texts.items():
        m = masks[p]
        for mm in re.finditer(r"\b([A-Z]\w*)\.([A-Za-z_]\w*)\b", t):
            if not m[mm.start()]:
                continue
            obj, mem = mm.group(1), mm.group(2)
            # 2026-12-13: أعضاء المكتبة القياسية (PrayerSettings.let) مش أعضاء الشجرة.
            if obj not in objs or mem in declared or mem in STDLIB:
                continue
            line = t[:mm.start()].count("\n") + 1
            hits.append("%s:%d  %s.%s — %s مش متعرّف في الشجرة" % (os.path.relpath(p), line, obj, mem, mem))
    return sorted(set(hits))


def selftest():
    import tempfile
    ok = True

    def run(name, body, expect, check):
        # كل حالة في شجرة لوحدها — وإلا الـfixture اللي فشل بيعدّي على الحالة اللي بعده.
        root = tempfile.mkdtemp(prefix="preflight.")
        src = os.path.join(root, "app/src/main/java/com/zadmuslim/app2")
        os.makedirs(src, exist_ok=True)
        p = os.path.join(src, name)
        open(p, "w", encoding="utf-8").write(body)
        files = kt_files(root)
        got = check(files) if check not in (p6_empty,) else check(root)
        hit = bool(got)
        print(("SELFTEST OK  " if hit == expect else "SELFTEST FAIL") + "  %s ⇒ %s" % (name, "BLOCK" if hit else "نضيف"))
        return hit == expect

    ok &= run("A.kt", 'fun f() {\n    val s = "a" +\n        "b"\n}\n', False, p1_leading_plus)
    ok &= run("B.kt", 'fun g() {\n    val s = "a"\n        + "b"\n}\n', True, p1_leading_plus)
    ok &= run("C.kt", 'object O {\n    var x by mutableStateOf(1)\n}\n', True, p2_delegates)
    ok &= run("D.kt", 'import androidx.compose.runtime.getValue\nimport androidx.compose.runtime.setValue\nobject O2 {\n    var x by mutableStateOf(1)\n}\n', False, p2_delegates)
    ok &= run("E.kt", 'const val K = 999\nfun dpx(v: Float) = v\nfun use() = dpx(K)\n', True, p3_types)
    ok &= run("F.kt", 'fun draw() {\n    val px = d.toPx()\n}\n', True, p4_todp)
    ok &= run("G.kt", 'fun draw2() {\n    val px = with(LocalDensity.current) { d.toPx() }\n}\n', False, p4_todp)
    ok &= run("H.kt", 'fun h() {\n    val z = 1\n<<<<<<< ours\n}\n', True, p5_markers)
    ok &= run("I.kt", 'object Themes22 {\n    val SPEC = 1\n}\nfun u() = Themes22.ALL\n', True, p7_members)
    ok &= run("J.kt", 'object Themes23 {\n    val SPEC = 1\n}\nfun u2() = Themes23.SPEC\n', False, p7_members)
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    files = kt_files(a.root)
    if not files:
        print("preflight: مفيش ملفات كوتلن — مفيش قياس")
        return 2
    checks = [
        ("P1", "BLOCK", "+ في أول سطر والسطر اللي قبله مش منتهي بعامل", p1_leading_plus(files)),
        ("P2", "BLOCK", "by-delegate بلا getValue/setValue", p2_delegates(files)),
        ("P3", "WARN", "Int/Long بيتعدّى لدالة بتاخد Float/String", p3_types(files)),
        ("P4", "WARN", ".toPx() برّه Density scope", p4_todp(files)),
        ("P5", "BLOCK", "علامات تعارض", p5_markers(files)),
        ("P6", "BLOCK", "ملف صفر بايت", p6_empty(a.root)),
        # 2026-12-13: P7 بقت WARN مش BLOCK مؤقتًا — النسخة ٣ بتطلّع ١٠ إشارات على الشجرة،
        # منها إشارة كاذبة مؤكدة (PrayerSettings.let — دالة مكتبة قياسية). العشرة دول
        # محتاجين فرز واحد واحد؛ ولحد ما يتفرزوا، البوابة بتقولهم بصوت عالي ومبتوقفش الدفع.
        # (النسخة ٢ كانت BLOCK لكنها ميتة: ١٦٥٦ إنذار كاذب ⇒ صفر إشارة حقيقية.)
        ("P7", "WARN", "Name.Member وMember مش معرّف", p7_members(files)),
    ]
    blocks = 0
    for code, level, title, hits in checks:
        if not hits:
            print("%s OK    %s" % (code, title))
            continue
        print("%s %-5s %s — %d" % (code, level, title, len(hits)))
        for h in hits[:12]:
            print("      %s" % h)
        if len(hits) > 12:
            print("      … و%d غيرهم" % (len(hits) - 12))
        if level == "BLOCK":
            blocks += 1
    print("PREFLIGHT: %s · %d ملف كوتلن" % ("BLOCK" if blocks else "PASS", len(files)))
    return 1 if blocks else 0


if __name__ == "__main__":
    sys.exit(main())
