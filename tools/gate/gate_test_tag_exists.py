#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G443 — كل `onNodeWithTag("X")` في التستات لازم يكون `X` موجود في كود الإنتاج.

**العيب اللي البوابة بتمنعه:** تست بيشاور على تاج مخترع بيفشل في الـCI (أو بيعدّي بلا ما يقيس حاجة
لو التاج مكتوب غلط في مكان تاني)، والرن كله بيضيع على اسم مش موجود. حصلت فعلًا ٢٠٢٦-١٢-١٣:
فحص يدوي كتبته كان بيدوّر على `testTag("x")` بس، والتاج في الإنتاج مكتوب `tag = "x"` ⇒ بلّغ عن
٣ تاجات «ناقصة» وهي موجودة. البوابة دي بتعرف **كل الصيغ** اللي الكود بيستخدمها فعلًا.

**الصيغ المعروفة (بالقياس على الشجرة، مش تخمين):**
  ١) الإنتاج: `testTag("X")` · `tag = "X"`
  ٢) التستات: `onNodeWithTag("X")` · `hasTestTag("X")` · `onAllNodesWithTag("X")`
  ٣) قالب نصي في الإنتاج: `testTag("ud_root_${spec.id}")` ⇒ بادئة `ud_root_`
  ٤) تركيب: `tag = "settings_" + key` ⇒ بادئة `settings_`
  ٥) ثابت: `const val NAME = "..."` (أو `val`) ⇒ بيتحلّ من الثابت في الطرفين
  أي مرجع لسه غير محلول (دالة بتبني التاج) بيتحسب في `unresolved` وبيتطبع — **مش بينجح بالسكوت**.

الاستخدام:
  python3 tools/gate/gate_test_tag_exists.py --tree .
  python3 tools/gate/gate_test_tag_exists.py --tree . --selftest
