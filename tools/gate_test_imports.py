#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_test_imports.py — بوابة: كل دالة تست من Compose مستخدمة في ملف تست لازم تكون مستوردة.

ليه (2026-12-22، مقاس على `759995a`): ملف `HomeTilesOpenTest.kt` كان بيستورد
`onAllNodesWithTag` وبينادي `onNodeWithTag` كمان. النتيجة: `compileDebugUnitTestKotlin` فشل،
و`APK only` وقع، والـCI كله وقف — والسبب سطر import ناقص ما فيش حاجة بتشوفه غير الكومبايلر
بعد ~٢٠ دقيقة رن. البوابة دي بتلاقيه في ثانية.

الاستخدام:
  python3 tools/gate_test_imports.py --tree .      # يفحص كل ملفات التست
  python3 tools/gate_test_imports.py --canary      # يثبت إنه بيمسك العيب
"""
import argparse
import os
import re
import sys
import tempfile

# الدوال اللي بتتنادى على `rule`/`compose` وبتيجي من `androidx.compose.ui.test`.
WATCHED = [
    'onNodeWithTag', 'onAllNodesWithTag', 'onNodeWithText', 'onAllNodesWithText',
    'onRoot', 'onNodeWithContentDescription',
    'performClick', 'performScrollTo', 'performTextInput', 'performTextClearance',
    'performTouchInput', 'performSemanticsAction', 'performScrollToNode',
    'assertIsEnabled', 'assertIsNotEnabled', 'assertTextEquals',
    'assertTextContains', 'assertIsDisplayed', 'printToLog',
    'getUnclippedBoundsInRoot',
]
# **مش** في القايمة دي: `assertExists` و`fetchSemanticsNodes` و`onNode` و`onAllNodes` — دول أعضاء (members) في
# `SemanticsNodeInteraction`/`...Collection` مش extensions، فبيشتغلوا بلا import.
# `onNode`/`onAllNodes` أعضاء في `SemanticsNodeInteractionsProvider` — عشان كده `import androidx.compose.ui.test.onAllNodes`
# بيكسر الكومبايل (درس مسجل). حطيت الأربعة هنا بالغلط في أول نسخة، فالبوابة رفضت ٥١ ملف سليم (إيجابيات كاذبة).

STAR = 'androidx.compose.ui.test.*'  # بلا `import ` — ده المسار اللي `imports_of` بترجعه


def imports_of(text):
    return set(re.findall(r'^import\s+([\w.*]+)\s*$', text, re.M))


def missing_in(text):
    """أسماء الدوال المستخدمة واللي مش مستوردة (ولا بالنجمة)."""
    imps = imports_of(text)
    if STAR in imps:
        return []
    short = {i.rsplit('.', 1)[-1] for i in imps}
    out = []
    for name in WATCHED:
        # استخدام حقيقي: `.onNodeWithTag(` أو `.performClick(`
        if re.search(r'\.' + name + r'\s*\(', text) and name not in short:
            out.append(name)
    return sorted(set(out))


def scan(root):
    bad = []
    for dp, _dn, fns in os.walk(os.path.join(root, 'app', 'src')):
        if 'test' not in dp.split(os.sep) and 'testShared' not in dp.split(os.sep):
            continue
        for fn in fns:
            if not fn.endswith('.kt'):
                continue
            p = os.path.join(dp, fn)
            try:
                txt = open(p, encoding='utf-8', errors='replace').read()
            except Exception:
                continue
            miss = missing_in(txt)
            if miss:
                bad.append((p, miss))
    return bad


def canary():
    """الكاناري بيثبت إن البوابة بتمسك العيب اللي اتولدت عشانه — في الاتجاهين."""
    broken = 'package x\nimport androidx.compose.ui.test.onAllNodesWithTag\nfun t() { rule.onNodeWithTag("a") }\n'
    fixed = 'package x\nimport androidx.compose.ui.test.onAllNodesWithTag\nimport androidx.compose.ui.test.onNodeWithTag\nfun t() { rule.onNodeWithTag("a") }\n'
    starred = 'package x\nimport androidx.compose.ui.test.*\nfun t() { rule.onNodeWithTag("a") }\n'
    d = tempfile.mkdtemp()
    os.makedirs(os.path.join(d, 'app', 'src', 'test'), exist_ok=True)
    open(os.path.join(d, 'app', 'src', 'test', 'Broken.kt'), 'w', encoding='utf-8').write(broken)
    got = scan(d)
    if not any('onNodeWithTag' in m for _p, m in got):
        print('CANARY_FAIL — البوابة ما مسكتش onNodeWithTag ناقص الـimport')
        return 1
    print('CANARY_OK — مسكت onNodeWithTag الناقص')
    open(os.path.join(d, 'app', 'src', 'test', 'Broken.kt'), 'w', encoding='utf-8').write(fixed)
    if scan(d):
        print('CANARY_FAIL — رفضت الملف بعد ما الـimport اتضاف')
        return 1
    print('CANARY_OK — قبلت الملف بعد الـimport')
    open(os.path.join(d, 'app', 'src', 'test', 'Broken.kt'), 'w', encoding='utf-8').write(starred)
    if scan(d):
        print('CANARY_FAIL — رفضت ملف فيه import نجمة (شغال)')
        return 1
    print('CANARY_OK — قبلت import النجمة')
    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    if a.canary:
        return canary()
    if not a.tree:
        print('محتاج --tree أو --canary')
        return 2
    bad = scan(a.tree)
    if bad:
        for p, miss in bad:
            print('::error::TEST_IMPORT_MISSING %s — ناقص: %s' % (p, ', '.join(miss)))
        print('GATE_TEST_IMPORTS=FAIL files=%d' % len(bad))
        return 1
    print('GATE_TEST_IMPORTS=OK — كل دوال Compose المستخدمة في التستات مستوردة')
    return 0


if __name__ == '__main__':
    sys.exit(main())
