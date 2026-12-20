#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""spec_scan — جدول مواصفات البيانات لكل شاشة مسجّلة، مقروء من الكود نفسه.

كل صف بيجاوب على أربعة أسئلة، وكل إجابة ليها دليل في الكود:
  screen  الـid المسجّل في `ScreenDef(...)`
  source  البروب (نص حرفي من السطر) + الكومبوزابل اللي الجسم بينادي عليه بأرجه وملفها وسطرها
  fields  مفاتيح النصوص اللي الشاشة/الكومبوزابل بيقراها فعلًا (`["k"]` · `.get("k")`)
  empty   أول حالة فراغ معلنة. **لو مش واضحة، بتتكتب «غير مقيس» بسببها — مش بتتخمّن.**

مفيش صف بيتكتب من غير مصدر: الشاشة اللي جسمها مش بيوصل لدالة موجودة في الشجرة بتتطبع
في قايمة «مش واضح» وبتتساب بره الجدول.

الاستعمال:
    python3 tools/spec_scan.py .          # يكتب tools/SCREEN_SPECS.tsv
    python3 tools/spec_scan.py . --dry    # يطبع بس
"""
import os
import re
import sys

REG = "app/src/main/java/com/zadmuslim/app2/Screens.kt"
MAX_INNER_LINES = 220          # قد إيه ندخل جوه الكومبوزابل — أطول من كده بيخلط كود شاشة تانية
WRAPPERS = {"ZadGlassPage", "ZadScreen", "Column", "Row", "Box", "LazyColumn", "LazyRow",
            "Surface", "Scaffold", "MaterialTheme", "Card", "Spacer", "Text", "Icon",
            "Item", "remember", "rememberSaveable", "Modifier"}


def _fun_index(root):
    """اسم كل fun/كومبوزابل في الشجرة → (ملف نسبي، رقم السطر). app/src/main الأول دايماً.

    ترتيب المشي مهم: `tools/preview` فيها نسخ عرض لنفس الأسماء، وكانت بتسبق الملف
    الحقيقي فتسجّل مصدر غلط (mushaf → tools/preview/V2Preview.kt بدل QuranScreens.kt).
    """
    out = {}
    files = []
    for base, _dirs, fs in os.walk(root):
        b = base.replace("\\", "/")
        if "/build" in b or "/src/test" in b or b.endswith("/tools") or "/tools/" in b + "/":
            continue
        for f in fs:
            if f.endswith(".kt"):
                files.append(os.path.join(base, f))
    files.sort(key=lambda q: (0 if "/app/src/main/" in q.replace("\\", "/") else 1, q))
    for p in files:
        rel = os.path.relpath(p, root)
        try:
            lines = open(p, encoding="utf-8").read().splitlines()
        except Exception:
            continue
        for i, ln in enumerate(lines, 1):
            m = re.search(r'\bfun\s+(?:[A-Za-z_][\w.]*\.)?([A-Za-z_]\w*)\s*\(', ln)
            if not m:
                # كومبوزابل معرّف كخاصية مش كدالة: val DeedsScreen: @Composable () -> Unit = {
                m = re.search(r'\bval\s+([A-Z]\w*)\s*(?::\s*@Composable[^=]*)?=', ln)
            if m and m.group(1) not in out:
                out[m.group(1)] = (rel, i)
    return out


def _fun_body(path, line_no, limit=MAX_INNER_LINES):
    """جسم دالة، محدود بـlimit سطر، وواقف عند أول تعريف fun تاني — عشان ما نخلطش شاشة بشاشة."""
    try:
        lines = open(path, encoding="utf-8").read().splitlines()
    except Exception:
        return ""
    depth, started, paren, out = 0, False, 0, []
    for ln in lines[max(0, line_no - 1):]:
        if out and re.match(r'\s*(?:@Composable\s*)?(?:private\s+|internal\s+|public\s+)?fun\s+', ln):
            break
        out.append(ln)
        for c in ln:
            if not started:
                # 2026-12-11 (fix): قيم البارامترات الافتراضية فيها أقواس معقوفة (`onDone: () -> Unit = {},`).
                # العدّ كان بيعتبرها جسم الدالة ويقف عندها، فجسم الكومبوزابل كان بيتقرا سطرين بس.
                # بنعدّ الأقواس المستديرة الأول، وجسم الدالة هو أول `{` برّه الأقواس المستديرة.
                if c == "(":
                    paren += 1
                elif c == ")":
                    paren -= 1
                elif c == "{" and paren <= 0:
                    started = True
                    depth = 1
            else:
                if c == "{":
                    depth += 1
                elif c == "}":
                    depth -= 1
        if started and depth <= 0:
            break
        if len(out) >= limit:
            break
    return "\n".join(out)


_PAIRS = {"{": "}", "(": ")", "[": "]"}


def _skip_string(t, j):
    """j على علامة تنصيص افتتاحية → أول علامة بعد النص. بيفهم ${...} جوه النص."""
    j += 1
    while j < len(t):
        c = t[j]
        if c == "\\":
            j += 2
            continue
        if c == '"':
            return j + 1
        if c == "$" and j + 1 < len(t) and t[j + 1] == "{":
            k = _match(t, j + 1)
            if k < 0:
                return len(t)
            j = k + 1
            continue
        j += 1
    return j


def _match(t, i):
    """i على قوس افتتاحي → مكان القوس اللي بيقفله. بيتخطى النصوص والتعليقات."""
    stack = [_PAIRS[t[i]]]
    j = i + 1
    while j < len(t):
        c = t[j]
        if c == '"':
            j = _skip_string(t, j)
            continue
        if c == "'":
            k = j + 1
            while k < len(t) and t[k] != "'":
                k += 2 if t[k] == "\\" else 1
            j = k + 1
            continue
        if c == "/" and j + 1 < len(t) and t[j + 1] == "/":
            k = t.find("\n", j)
            j = len(t) if k < 0 else k
            continue
        if c == "/" and j + 1 < len(t) and t[j + 1] == "*":
            k = t.find("*/", j + 2)
            j = len(t) if k < 0 else k + 2
            continue
        if c in _PAIRS:
            stack.append(_PAIRS[c])
        elif stack and c == stack[-1]:
            stack.pop()
            if not stack:
                return j
        j += 1
    return -1


def _split_args(t):
    """يقسم وسائط ScreenDef على الفواصل من المستوى الأعلى (الأقواس والنصوص محسوبة)."""
    out, start, j = [], 0, 0
    while j < len(t):
        c = t[j]
        if c == '"':
            j = _skip_string(t, j)
            continue
        if c in _PAIRS:
            k = _match(t, j)
            j = (k + 1) if k >= 0 else len(t)
            continue
        if c == ",":
            out.append(t[start:j])
            start = j + 1
        j += 1
    out.append(t[start:])
    return out


def _unquote(a):
    a = a.strip()
    m = re.match(r'^"((?:[^"\\]|\\.)*)"$', a)
    return m.group(1) if m else a


def _parse_screens(text):
    """كل ScreenDef في الملف — متعدد الأسطر مسموح: البروب بلوك والجسم بلوك اللي بعد القوس."""
    out = []
    for m in re.finditer(r'\bScreenDef\s*\(', text):
        if text[max(0, m.start() - 6):m.start()].strip().endswith("class"):
            continue  # تعريف الكلاس نفسه مش شاشة
        op = text.index("(", m.start())
        cl = _match(text, op)
        if cl < 0:
            continue
        args = _split_args(text[op + 1:cl])
        if len(args) < 3:
            continue
        sid, title = _unquote(args[0]), _unquote(args[1])
        probe = args[2].strip()
        if probe.startswith("{"):
            k = _match(probe, 0)
            probe = probe[1:k] if k > 0 else probe[1:]
        body = ""
        j = cl + 1
        while j < len(text) and text[j] in " \t\r\n":
            j += 1
        if j < len(text) and text[j] == "{":
            k = _match(text, j)
            body = text[j + 1:k] if k > 0 else text[j + 1:]
        out.append((sid, title, probe, body))
    return out


def _keys(text, cap=8):
    out = []
    # مفاتيح مقروءة فعلًا: فهرس نصي · .get("k") · ودوال الوصول المعروفة اللي بتاخد اسم المفتاح
    for pat in (r'\["([A-Za-z0-9_\-\.]+)"\]', r'\.get\(\s*"([A-Za-z0-9_\-\.]+)"',
                r'firstText\(\s*[\w.\[\]"$]+\s*,\s*"([A-Za-z0-9_\-\.]+)"',
                r'\.book\(\s*"([A-Za-z0-9_\-\.]+)"',
                r'(?:index|volumes)\(\s*[\w.]+\s*,\s*"([A-Za-z0-9_\-\.]+)"'):
        for m in re.finditer(pat, text):
            k = m.group(1)
            if k not in out:
                out.append(k)
    return out[:cap]


def _files(text):
    out = []
    for m in re.finditer(r'"(data/[^"]+\.js)"', text):
        if m.group(1) not in out:
            out.append(m.group(1))
    return out


def _empty_state(screen_body, inner_txt, composables):
    """حالة فراغ معلنة بنص حرفي، وإلا «غير مقيس» بسببها."""
    m = re.search(r'\?\:\s*"([^"]{2,60})"', screen_body)
    if m:
        return m.group(1).strip()
    if inner_txt:
        lines = inner_txt.splitlines()
        for i, ln in enumerate(lines):
            if "isEmpty()" in ln or "isEmpty (" in ln:
                for j in range(i, min(i + 3, len(lines))):
                    for mm in re.finditer(r'"([^"]{2,60})"', lines[j]):
                        lit = mm.group(1).strip()
                        # «empty» و«null» مفاتيح كود، مش نص للمستخدم
                        if re.fullmatch(r'[A-Za-z0-9_\-\.]+', lit):
                            continue
                        return lit
                return "شرط فراغ في الجسم (isEmpty) من غير نص بديل — الفراغ بيترسم فاضي"
        m = re.search(r'\?\:\s*"([^"]{2,60})"', inner_txt)
        if m:
            return m.group(1).strip()
    # نصوص بديل المستخدم: موجودة حرفيًا في كود الشاشة، بس مش مربوطة بشرط isEmpty.
    # بنقول إنها «نص بديل في الكود» ومش بنسميها «حالة فراغ معلنة» — الفرق بين الاتنين مهم.
    MARKERS = ("لا يوجد", "مفيش", "فاضي", "اختر", "اكتب ", "غير متاح", "تعذّر", "لم يتم", "ابدأ")
    for ln in (inner_txt or "").splitlines():
        for mm in re.finditer(r'"([^"]{4,70})"', ln):
            lit = mm.group(1).strip()
            if re.fullmatch(r'[A-Za-z0-9_\-\.\s]+', lit):
                continue
            if any(k in lit for k in MARKERS):
                return 'نص بديل في الكود: "%s"' % lit
    who = " · ".join(composables) if composables else "جسم الشاشة"
    return "غير مقيس: حالة الفراغ جوه %s — مش معلنة في أول %d سطر" % (who, MAX_INNER_LINES)


def scan(root):
    reg = os.path.join(root, REG)
    if not os.path.isfile(reg):
        return None, [], "مفيش %s" % REG
    defs = _fun_index(root)
    rows, unclear = [], []
    for sid, title, probe, body in _parse_screens(open(reg, encoding="utf-8").read()):
        calls = []
        for m in re.finditer(r'\b([A-Z][A-Za-z0-9_]*)\(([^()]*)\)', body):
            name = m.group(1)
            if name in defs and name not in WRAPPERS and name not in [c[0] for c in calls]:
                calls.append((name, m.group(2).strip()))
        src, inner = [], []
        probe_txt = probe.strip()
        if probe_txt and not re.fullmatch(r'"[^"]*"', probe_txt):
            src.append(probe_txt)
        for name, args in calls:
            rel, ln = defs[name]
            call = "%s(%s)" % (name, args) if args else name + "()"
            src.append("%s في %s:%d" % (call, rel, ln))
            inner.append(_fun_body(os.path.join(root, rel), ln))
        inner_txt = "\n".join(inner)
        f = _files(probe + " " + body + " " + inner_txt)
        if f:
            src.append("ملفات: " + " · ".join(f))
        if not src:
            # رسالة الرفض لازم تقول السبب بالظبط، مش «مش واضح» — وإلا كل دور بيضيع في التخمين
            seen = [m.group(1) for m in re.finditer(r'\b([A-Z][A-Za-z0-9_]*)\(', body)]
            miss = [c for c in seen if c not in defs and c not in WRAPPERS]
            why = []
            why.append("البروب: " + (probe_txt[:70] if probe_txt else "(فاضي)"))
            why.append("الجسم: " + (body.strip()[:70] if body.strip() else "(فاضي)"))
            if miss:
                why.append("بينادي %s ومش لاقيهم في الشجرة (%d دالة مفهرسة)"
                           % (" · ".join(sorted(set(miss))[:4]), len(defs)))
            else:
                why.append("مفيش نداء كومبوزابل في الجسم (%d دالة مفهرسة)" % len(defs))
            unclear.append("%s (%s) — %s" % (sid, title, " · ".join(why)))
            continue
        # الحقول من الشاشة نفسها بس (البروب + جسم السطر) — جوّه الكومبوزابل بيتقرا بمفاتيح
        # مش دايماً حقول معروضة، ودخولنا جواه كان بيضيف مفاتيح مش حقول
        fields = _keys(probe)
        rows.append((sid, " · ".join(src), " · ".join(fields) if fields else "—",
                     _empty_state(body, inner_txt, [c[0] for c in calls])))
    # 2026-12-14 (عطل مقيس): الملف كان بيطلع صفوف لشاشات **مش مسجّلة** — الجدول بيوصف شاشة
    # مش موجودة في السجل، فـG83 بتقول «صفوف لشاشات مش مسجّلة». الفلتر على السجل نفسه.
    try:
        import importlib.util as _iu2
        _sp2 = _iu2.spec_from_file_location("_g2", os.path.join(root, "tools", "gates.py"))
        _g2 = _iu2.module_from_spec(_sp2)
        _sys_path = list(sys.path)
        sys.path.insert(0, os.path.join(root, "tools"))
        sys.path.insert(0, os.path.join(root, "tools", "gate"))
        _sp2.loader.exec_module(_g2)
        registered = set(_g2._screen_ids(root))
        sys.path[:] = _sys_path
        dropped = [r[0] for r in rows if r[0] not in registered]
        rows = [r for r in rows if r[0] in registered]
        if dropped:
            print("# شال %d صف لشاشة مش مسجّلة: %s" % (len(dropped), dropped[:6]))
    except Exception as e:  # noqa: BLE001
        print("# ⚠️ فلتر السجل مش اشتغل (%s) — الصفوف زي ما هي" % e)
    return rows, unclear, ""


def _flat(t):
    """عمود واحد في سطر واحد: البروب متعدد الأسطر بيتحوّل لسطر، وإلا الصف بيتقسم."""
    return " · ".join(x.strip() for x in t.replace("\t", " ").splitlines() if x.strip())


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "."
    # 2026-12-12: كان `--dry` هو اللي بيمنع الكتابة، يعني **التشغيل العادي بيكتب**.
    # الحادثة: تشغيل واحد من غير أي فلاج كتب SPEC_BASELINE = 1 مكان 75 وSCREEN_SPECS.tsv = 121 صف.
    # قاعدة: الفعل الخطير محتاج كلمة صريحة، مش فلاج افتراضي. القراءة هي الافتراضي.
    write = "--write" in sys.argv
    dry = not write
    rows, unclear, err = scan(root)
    if err:
        print(err)
        return 2
    print("# شاشات بمواصفة=%d · مش واضحة=%d" % (len(rows), len(unclear)))
    for r in rows:
        print(" · ".join(r))
    if unclear:
        print("# مش واضح (مسيبة بره الجدول):")
        for u in unclear:
            print("  " + u)
    if dry:
        print("# DRY — مفيش كتابة. للكتابة: --write")
        return 0
    out = os.path.join(root, "tools", "SCREEN_SPECS.tsv")
    with open(out, "w", encoding="utf-8") as f:
        f.write("# مواصفات بيانات الشاشات — مولّدة بـtools/spec_scan.py من الكود، متعدّلش بإيدك\n")
        f.write("# source = البروب + الكومبوزابل اللي الشاشة بتناديه (ملف:سطر) · fields = مفاتيح نصوص بتتقرا فعلًا\n")
        f.write("# empty = حالة فراغ معلنة · «نص بديل في الكود» = نص موجود بس مش مربوط بشرط · «غير مقيس» = مفيش دليل\n")
        f.write("screen\tsource\tspec\tfields\tempty\n")
        for sid, src, fields, empty in rows:
            f.write("%s\t%s\tspec\t%s\t%s\n"
                    % (sid, _flat(src), _flat(fields), _flat(empty)))
    print("# كتبت %s (%d صف)" % (out, len(rows)))
    # 2026-12-14 (عطل مقيس · G83): كان بيكتب عدد «مش واضح» (صفر) في حين إن «اليدوي» عند G83
    # = الشاشات المسجّلة اللي **مالهاش صف** في الجدول (٧١). رقمين لمعنيين مختلفين، والسقف بيطلع صفر
    # والباقي يعدّي على الفاضي. السقف بقى بنفس تعريف G83: مسجّلة − ليها صف.
    base = os.path.join(root, "tools", "SPEC_BASELINE.txt")
    try:
        sys.path.insert(0, os.path.join(root, "tools"))
        import importlib.util as _iu
        _sp = _iu.spec_from_file_location("_g", os.path.join(root, "tools", "gates.py"))
        _g = _iu.module_from_spec(_sp)
        sys.path.insert(0, os.path.join(root, "tools", "gate"))
        _sp.loader.exec_module(_g)
        registered = set(_g._screen_ids(root))
    except Exception as e:  # noqa: BLE001
        print("# ⛔ مش قادر أقرا الشاشات المسجّلة (%s) — السقف مش هيتكتب" % e)
        return 3
    have = {r[0] for r in rows}
    manual = sorted(registered - have)
    with open(base, "w", encoding="utf-8") as f:
        f.write("%d\n" % len(manual))
    print("# كتبت %s (=%d) · المسجّلة=%d · ليها صف=%d · يدوي=%d %s"
          % (base, len(manual), len(registered), len(registered & have), len(manual), manual[:6]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
