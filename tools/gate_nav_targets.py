#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G160 — أهداف التنقّل: كل عنصر تفاعلي في الشجرة لازم يكون له onClick، وonClick لازم يوصل لشاشة مسجّلة.

**ليه بوابة (قرار main 2026-12-12):** محمد قال «أهم حاجة تتأكد إن الزراير كلها متوصلة». مفيش بوابة
كانت بتقيس ده: `G111` بتقيس إن الشاشة ليها محتوى، `G125` بتقيس إن التعريف له مستهلك، ومحدش بيسأل
«الزر بيعمل حاجة لما يتداس؟».

**التعريفات بالمعادلة (مش قايمة أسماء مبعثرة):**
  · **ملف مفحوص** = كل `*.kt` تحت `app/src/main` (بلا `/src/test/` وبلا `/build/`، بـrealpath ضد الازدواج).
  · **نداء تفاعلي** = نداء لأي كومبوننت `onClick` بتاعه **إلزامي**: إما كومبوننت Compose معروف
    (`Button`/`TextButton`/`IconButton`/`Switch`/`Checkbox`/`RadioButton`/`MenuItem`…)، أو أي دالة
    معرّفة في الشجرة نفسها عندها پاراميتر `onClick:` **بلا قيمة افتراضية**. القايمة الثانية هي اللي
    بتخلي `Btn`/`Row` المخصّصة تتدخل العدّاد من غير ما حد يكتب اسمها هنا.
  · **بلا onClick** = نداء من دول ومعمول من غير پاراميتر `onClick`.
  · **onClick فاضي** = `onClick = { }` أو `onClick = {}` أو جسم منزوع التعليقات فاضي، وكذلك
    `Modifier.clickable { }` بجسم فاضي.
  · **هدف نصي مش مسجّل** = نص صريح جوّه جسم الـonClick بيتنادى بيه `go`/`nav`/`navigate`/`route`/`push`
    ومش موجود في الشاشات المسجّلة (`gates.g111_state` — نفس المصدر بتاع G111، مش نسخة تانية).
  · **غير مقيس** = جسم الـonClick فيه كود بس مفيش نص هدف صريح (هدف محسوب/متغيّر/مرجع دالة).
    بيتعدّ ويتكتب سببه، ومش بيتحسب لا PASS ولا FAIL.

