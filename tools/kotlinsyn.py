#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""kotlinsyn — **فحص صياغة** لملفات كوتلن. **مش ترجمة، ومش بديل عن مترجم.**

⚠️ اللي بيقيسه: صياغة · أقواس · علامات اقتباس · تعليقات مفتوحة · معامل في أول سطر · أرقام عربية في الكود ·
   صف TSV ملزوق (٤ تابات أو أكتر في سطر) · صف مبتور (آخر سطر بينتهي بتاب) ·
   قالب نصي باسم ملزوق (`"$ringWidthdp"` = `$ringWidth` + "dp"، والاسم الطويل مش معرَّف ⇒ Unresolved reference).
⚠️ اللي **مابيقيسهوش**: مرجع مش موجود · نوع غلط · اسم پارامتر غلط · `when` ناقص · استيراد · توقيع.
⇒ **`broken=0` معناها: مفيش خطأ صياغة — مش: الملف بيترجم.** أداة بتطمّن أكتر من اللي بتقيس أخطر من أداة غايبة.

ليه موجود: عطلين وقّفوا الشجرة في نفس اليوم، والاتنين من نوع واحد — ملف كوتلن **مش بيترجم**
والكاتب ماكانش عنده مترجم:
  ١) `SelfCheckScreen.kt` — معامل `+` في أول سطر **بره أقواس** ⇒ كوتلن يقراه `unaryPlus`.
  ٢) `BackupCoverageTest.kt` — سلسلة خام بتنتهي بعلامة اقتباس زيادة (علامة رابعة بعد المُغلِّق)
     ⇒ علامة معلّقة، وكوتلن مش بيترجمه.
الاتنين الفحص ده بيمسكهم. والاتنين ماكانوش هيوصلوا لو كل تسليم عدّى عليه.

الاستخدام:
  python3 tools/kotlinsyn.py --tree . --check          # كل .kt في git ls-files
  python3 tools/kotlinsyn.py --files a.kt,b.kt         # ملفات محددة (مراجعة تسليم)
  python3 tools/kotlinsyn.py --selftest                # ست كانوارى + ملف سليم

الخروج: 0 نضيف · 2 فيه ملف مكسور · 3 استخدام غلط · 4 فحص مسكش الكاناري بتاعه (الفحص يتشال).

