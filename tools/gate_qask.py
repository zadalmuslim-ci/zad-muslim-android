#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G76 — محرك الأسئلة المحسوب (zadcore.QAsk). (كان مكتوب G75، والمسجَّل في gates.py هو G76.)

البوابة بتقيس من الشجرة نفسها، مش من ثابت في المحرك:
  * عدد الأنواع المدعومة = عدد ثوابت AskKind، ولازم يكون ٤ ولكل نوع فرع في ask().
  * مجموعة الاختبار: أسئلة QUESTIONS (>= ٤٠) وتستات (>= ٤٠) وتحققات assertEquals (>= ٨٠).
  * التطبيع: المحرك بيستخدم SearchNorm نفسه، ومفيش دالة تطبيع تانية جواه.
  * مفيش «رقم مكتوب بالإيد»: كل AskAnswer بيتبني من عدّ — البوابة بتتأكد إن المحرك فيه عدّ فعلي
    (hits/containsAll/wordRoots) وإن مفيش `number = <رقم>` حرفي.
"""
import glob
import os
import re


def _rd(p):
    return open(p, encoding="utf-8", errors="replace").read()


def G75(root):
    eng = [p for p in glob.glob(os.path.join(root, "**", "QAsk.kt"), recursive=True) if "/build/" not in p]
    tst = [p for p in glob.glob(os.path.join(root, "**", "QAskTest.kt"), recursive=True) if "/build/" not in p]
    if not eng or not tst:
        # شجرة صناعية للاختبار (مفيش موديول تطبيق خالص) => غير مقيس.
        # لكن شجرة تطبيق موجودة والمحرك غايب => فشل، مش استثناء.
        # أي أثر للمحرك في الشجرة (شاشة أو كتالوج) معناه شجرة تطبيق حقيقية => الفقد فشل.
        trace = [q for q in glob.glob(os.path.join(root, "**", "Ask*.kt"), recursive=True) if "/build/" not in q]
        if not eng and not tst and not trace:
            return None, "مفيش أثر للمحرك في الشجرة — غير مقيس"
        return False, "QAsk.kt أو QAskTest.kt مش موجود — المحرك نفسه غايب"
    e = _rd(eng[0])
    t = _rd(tst[0])
    m = re.search(r"enum class AskKind\([^)]*\)\s*\{(.*?)\}", e, re.S)
    if not m:
        return False, "AskKind مش معرّف"
    names = re.findall(r"^\s*([A-Z][A-Z_]+)\(", m.group(1), re.M)
    if len(names) != 4:
        return False, "أنواع مدعومة=%d مش ٤" % len(names)
    body = e.split("fun ask(", 1)[1][:3000] if "fun ask(" in e else ""
    missing = [n for n in names if ("AskKind." + n) not in body]
    if missing:
        return False, "نوع بلا فرع في ask(): " + ",".join(missing)
    if "SearchNorm.norm" not in e:
        return False, "المحرك مش بيستخدم SearchNorm — فيه مطبع تاني"
    if re.search(r"fun norm\(", e):
        return False, "مطبع تاني جوه المحرك"
    # تعليق متداخل: Kotlin بيدعّم تعليقات متداخلة، والخطر الحقيقي إن تعليق يفضل مفتوح فياكل باقي الملف
    # (ده اللي قصّر ملف الشاشة في تسليم 2026-12-11). الحكم هنا بماسح حقيقي بيتخطّى السلاسل وتعليقات
    # السطر (tools/gate_comment_balance.py) وبيسأل: العمق رجع صفر؟ القاعدة القديمة «كل /* لازم أول سطر»
    # كانت بتحمرّ على glob مكتوب جوّه تعليق سطر (AskComputed.kt:55 «/*.lzma») — «/*» بعد «//» ملوش أي
    # أثر في كوتلن، فالبوابة كانت بتطلب تعديل مش عيب.
    app = [p for p in glob.glob(os.path.join(root, "**", "AskComputed.kt"), recursive=True) if "/build/" not in p]
    try:
        import gate_comment_balance as _gcb
    except BaseException:
        return False, "ماسح توازن التعليقات مش موجود — التعليقات مش مقيسة"
    for f in eng + app:
        d, opened, err = _gcb.scan(_rd(f))
        if err:
            return False, "تعليق مكسور في %s: %s" % (os.path.basename(f), err)
        if d != 0:
            return False, ("تعليق كتلة مااتقفلش في %s — بدأ سطر %s والعمق %d في آخر الملف"
                           % (os.path.basename(f), opened, d))
    if not re.search(r"fun (hits|containsAll|wordRoots)\(", e):
        return False, "مفيش عدّ فعلي في المحرك"
    if re.search(r"number\s*=\s*\d", e):
        return False, "رقم مكتوب بالإيد جوه المحرك"
    qs = re.search(r"val QUESTIONS: List<String> = listOf\((.*?)\n\s*\)", t, re.S)
    if not qs:
        return False, "QUESTIONS مش موجود في التست"
    n = len(re.findall(r'^\s*"', qs.group(1), re.M))
    tests = len(re.findall(r"@Test\s+fun", t))
    asserts = len(re.findall(r"assertEquals\(", t))
    if n < 40:
        return False, "أسئلة الاختبار=%d (<40)" % n
    if tests < 40:
        return False, "تستات=%d (<40)" % tests
    if asserts < 80:
        return False, "تحققات=%d (<80)" % asserts
    return True, "أنواع=4 · أسئلة=%d · تستات=%d · تحققات=%d" % (n, tests, asserts)