**العدّاد اللي بيرجع صفر على شجرة فاضية = FAIL، مش PASS.** وكمان لو عدد الـ`onClick` اللي السكامر
صنّفهم أقل من عدد الـ`onClick` الموجود في الشجرة ⇒ فيه حاجة عدّت عليه ⇒ FAIL. بوابة بتشوف ٢٢ من ١٦٢ بتكذب.
"""
import glob
import importlib.util
import os
import re

NAME = "أهداف التنقّل: كل زر بيوصل — صفر بلا onClick وصفر onClick فاضي وصفر هدف ميت"

HERE = os.path.dirname(os.path.abspath(__file__))

# كومبوننتس Compose اللي `onClick` عندها إلزامي (مفيش قيمة افتراضية في الـAPI).
_REQUIRED = (
    "Button", "TextButton", "OutlinedButton", "IconButton", "FilledTonalButton", "ElevatedButton",
    "FloatingActionButton", "ExtendedFloatingActionButton", "Switch", "Checkbox", "RadioButton",
    "DropdownMenuItem", "MenuItem", "FilterChip", "AssistChip", "InputChip", "SuggestionChip",
    "Tab", "NavigationBarItem", "NavigationRailItem", "BottomNavigationItem",
)
_NAV_CALL = re.compile(r'\b(?:go|nav|navigate|route|push)\s*\(\s*"([^"]+)"')
_ONCLICK_SET = re.compile(r'\bonClick\s*=')
_CLICKABLE = re.compile(r'\.clickable\s*(?:\([^()]*\))?\s*\{')


def _code(text):
    """نفس تنزيع التعليقات المستخدم في بقية الأدوات — مصدر واحد."""
    try:
        import integration_map as _im
        # strip_comments مش code_only: code_only بيفرّغ النصوص الحرفية، والهدف النصي
        # لـNav.go("x") هو اللي البوابة بتقيسه — لو اتمسح، البوابة بتشوف صفر هدف ميت وهي عمياء.
        return _im.strip_comments(text)
    except Exception:
        t = re.sub(r'/\*.*?\*/', ' ', text, flags=re.S)
        return re.sub(r'//[^\n]*', '', t)


def _files(root):
    out, seen = [], set()
    for p in glob.glob(os.path.join(root, "app", "src", "main", "**", "*.kt"), recursive=True):
        rp = os.path.realpath(p)
        if rp in seen or "/build/" in rp.replace("\\", "/") or "/src/test/" in rp.replace("\\", "/"):
            continue
        seen.add(rp)
        out.append(p)
    return sorted(out)


def _block(text, i):
    """جسم الأقواس اللي يبدأ عند `i` (لو `text[i] == '{'` أو `'('`)."""
    open_c = text[i]
    close_c = "}" if open_c == "{" else ")"
    depth, j = 1, i + 1
    while j < len(text) and depth:
        if text[j] == open_c:
            depth += 1
        elif text[j] == close_c:
            depth -= 1
        j += 1
    return text[i + 1:j - 1] if depth == 0 else text[i + 1:]


def _onclick_at_top(args):
    """موضع ما بعد `=` لأول `onClick` على عمق صفر جوّه الأقواس.

    من غير العمق، نداء خارجي (Row/Btn) بيشوف `onClick` بتاع الزر اللي جوّه ويتحسب هو كمان —
    فسايت واحد بيتعدّ مرتين والعدّاد بيكبر على الفاضي.
    """
    depth, i = 0, 0
    while i < len(args):
        c = args[i]
        if c in "({[":
            depth += 1
        elif c in ")}]":
            depth -= 1
        elif depth == 0 and args.startswith("onClick", i) and re.match(r'onClick\s*=', args[i:]):
            return i + re.match(r'onClick\s*=', args[i:]).end()
        i += 1
    return None


def _empty(body):
    b = re.sub(r'\s+', '', body or "")
    return b == ""


def _classify(body, registered):
    """(نوع, هدف) — النوع: empty | target_ok | target_dead | unmeasured."""
    if _empty(body):
        return "empty", None
    hits = _NAV_CALL.findall(body)
    if not hits:
        return "unmeasured", None
    dead = [h for h in hits if h not in registered]
    if dead:
        return "target_dead", dead[0]
    return "target_ok", hits[0]


def _required_custom(files):
    """دوال معرّفة في الشجرة عندها پاراميتر `onClick:` بلا قيمة افتراضية."""
    out = set()
    for p in files:
        t = _code(open(p, encoding="utf-8", errors="ignore").read())
        for m in re.finditer(r'\bfun\s+(?:<[^>]*>\s*)?(\w+)\s*\(', t):
            params = _block(t, m.end() - 1)
            pm = re.search(r'\bonClick\s*:\s*([^,)=\n]+)', params)
            if not pm:
                continue
            tail = params[pm.end():pm.end() + 40]
            if re.match(r'\s*=', tail):
                continue
            out.add(m.group(1))
    return out


def _gates_state(root):
    """حالة الشاشات من `gates.g111_state` — بحاجز: السجل مش متاح ⇒ سبب مكتوب، **مش استثناء**.

    اتقاس ٢٠٢٦-١٢-١٢ في الـCI: `AttributeError: module 'zad_gates_nav' has no attribute 'g111_state'`
    ⇒ البوابة **وقعت** (مش حمرا)، واللي بيقع بيتخطّى، واللي بيتخطّى بيخلّي عيب حقيقي يعدّي (`bidaya`).
    """
    try:
        spec = importlib.util.spec_from_file_location("zad_gates_nav", os.path.join(HERE, "gates.py"))
        if spec is None or spec.loader is None:
            return None, "مش لاقي tools/gates.py جانب البوابة"
        g = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(g)
        fn = getattr(g, "g111_state", None)
        if fn is None:
            return None, "السجل (tools/gates.py) مالوش g111_state — النسخة اللي جانب البوابة أقدم من G111"
        return fn(root), None
    except Exception as e:  # noqa: BLE001 — أي انهيار في السجل = «مش قادرة أقيس» بسبب مكتوب
        return None, "قراية السجل وقعت (%s: %s)" % (type(e).__name__, str(e)[:160])


def _scan(root):
    st, _why = _gates_state(root)
    if st is None:
        return {"errs": ["مش قادرة أقيس: " + _why], "head": "صفر قياس — البوابة مش قادرة تقرا السجل",
                "unmeasured": 0, "why": {}}
    registered = set(st["exposed"]) | set(st["routes"])

    files = _files(root)
    if not files:
        # 2026-12-12: كان بيرجّع tuple و`gate_nav_targets` بتقرا dict ⇒ TypeError ⇒ البوابة **تقع**.
        # والشكل الغلط في مسار واحد كفاية عشان البوابة تبقى «واقعة» بدل «حمرا».
        return {"errs": ["صفر ملف مفحوص تحت app/src/main — البوابة مش بتقيس حاجة (صفر مش PASS)"],
                "head": "صفر ملف مفحوص", "unmeasured": 0, "why": {}}

    required = set(_REQUIRED) | _required_custom(files)
    pat_call = re.compile(r'\b(%s)\s*\(' % "|".join(sorted(required, key=len, reverse=True)))

    calls = 0
    no_onclick, empty, dead, ok = [], [], [], []
    unmeasured = []          # (سبب, موضع)
    onclick_total = 0
    classified = 0
    named = 0
    uncov_files = []
    for p in files:
        rel = os.path.relpath(p, root).replace(os.sep, "/")
        t = _code(open(p, encoding="utf-8", errors="ignore").read())
        tok_f = len(re.findall(r'\bonClick\b', t))
        onclick_total += tok_f
        named_before, decl_f = named, len(re.findall(r'\bonClick\s*:', t))
        spans = []
        # (١) نداءات الكومبوننتس اللي onClick إلزامي عندها
        for m in pat_call.finditer(t):
            args = _block(t, m.end() - 1)
            spans.append((m.end() - 1, m.end() - 1 + len(args) + 2))
            calls += 1
            off = _onclick_at_top(args)
            body = None
            if off is not None:
                named += 1
                rest = args[off:].lstrip()
                if rest.startswith("{"):
                    body = _block(rest, 0)
                else:
                    unmeasured.append(("مرجع/متغيّر", "%s:%s" % (rel, m.group(1))))
                    continue
            else:
                # پاراميتر موضعي: أول پاراميتر في Zad* هو onClick، فاللامدا الأولى = onClick
                st_args = args.strip()
                if st_args.startswith("{"):
                    body = _block(st_args, 0)
                elif st_args == "":
                    no_onclick.append("%s:%s" % (rel, m.group(1)))
                    continue
                else:
                    unmeasured.append(("پاراميتر موضعي مش لامدا", "%s:%s" % (rel, m.group(1))))
                    continue
            kind, tgt = _classify(body, registered)
            classified += 1
            if kind == "empty":
                empty.append("%s:%s" % (rel, m.group(1)))
            elif kind == "target_dead":
                dead.append("%s:%s->%s" % (rel, m.group(1), tgt))
            elif kind == "target_ok":
                ok.append(tgt)
            else:
                unmeasured.append(("جسم بلا نص هدف", "%s:%s" % (rel, m.group(1))))
        # (٢) باقي مواضع onClick= (پاراميتر لكومبوننت مش في القايمة، أو Modifier.clickable)
        for m in _ONCLICK_SET.finditer(t):
            if any(a <= m.start() < b for a, b in spans):
                continue
            rest = t[m.end():].lstrip()
            if not rest.startswith("{"):
                continue
            body = _block(rest, 0)
            named += 1
            kind, tgt = _classify(body, registered)
            classified += 1
            if kind == "empty":
                empty.append("%s:onClick=" % rel)
            elif kind == "target_dead":
                dead.append("%s:onClick=->%s" % (rel, tgt))
            elif kind == "target_ok":
                ok.append(tgt)
            else:
                unmeasured.append(("جسم بلا نص هدف", "%s:onClick=" % rel))
        if tok_f != (named - named_before) + decl_f:
            uncov_files.append("%s(%d≠%d)" % (rel, tok_f, (named - named_before) + decl_f))
        # (٣) Modifier.clickable { } بجسم فاضي
        for m in _CLICKABLE.finditer(t):
            body = _block(t, m.end() - 1)
            classified += 1
            if _empty(body):
                empty.append("%s:clickable" % rel)
            else:
                kind, tgt = _classify(body, registered)
                if kind == "target_dead":
                    dead.append("%s:clickable->%s" % (rel, tgt))
                elif kind == "target_ok":
                    ok.append(tgt)
                elif kind == "unmeasured":
                    unmeasured.append(("جسم بلا نص هدف", "%s:clickable" % rel))

    decls = sum(len(re.findall(r'\bonClick\s*:', _code(open(p, encoding="utf-8", errors="ignore").read()))) for p in files)
    uncov = onclick_total - named - decls
    why = {}
    for reason, where in unmeasured:
        why[reason] = why.get(reason, 0) + 1
    head = ("ملفات=%d · نداءات=%d · بلا onClick=%d · onClick فاضي=%d · هدف نصي مش مسجّل=%d · "
            "أهداف سليمة=%d · غير مقيس=%d · تغطية=%d/%d"
            % (len(files), calls, len(no_onclick), len(empty), len(dead), len(ok),
               len(unmeasured), named + decls, onclick_total))
    errs = []
    if calls == 0:
        errs.append("صفر نداء تفاعلي — البوابة مش شايفة حاجة (صفر مش PASS)")
    if uncov > 0:
        errs.append("تغطية ناقصة: %d موضع onClick مش مصنّف — ملفات: %s"
                    % (uncov, " · ".join(uncov_files[:6])))
    if no_onclick:
        errs.append("بلا onClick=%d: %s" % (len(no_onclick), " · ".join(no_onclick[:6])))
    if empty:
        errs.append("onClick فاضي=%d: %s" % (len(empty), " · ".join(empty[:6])))
    if dead:
        errs.append("هدف مش مسجّل=%d: %s" % (len(dead), " · ".join(dead[:6])))
    return {
        "files": len(files), "calls": calls, "no_onclick": len(no_onclick), "empty": len(empty),
        "dead": len(dead), "ok": len(ok), "unmeasured": len(unmeasured),
        "coverage": named + decls, "tokens": onclick_total,
        "empty_sites": empty, "no_onclick_sites": no_onclick, "dead_sites": dead,
        "errs": errs, "why": why, "head": head,
    }


def counts(root):
    """العدّادات لوحدها — مصدرها `_scan` نفسه، فـG97 و`G160` مش بيعيدوا الحساب مرتين."""
    d = _scan(root)
    return {"files": d["files"], "calls": d["calls"], "empty": d["empty"], "dead": d["dead"],
            "empty_sites": d["empty_sites"], "dead_sites": d["dead_sites"]}


def gate_nav_targets(root):
    """سطر البوابة. (الاسم G160 اتشال بقرار main 2026-12-12: العدّادات دخلت سطر G97.)"""
    try:
        return _gate_body(root)
    except Exception as e:  # noqa: BLE001 — بوابة بتقع = بتتخطّى، وده أسوأ من حمرا
        import traceback as _tb
        return False, ("البوابة وقعت (%s: %s) — مش هعدّيها PASS · %s"
                       % (type(e).__name__, str(e)[:160], _tb.format_exc().strip().splitlines()[-1][:160]))


def _gate_body(root):
    d = _scan(root)
    note = "" if not d["why"] else " · غير مقيس(%d): %s" % (
        d["unmeasured"], " · ".join("%s=%d" % (k, v) for k, v in sorted(d["why"].items())))
    return (not d["errs"]), (d["head"] + note + ("" if not d["errs"] else " || " + " || ".join(d["errs"])))
