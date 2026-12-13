#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G188 — نداء لـAPI تجريبي في Compose من غير `@OptIn` = FAIL قبل الكومبايل.

ليه: 2026-12-13 `DailyHadithCard.kt:95` نادى `semantics { invisibleToUser() }` من غير `@OptIn`،
والـ`ciTest` بياخد الـAPI التجريبي **خطأ مش تحذير** ⇒ `:app:compileCiTestKotlin` فشل بعد ٤ دقايق
من الرن (smoke run 509fa30e). البوابة دي بتلقطها في ثانية على أي ماكينة، من غير Gradle ولا Android SDK.

القاعدة: كل نداء لاسم من `EXPERIMENTAL` لازم يكون:
  · جوه تعريف عليه `@OptIn(...)` (السطر اللي قبله أو قبل اللي قبله)، أو
  · ملف فيه `@file:OptIn(...)`.

    python3 tools/gate_optin_experimental.py <tree>
"""
import os
import re
import sys

SRC = "app/src/main/java"
# أسماء معروفة إنها @ExperimentalComposeUiApi (أو تجريبية) في Compose اللي بنستخدمه.
# الإضافة هنا سطر واحد لما نلاقي واحدة جديدة — والبوابة بتشرح السبب في رسالتها.
EXPERIMENTAL = {
    "invisibleToUser": "ExperimentalComposeUiApi",
    "testTagsAsResourceId": "ExperimentalComposeUiApi",
}


def _files(root):
    out = []
    for dp, _dn, fns in os.walk(os.path.join(root, SRC)):
        for fn in fns:
            if fn.endswith(".kt"):
                out.append(os.path.join(dp, fn))
    return sorted(out)


def G188(root):
    files = _files(root)
    if not files:
        return None, "مفيش مصادر Kotlin تحت %s — مش مقيس (N/A مش PASS)" % SRC
    bad = []
    for p in files:
        try:
            lines = open(p, encoding="utf-8", errors="replace").read().splitlines()
        except OSError:
            continue
        file_optin = any(l.strip().startswith("@file:OptIn") for l in lines[:10])
        if file_optin:
            continue
        for i, line in enumerate(lines):
            if line.strip().startswith("//") or line.strip().startswith("*"):
                continue
            for sym, marker in EXPERIMENTAL.items():
                if not re.search(r"\b" + re.escape(sym) + r"\s*\(", line):
                    continue
                # @OptIn في الـ٦ سطور اللي فوق النداء (تعريف + تعليقات) = مقبول
                window = "\n".join(lines[max(0, i - 6):i])
                if "@OptIn(" in window or "@OptIn(" in line:
                    continue
                bad.append("%s:%d %s (محتاج @OptIn(%s::class))" % (
                    os.path.relpath(p, root), i + 1, sym, marker))
    if bad:
        return False, "نداء تجريبي بلا @OptIn: " + " · ".join(bad[:5])
    return True, "صفر نداء تجريبي بلا @OptIn · ملفات=%d · أسماء=%d" % (len(files), len(EXPERIMENTAL))


if __name__ == "__main__":
    print(G188(sys.argv[1] if len(sys.argv) > 1 else "."))