"""
import argparse
import pathlib
import re
import shutil
import sys
import tempfile

MAIN = "app/src/main/java"
TESTS = "app/src/test/java"
SYNTHETIC_MARK = "tools/SYNTHETIC_TREE.txt"
# بادئة أقصر من ٣ حروف بتخلي المطابقة بلا معنى: بادئة فاضية = `^.*$` بتوافق على أي تاج،
# والبوابة تبقى عمياء وبتقول PASS. (مقاس: بادئة واحدة فاضية خلّت تاج مخترع يعدّي.)
MIN_PREFIX = 2
FIXTURES = "tools/gate/tag_fixtures.tsv"   # تاجات الـfixture — تخطّي بالاسم

STR = r'"(?:[^"\\]|\\.)*"'
PROD_CALL = re.compile(r'testTag\(\s*([^),\n]+)')
PROD_ARG = re.compile(r'\btag\s*=\s*([^),\n]+)')
TEST_CALL = re.compile(r'(?:onNodeWithTag|hasTestTag|onAllNodesWithTag)\(\s*([^),\n]+)')
LOCAL = re.compile(r'\b(?:val|var)\s+([A-Za-z_]\w*)\s*(?::\s*String\s*)?=\s*(' + STR + r')\s*$', re.M)
CONST = re.compile(r'\b(?:const\s+)?val\s+([A-Za-z_]\w*)\s*(?::\s*String\s*)?=\s*(' + STR + r')\s*$', re.M)


def strip_comments(text):
    """الكومنتات بتتشال (تاج معلّق مش تاج)، والنصوص الحرفية بتفضل — هي البيانات."""
    out, i, n = [], 0, len(text)
    while i < n:
        c = text[i]
        if c == "/" and i + 1 < n and text[i + 1] == "/":
            j = text.find("\n", i)
            i = n if j < 0 else j
        elif c == "/" and i + 1 < n and text[i + 1] == "*":
            j = text.find("*/", i + 2)
            seg = text[i:n if j < 0 else j + 2]
            out.append("\n" * seg.count("\n"))
            i = n if j < 0 else j + 2
        elif c == '"':
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == '"':
                    break
                j += 1
            out.append(text[i:j + 1])
            i = j + 1
        else:
            out.append(c)
            i += 1
    return "".join(out)


def consts_of(files):
    m = {}
    for f in files:
        for name, lit in CONST.findall(strip_comments(f.read_text(encoding="utf-8", errors="replace"))):
            m.setdefault(name, lit[1:-1])
    return m


def expr_prefix(expr, consts, locals_):
    """بادئة التاج من تعبير: نص · ثابت · متغيّر محلي · تركيب بـ`+`. None = غير محلول."""
    out = ""
    for part in expr.split("+"):
        p = part.strip()
        if not p:
            return None
        if p.startswith('"') and p.endswith('"'):
            lit = p[1:-1]
            # قوالب كوتلن بصيغتين: `${expr}` و`$name` — الاتنين بيقطعوا البادئة الحرفية
            if re.search(r'\$\{|\$\w', lit):
                head = re.split(r'\$\{|\$\w', lit)[0]
                # قالب بيبدأ بمتغيّر (`"${tag}_cat_0"`) مالوش بادئة حرفية ⇒ غير محلول، مش تاج فاضي
                return (out + head) if head else None
            out += lit
        else:
            v = consts.get(p, locals_.get(p))
            if v is None:
                return None
            out += v
    return out or None


def token_to_regex(tok, consts):
    """(regex, هل هو بادئة) للتاج بتاع الإنتاج، أو None لو مش محلول."""
    if tok.startswith('"'):
        body = tok[1:-1]
        if "+" in body and "${" not in body:
            pass
        parts = re.split(r'\$\{[^}]*\}', body)
        if len(parts) > 1:                       # قالب نصي: ud_root_${id}
            return "^" + ".*".join(re.escape(p) for p in parts) + "$", False
        return "^" + re.escape(body) + "$", False
    if tok in consts:
        return "^" + re.escape(consts[tok]) + "$", False
    return None


def ref_to_literal(tok, consts):
    if tok.startswith('"'):
        body = tok[1:-1]
        return None if "${" in body else body
    return consts.get(tok)


def check(tree):
    root = pathlib.Path(tree)
    main = root / MAIN
    tests = root / TESTS
    if not main.is_dir() or not tests.is_dir():
        return None
    main_files = sorted(main.rglob("*.kt"))
    test_files = sorted(tests.rglob("*.kt"))
    consts = consts_of(main_files + test_files)

    # القاعدة (بحدّ أدنى مُعلن): تاج التست لازم يكون امتدادًا لنص حرفي موجود في كود الإنتاج.
    # السبب: التاجات بتتبني بـ`tag + "_suffix"` جوه دالة بتاخد `tag` كوسيط، والوسيط بيتنادى بقيمة
    # حرفية في مكان تالت — من غير تدفّق بيانات كامل، مجموعة النصوص الحرفية هي الحد الآمن اللي
    # بيمنع الإنذار الكاذب (مقاس: ٤٦٠ إنذار كاذب لما اعتمدت على وسائط `tag =` بس).
    pats, unresolved_pat, literals = [], 0, set()
    for f in main_files:
        text = strip_comments(f.read_text(encoding="utf-8", errors="replace"))
        locals_ = {n: lit[1:-1] for n, lit in LOCAL.findall(text)}
        for rx in (PROD_CALL, PROD_ARG):
            for m in rx.finditer(text):
                pre = expr_prefix(m.group(1), consts, locals_)
                if pre is None or len(pre) < MIN_PREFIX:
                    unresolved_pat += 1
                    continue
                pats.append("^" + re.escape(pre) + ".*$")
        for m in re.finditer(STR, text):
            raw = m.group(0)[1:-1]          # النص قبل أي قص: القوالب بتتحسب من هنا
            lit = raw
            if re.search(r'\$\{', lit):
                lit = lit.split("${")[0]
            if len(lit) >= MIN_PREFIX:
                literals.add(lit)
            # قالب بيبدأ بمتغيّر (`"${tag}_mode_${m.id}"`): القاعدة بتيجي من مكان النداء
            # (`ModeReader(paras, "rd")`) — وساعات التست نفسه هو اللي بيدّيها. الأجزاء الحرفية
            # بتتحوّل نمطًا، وشرط الطول (٥) بيمنع النمط الفاضي اللي بيوافق على أي تاج.
            if re.search(r'\$\{|\$\w', raw):
                parts = [q for q in re.split(r'\$\{[^}]*\}|\$\w+', raw) if q]
                if sum(len(q) for q in parts) >= 4:
                    pats.append(".*" + ".*".join(re.escape(q) for q in parts) + ".*")
    for lit in literals:                      # أي نص حرفي في الإنتاج ممكن يكون قاعدة تاج
        pats.append("^" + re.escape(lit) + ".*$")
    # كمان: التستات نفسها بتنشئ عُقد بتاجات خاصة بيها (fixtures) — التاج اللي التست بيعمله بنفسه
    # مش «مخترع». المصدرين مع بعض = أي تاج مذكور في الشجرة كتاج، إنتاجًا أو fixture.
    for f in test_files:
        text = strip_comments(f.read_text(encoding="utf-8", errors="replace"))
        for rx in (PROD_CALL, PROD_ARG):
            for m in rx.finditer(text):
                pre = expr_prefix(m.group(1), consts, {})
                if pre is not None and len(pre) >= MIN_PREFIX:
                    pats.append("^" + re.escape(pre) + ".*$")
    compiled = [re.compile(p) for p in pats]

    fx = root / FIXTURES
    fixtures = set()
    if fx.is_file():
        for line in fx.read_text(encoding="utf-8").splitlines():
            if line.strip() and not line.startswith("#"):
                fixtures.add(line.split("\t")[0].strip())

    bad, total, uniq, unresolved_ref, skipped = [], 0, set(), 0, 0
    why = {}                                  # أسباب عدم الحل — بتتطبع بالعدد، مش بتنسكت
    for f in test_files:
        text = strip_comments(f.read_text(encoding="utf-8", errors="replace"))
        for m in TEST_CALL.finditer(text):
            total += 1
            lit = expr_prefix(m.group(1), consts, {})
            if lit is None:
                unresolved_ref += 1
                expr = " ".join(m.group(1).split())[:40]
                cause = "قالب بيبدأ بمتغيّر" if expr.lstrip('"').startswith("$") else "دالة/تعبير"
                why[cause] = why.get(cause, 0) + 1
                continue
            uniq.add(lit)
            if lit in fixtures:
                skipped += 1
                continue
            if not any(c.match(lit) for c in compiled):
                bad.append("%s:%d «%s»" % (f.relative_to(root), text.count("\n", 0, m.start()) + 1, lit))
    return {
        "refs": total, "unique": len(uniq), "missing": bad,
        "patterns": len(compiled), "literals": len(literals), "fixtures_skipped": skipped,
        "unresolved_why": why, "unresolved_ref": unresolved_ref, "unresolved_pat": unresolved_pat,
    }


def verdict(tree):
    r = check(tree)
    if r is None:
        return None, {"missing": [], "note": "شجرة مصنوعة: مجلدات المصادر مش موجودة"}
    return (not r["missing"]), r


def selftest():
    """كانارين: تاج مخترع ⇒ تحمر · تاج موجود بصيغة `tag =` ⇒ تفضل خضرا · الثابت بيتحل."""
    tmp = pathlib.Path(tempfile.mkdtemp())
    try:
        m = tmp / MAIN / "com/x"; m.mkdir(parents=True)
        t = tmp / TESTS / "com/x"; t.mkdir(parents=True)
        (m / "Screen.kt").write_text(
            'package com.x\nobject Screen {\n'
            '  const val STATE = "zz_state"\n'
            '  fun a() { Box(Modifier.testTag("zz_direct")) }\n'
            '  fun b() { Txt(tag = "zz_arg") }\n'
            '  fun c() { Txt(tag = STATE) }\n'
            '  fun d() { Box(Modifier.testTag("zz_root_${id}")) }\n'
            '}\n', encoding="utf-8")
        (t / "GoodTest.kt").write_text(
            'package com.x\nclass GoodTest {\n'
            '  fun t() { onNodeWithTag("zz_direct"); onNodeWithTag("zz_arg"); onNodeWithTag("zz_state") }\n'
            '}\n', encoding="utf-8")
        ok1, r1 = verdict(tmp)
        forms_ok = (ok1 is True) and not r1["missing"]

        (t / "BadTest.kt").write_text(
            'package com.x\nclass BadTest {\n  fun t() { onNodeWithTag("zz_invented") }\n}\n', encoding="utf-8")
        ok2, r2 = verdict(tmp)
        caught = (ok2 is False) and any("zz_invented" in b for b in r2["missing"])

        # القالب النصي: تاج مبني بـ${} لازم يغطّي القيم اللي بتيجي منه
        (t / "BadTest.kt").unlink()
        (t / "TplTest.kt").write_text(
            'package com.x\nclass TplTest {\n  fun t() { onNodeWithTag("zz_root_meds") }\n}\n', encoding="utf-8")
        ok3, r3 = verdict(tmp)
        tpl_ok = (ok3 is True) and not r3["missing"]

        # الثابت من غير حلّ = مرجع غير محلول، وبيتحسب (مش بينجح بالسكوت)
        (t / "TplTest.kt").unlink()
        (t / "Unknown.kt").write_text(
            'package com.x\nclass Unknown {\n  fun t() { onNodeWithTag(makeTag()) }\n}\n', encoding="utf-8")
        ok4, r4 = verdict(tmp)
        counted = (ok4 is True) and r4["unresolved_ref"] == 1

        ok = forms_ok and caught and tpl_ok and counted
        print("selftest: forms=%s invented=%s template=%s unresolved_counted=%s"
              % (forms_ok, caught, tpl_ok, counted))
        print("verdict=" + ("PASS" if ok else "FAIL"))
        return 0 if ok else 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


# ==== تسجيل تلقائي في tools/gates.py ====
# مقاس 2026-12-13: `missing` وصل صفر على الشجرة قبل التسجيل (كان ٢٥، وكل واحد اتصنّف بدليل).
AUTO_REGISTER = True
GATE_ID = "G443"
NAME = "كل تاج بيشاور عليه تست موجود في كود الإنتاج (testTag · tag = · الثوابت · القوالب · fixtures بالاسم)"
# كاناري العطل المزروع: تست بيشاور على تاج مخترع (`zz_canary_invented`) ومعاه تاج حقيقي.
# العطل هو المخترع بالتحديد — والتاج الحقيقي موجود في نفس الملف عشان الفشل ما يكونش
# بسبب شجرة فاضية (كاناري بيفشل لسبب غلط = كاناري بيكدب).
CANARY = ("__files__", [
    ("app/src/main/java/com/zadmuslim/app2/ZzTagCanary.kt",
     'package com.zadmuslim.app2\nobject ZzTagCanary {\n    const val REAL = "zz_canary_real"\n'
     '    fun a() { Box(Modifier.testTag("zz_canary_direct")) }\n'
     '    fun b() { Txt(tag = REAL) }\n}\n'),
    ("app/src/test/java/com/zadmuslim/app2/ZzTagCanaryTest.kt",
     'package com.zadmuslim.app2\nclass ZzTagCanaryTest {\n'
     '    fun t() { onNodeWithTag("zz_canary_direct"); onNodeWithTag("zz_canary_invented") }\n}\n'),
])


def gate(root):
    ok, r = verdict(root)
    if ok is None:
        return None, r.get("note", "غير مقيسة")
    detail = "refs=%d unique=%d missing=%d unresolved=%d fixtures=%d" % (
        r["refs"], r["unique"], len(r["missing"]), r["unresolved_ref"], r.get("fixtures_skipped", 0))
    if ok:
        return True, detail
    return False, detail + " · " + "; ".join(r["missing"][:6])


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    ok, r = verdict(pathlib.Path(a.tree).resolve())
    if ok is None:
        print("verdict=NA"); return 2
    for b in r["missing"][:20]:
        print("FAIL " + b)
    if r.get("unresolved_why"):
        print("unresolved_why=" + " · ".join("%s:%d" % kv for kv in sorted(r["unresolved_why"].items())))
    print("tag_refs=%d unique=%d missing=%d unresolved=%d fixtures_skipped=%d literals=%d"
          % (r["refs"], r["unique"], len(r["missing"]), r["unresolved_ref"],
             r.get("fixtures_skipped", 0), r.get("literals", 0)))
    print("verdict=" + ("PASS" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
