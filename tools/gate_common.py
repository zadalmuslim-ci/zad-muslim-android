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