**القاعدة (WORK_ENV ١٣):** ملف كوتلن مايتسلّمش قبل الفحص التركيبي، **والفحص مش ترجمة** —
اللي مش بيمسكه: مرجع مش موجود · نوع غلط · اسم بارامتر غلط · `when` ناقص · استيراد · توقيع.
"""
import re
import argparse, os, subprocess, sys

CHECKS = ["state", "balance", "operator", "arabic", "tabs_row", "tab_end", "template"]



def _quote_run(text, i):
    """عدد علامات الاقتباس المتتالية من الموضع i."""
    j = i
    while j < len(text) and text[j] == '"':
        j += 1
    return j - i


def _scan(text):
    """ماسح واحد بيرجّع: مشاكل + عمق الأقواس في بداية كل سطر + هل السطر بيبدأ في كود
    + عدّ التابات **في الكود** لكل سطر (التاب جوّه سلسلة أو تعليق مش عيب)."""
    problems = []
    code_tabs = {}
    line_depth = {1: 0}
    line_in_code = {1: True}
    i, n = 0, len(text)
    stack = []          # line | block | raw | str | chr | tpl
    par = br = tpl = 0
    line = 1
    while i < n:
        c = text[i]
        nx = text[i + 1] if i + 1 < n else ''
        if c == '\n':
            line += 1
            line_depth[line] = par
            line_in_code[line] = not stack
        if not stack:
            if c == '/' and nx == '/':
                stack.append('line'); i += 2; continue
            if c == '/' and nx == '*':
                stack.append('block'); i += 2; continue
            if text[i:i + 3] == '"""':
                # الفتح ٣ علامات بالظبط؛ أي علامة زيادة بعدهم محتوى.
                stack.append('raw'); i += 3
                extra = _quote_run(text, i)
                if extra:
                    i += extra
                continue
            if c == '"':
                stack.append('str'); i += 1; continue
            if c == "'":
                stack.append('chr'); i += 1; continue
            if c == '\t':
                code_tabs[line] = code_tabs.get(line, 0) + 1
            if '\u0660' <= c <= '\u0669':
                problems.append(("arabic", line, "أرقام عربية في كود"))
            if c == '(':
                par += 1
            elif c == ')':
                par -= 1
                if par < 0:
                    problems.append(("balance", line, "قوس قافل زيادة"))
                    par = 0
            elif c == '{':
                br += 1
            elif c == '}':
                br -= 1
                if br < 0:
                    problems.append(("balance", line, "قوس معقوف قافل زيادة"))
                    br = 0
            i += 1
            continue
        top = stack[-1]
        if top == 'line':
            if c == '\n':
                stack.pop()
            i += 1
            continue
        if top == 'block':
            if c == '*' and nx == '/':
                stack.pop(); i += 2
            else:
                i += 1
            continue
        if top == 'raw':
            run = _quote_run(text, i)
            if run >= 3:
                # آخر ٣ علامات هي المُغلِّق، واللي قبلهم محتوى — ده سلوك كوتلن مع """".
                stack.pop(); i += run
            else:
                i += 1
            continue
        if top == 'chr':
            if c == '\\':
                i += 2; continue
            if c == "'":
                stack.pop()
            i += 1
            continue
        if top == 'str':
            if c == '\\':
                i += 2; continue
            if c == '$' and nx == '{':
                stack.append('tpl'); tpl = 0; i += 2; continue
            if c == '"':
                stack.pop()
            i += 1
            continue
        # tpl
        if c == '{':
            tpl += 1
        elif c == '}':
            if tpl == 0:
                stack.pop()
            else:
                tpl -= 1
        i += 1
    if stack:
        problems.append(("state", line, "حالة مفتوحة في آخر الملف: " + ",".join(stack)))
    if par:
        problems.append(("balance", line, "أقواس دائرية غير مغلقة: %d" % par))
    if br:
        problems.append(("balance", line, "أقواس معقوفة غير مغلقة: %d" % br))
    return problems, line_depth, line_in_code, code_tabs


def check_text(text):
    problems, depth, in_code, code_tabs = _scan(text)
    for ln, raw in enumerate(text.split("\n"), 1):
        s = raw.strip()
        # ٣) معامل ثنائي في أول سطر بره أي قوس: كوتلن بيقراه عامل أحادي على تعبير جديد.
        if s[:1] in ('+',) or s.startswith('&&') or s.startswith('||'):
            rest = s[1:].strip() if s[:1] == '+' else s[2:].strip()
            if rest and depth.get(ln, 0) == 0:
                problems.append(("operator", ln, "معامل ثنائي في أول سطر بره أقواس"))
    # ٤) صف TSV ملزوق في ملف كوتلن: ٤ تابات أو أكتر في سطر = صف أعمدة، مش كود.
    #    مقيس ٢٠٢٦-١٢-١٢: ملف واحد على الشجرة (الباج نفسه) · صفر إيجابية كاذبة على ٧٦٩ ملف.
    for ln in sorted(code_tabs):
        if code_tabs[ln] >= 4:
            problems.append(("tabs_row", ln, "٤ تابات أو أكتر في الكود (%d تاب) — صف TSV ملزوق في ملف كوتلن"
                             % code_tabs[ln]))
    # ٥) تاب في آخر سطر مش فاضي = صف مبتور: السطر الأخير اتقصّ نصّه.
    _lines = text.split("\n")
    _last = 0
    for _i, _l in enumerate(_lines, 1):
        if _l.strip():
            _last = _i
    if _last and _lines[_last - 1].rstrip("\r").endswith("\t") and code_tabs.get(_last):
        problems.append(("tab_end", _last, "آخر سطر مش فاضي بينتهي بتاب — صف مبتور"))
    # ٦) قالب نصي باسم مش معرَّف، لكنه = اسم معرَّف + لاحقة ملزوقة: `"$ringWidthdp"` = `$ringWidth` + "dp".
    #    كوتلن بياخد **أطول** اسم، فالمتغيّر اللي الكاتب قصده مش موجود ⇒ Unresolved reference،
    #    والمترجم هو اللي بيمسكها مش البوابات. مقيس ٢٠٢٦-١٢-١٢: خطأين في HomeRingGeometryTest.kt
    #    عدّوا ١٤٤ بوابة ووقّفهم المترجم بعد الدفع.
    #    الفحص ضيّق بقصد: بيعلم **بس** لو الاسم الملزوق = اسم معرَّف في نفس الملف + لاحقة معروفة،
    #    فمش بيعلم على خاصية من كائن تاني ولا على اسم من scope برّه الملف.
    decl = set(re.findall(r'\b(?:val|var|fun|class|object|const)\s+([A-Za-z_][A-Za-z0-9_]*)', text))
    decl |= set(re.findall(r'\b([A-Za-z_][A-Za-z0-9_]*)\s*:', text))
    decl |= set(re.findall(r'\b([A-Za-z_][A-Za-z0-9_]*)\s*=[^=]', text))
    for ln, raw in enumerate(text.split("\n"), 1):
        st = raw.strip()
        if '"' not in raw or st.startswith(("//", "*", "/*")):
            continue
        for m in re.finditer(r'(?<!\$)\$([A-Za-z_][A-Za-z0-9_]*)', raw):
            name = m.group(1)
            if name in decl:
                continue
            for suf in ("dp", "px", "sp", "ms", "Dp", "Px", "Sp", "Ms"):
                base = name[:-len(suf)] if name.endswith(suf) else ""
                if base and base in decl:
                    problems.append(("template", ln,
                                     "قالب نصي `$%s` مش معرَّف — الأغلب `$%s` + \"%s\": اكتب `${%s}%s`"
                                     % (name, base, suf, base, suf)))
                    break
    return problems


