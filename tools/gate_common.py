#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_common.py — مشترك بين الهارنس وموديولات البوابات، **بلا اعتماد على أي بوابة**.

ليه (قرار main 2026-12-12): «أثر ناقص» مش دايماً عيب. على **شجرة مصنوعة** (سيلفتست) معناه
«مش مقيس هنا»، وعلى **الشجرة الحقيقية** معناه FAIL — لأن الحاجة اتشالت أو ما اتولدتش.
والفرق لازم ييجي من **فلاج الهارنس**، مش من استنتاج «الملف مش موجود»: الاستنتاج ده fail-open
بيعدّي لما الحاجة تختفي في الإنتاج.

⚠️ الملف ده مابيستوردش أي موديول بوابة — عشان مايعملش حلقة استيراد مع gates.py.
"""
SYNTHETIC = False


def set_synthetic(v):
    global SYNTHETIC
    SYNTHETIC = bool(v)


def is_synthetic():
    return SYNTHETIC


def missing_artifact(what):
    """(None, سبب) على شجرة مصنوعة · (False, سبب) على الشجرة الحقيقية."""
    if SYNTHETIC:
        return None, "شجرة مصنوعة: %s مش موجود — غير مقيس هنا" % what
    return False, "%s مش موجود على الشجرة الحقيقية — FAIL" % what


def fixture_absent(msg):
    """ملف لازم للقياس مش موجود: على الشجرة المصنوعة (fixture) ⇒ INCONCLUSIVE، على الحقيقية ⇒ FAIL.

    2026-12-13 (قرار main: «لو مش قادرة تقيس، تبقى INCONCLUSIVE مش PASS»): نفس القاعدة على الغياب.
    البوابة اللي بتحمرّ على شجرة سليمة لأن الـfixture بيبني الحد الأدنى بس = إيجابية كاذبة بتخلي
    «أحمر» بلا معنى. الـfixture بيعلّم نفسه بـZAD_SYNTHETIC=1 من gates.selftest().
    """
    return (None, msg) if os.environ.get("ZAD_SYNTHETIC") == "1" else (False, msg)
