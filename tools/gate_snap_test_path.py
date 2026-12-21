#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G405: المولّد (genScreensSnap) مايدخلش مسار التست.

ليه (2026-12-21، مقيس على أربع رنات): `screensSnapConsumers` كانت فيها `mergeDebugAssets`،
و`:app:testDebugUnitTest` بيسحبها (Robolectric بيقرا assets المدموجة)، فالمولّد كان بيتشغّل
**جوه خطوة التستات**. لما المولّد فشل، البناء وقع قبل أول تست:
`STARTED=0 · NEVER_STARTED=2426 · NO XML` في 50718475610 و50721037737 و50721366604.

القاعدة: **التستات مش محتاجة صور الشاشات.** المولّد يمنع بناء الـAPK (ship/ciTest)، وممنوع
يدخل مسار test/compile/merge-debug.
"""
import os
import re

NAME = "المولّد بره مسار التست — فشله مايقتلش التستات"
# الممنوع بالاسم: `mergeDebugAssets` بالتحديد — دي اللي `:app:testDebugUnitTest` بيسحبها
# (Robolectric بيقرا assets المدموجة)، وأي مهمة تبدأ بـtest/compile.
# `mergeShipDebugAssets` و`mergeCiTestDebugAssets` مسموحة: دول variants بتُحزم APK فعلًا.
BAD = re.compile(r'^(test|compile)|^mergeDebugAssets$')


def gate_snap_test_path(root):
    p = os.path.join(root, 'app', 'build.gradle.kts')
    if not os.path.isfile(p):
        return None, "مفيش app/build.gradle.kts — غير مقيس"
    src = open(p, encoding='utf-8', errors='replace').read()
    m = re.search(r'val\s+screensSnapConsumers\s*=\s*listOf\((.*?)\)', src, re.S)
    if not m:
        return None, "مفيش screensSnapConsumers في build.gradle.kts — غير مقيس"
    names = re.findall(r'"([^"]+)"', m.group(1))
    if not names:
        return None, "screensSnapConsumers فاضية — غير مقيس"
    hits = [n for n in names if BAD.search(n)]
    detail = "مهام=%d (%s)" % (len(names), ", ".join(names))
    if hits:
        return False, ("المولّد رجع لمسار التست — ده بيقتل كل تستات المشروع · "
                       "ممنوع: %s · %s" % (", ".join(hits), detail))
    return True, "المولّد بره مسار التست · " + detail


CANARY = {}


def selftest():
    import tempfile
    ok_all = True
    cases = [
        ('val screensSnapConsumers = listOf(\n    "mergeShipAssets", "packageShip",\n)\n', True),
        ('val screensSnapConsumers = listOf(\n    "mergeDebugAssets", "packageShip",\n)\n', False),
        ('val screensSnapConsumers = listOf(\n    "mergeCiTestAssets",\n)\n', True),
    ]
    for body, want in cases:
        d = tempfile.mkdtemp()
        os.makedirs(os.path.join(d, 'app'))
        open(os.path.join(d, 'app', 'build.gradle.kts'), 'w', encoding='utf-8').write(body)
        ok, _msg = gate_snap_test_path(d)
        if bool(ok) != want:
            print('CANARY FAIL:', body.strip()[:60], 'got', ok, 'want', want)
            ok_all = False
    return ok_all