def git_files(tree):
    try:
        out = subprocess.run(["git", "-C", tree, "ls-files", "*.kt"],
                             capture_output=True, text=True, timeout=120)
    except Exception as e:  # noqa: BLE001
        raise SystemExit("مش قادر أقرا git ls-files: %s" % (e,))
    if out.returncode != 0:
        raise SystemExit("git ls-files فشل: " + (out.stderr or "").strip()[:200])
    return [f for f in out.stdout.splitlines() if f.endswith(".kt")]


def worktree_files(tree):
    """كل .kt في الشجرة — **مش بس المتتبَّع**. الملف الجديد في پاتش لسه مش متتبَّع،
    و`git ls-files` مابيشوفوش: أداة بتقول «0 مكسور» وهي ماشافتش الملف = تطمين كذّاب."""
    out = []
    for dirpath, dirnames, filenames in os.walk(tree):
        dirnames[:] = [d for d in dirnames if d not in (".git", "build", ".gradle", ".idea")]
        for f in filenames:
            if f.endswith(".kt"):
                out.append(os.path.relpath(os.path.join(dirpath, f), tree))
    return sorted(out)


def run_check(tree, files=None):
    tracked = set(git_files(tree)) if not files else set()
    paths = files if files else worktree_files(tree)
    broken = 0
    for rel in paths:
        p = rel if os.path.isabs(rel) else os.path.join(tree, rel)
        if not os.path.isfile(p):
            print("SKIP %s — الملف مش موجود" % rel)
            continue
        with open(p, encoding="utf-8", errors="replace") as f:
            text = f.read()
        probs = check_text(text)
        if probs:
            broken += 1
            for kind, ln, msg in probs[:6]:
                print("FAIL %s:%d [%s] %s" % (rel, ln, kind, msg))
    _un = [p for p in paths if tracked and p not in tracked]
    print("# ملاحظة: فحص صياغة فقط — مش مرجع ولا نوع ولا استيراد. broken=0 تعني «مفيش خطأ صياغة».")
    print("KOTLINSYN files=%d broken=%d tracked=%d untracked=%d%s" % (
        len(paths), broken, len(tracked), len(_un), (" [" + ", ".join(_un[:5]) + "]") if _un else ""))
    return 0 if broken == 0 else 2


CANARIES = {
    # كل كاناري: (نص الملف, الفحوص اللي لازم تمسكه, الفحوص اللي ممنوع تمسكها)
    "state": ('object A {\n    val s = "نص مفتوح\n}\n', ["state"], []),
    "balance": ('object B {\n    fun f( {\n    }\n}\n', ["balance"], []),
    "operator": ('object C {\n    val x = "a"\n        + "b"\n}\n', ["operator"], []),
    "arabic": ('object D {\n    val n = ٣\n}\n', ["arabic"], []),
    # صف ٦ أعمدة ملزوق في آخر الملف: ٥ تابات، وآخر عمود فاضي ⇒ لازم يمسك **الاتنين**
    "tabs_row": ('object E {\n    val x = 1\n}\nأ\tب\tج\tد\tهـ\t\n', ["tabs_row", "tab_end"], []),
    # تاب واحد في آخر سطر: آخر عمود مبتور ⇒ يمسك tab_end **بس** (مش tabs_row)
    "tab_end": ('object F {\n    val x = 1\n}\t\n', ["tab_end"], ["tabs_row"]),
    # كاناري ٢٠٢٦-١٢-١٢: `"$ringWidthdp"` = `$ringWidth` + "dp" — كوتلن بياخد أطول اسم ⇒ Unresolved reference،
    # وعدّت ١٤٤ بوابة ووقّفها المترجم. الفحص بيعلم على الملزوق بس، ومش بيعلم على اسم من scope برّه الملف.
    "template": (
        'package p\nfun f(ringWidth: Float) {\n    val s = "x $ringWidthdp y"\n    val ok = "x ${ringWidth}dp"\n'
        '    val out = "x $unknownThingdp"\n    println(s + ok + out)\n}\n',
        ["template"],
        ["balance", "operator", "state"],
    ),
}
# ملف سليم فيه الحالتين اللي بيوقعوا الفحص في الغلط: معامل في أول سطر **جوّه قوس**،
# وسلسلة خام بتنتهي بعلامة اقتباس (٤ علامات = محتوى + مُغلِّق) — الاتنين قانونيين في كوتلن.
# وفيه تاب جوّه سلسلة خام (صف TSV في بيانات اختبار) — مش عيب، ومامسوكش.
_Q4 = chr(34) * 4
CLEAN = (
    'object Clean {\n'
    '    val s = "نص"\n'
    '    val x = "a" +\n'
    '        "b"\n'
    '    // ٣ في تعليق عادي\n'
    '    val y = 3\n'
    '    val tsv = """a\tb\tc\td\te\tf"""\n'
    '    val r = Regex("""x\\\\(([a-z]+)' + _Q4 + ')\n'
    '    fun f() = listOf(\n'
    '        1,\n'
    '        2,\n'
    '    )\n'
    '}\n'
)


def selftest():
    ok = True
    for name, spec in CANARIES.items():
        text, need, forbid = (list(spec) + [[], []])[:3]
        caught = {k for k, _, _ in check_text(text)}
        miss = [k for k in need if k not in caught]
        extra = [k for k in forbid if k in caught]
        if miss:
            print("CANARY-MISSED %s — الفحص %s مامسكش الكاناري بتاعه ⇒ الفحص يتشال" % (name, ",".join(miss)))
            ok = False
        elif extra:
            print("CANARY-BLEED %s — مسك فحص تاني مش بتاعه: %s ⇒ كاناري مش مستقل" % (name, ",".join(extra)))
            ok = False
        else:
            print("CANARY-OK %s — مسك %s%s" % (name, ",".join(need),
                                              (" · مامسكش " + ",".join(forbid)) if forbid else ""))
    if check_text(CLEAN):
        print("CANARY-FALSE-POSITIVE — ملف سليم اتقال عليه مكسور: %s" % (check_text(CLEAN),))
        ok = False
    else:
        print("CANARY-OK clean — الملف السليم عدّى")
    return 0 if ok else 4


def main():
    ap = argparse.ArgumentParser(add_help=True)
    ap.add_argument("--tree", default=".")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--files", default="")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    if a.files:
        return run_check(a.tree, [f.strip() for f in a.files.split(",") if f.strip()])
    if a.check or True:
        return run_check(a.tree)


if __name__ == "__main__":
    sys.exit(main())
