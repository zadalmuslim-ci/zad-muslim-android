#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يشيل شاشة «bidaya» الميتة (كتابها اتشال بأمر محمد) ونداء bid_index.js اللي كان بيعدّ عطل مش موجود."""
import io
import re
import sys

EDITS = []


def rep(path, old, new, label, count=1):
    EDITS.append((path, old, new, label, count))


# ١) الشاشة نفسها
rep('app/src/main/java/com/zadmuslim/app2/Screens.kt',
    '''            ScreenDef("bidaya", "البداية والنهاية", { Books.volumes(Assets.bid, "bidIdx")?.firstOrNull()?.name ?: "" }) { BookScreen(Assets.bid, "bidIdx", { "data/bid/bid%02d.js".format(it) }, { "bid[$it]" }, "bid") },\n''',
    '', 'screen-def')

# ٢) نداء الإقلاع اللي كان بيزوّد عدّاد الأعطال
rep('app/src/main/java/com/zadmuslim/app2/MainActivity.kt',
    '''        Assets.bid = txtG("bid_index.js")\n''',
    '', 'main-bid-load')

# ٣) الحقل نفسه (بقى بلا قارئ ولا كاتب)
rep('app/src/main/java/com/zadmuslim/app2/Books.kt',
    '''object Assets { @Volatile var bid: String = ""; @Volatile var asd: String = "";''',
    '''object Assets { @Volatile var asd: String = "";''', 'assets-field')

# ٤) مدخل الـprobe
rep('app/src/main/java/com/zadmuslim/app2/Gen713.kt',
    '''    GenEntry("bidaya", 0, "هذه الصفحة تُفتح من داخل التطبيق."),\n''',
    '', 'gen-entry')

# ٥) خرائط الأيقونات
rep('app/src/main/java/com/zadmuslim/app2/ZadDesign.kt',
    '''        "bidaya", "asd", "wiki118", "wd117" -> R.drawable.history''',
    '''        "asd", "wiki118", "wd117" -> R.drawable.history''', 'icon-map')

rep('app/src/main/java/com/zadmuslim/app2/ZadDesign.kt',
    '''    "wd117", "wiki118", "wikt120", "sirpop139", "qisas", "seerah", "bidaya",''',
    '''    "wd117", "wiki118", "wikt120", "sirpop139", "qisas", "seerah",''', 'icon-list')

# ٦) البيزلاين: السطر بيتعلّم REMOVED مش بيتشال
rep('tools/SCREENS_BASELINE.tsv',
    '''bidaya	هذه الصفحة تُفتح من داخل التطبيق.	ACTIVE	-	-''',
    '''bidaya	هذه الصفحة تُفتح من داخل التطبيق.	REMOVED	كتاب «البداية والنهاية» اتشال بأمر محمد (١٢/١٢ ٠١:٥٠ و٠١:٥١) — الشاشة كانت بتفتح فهرسًا مش موجود (bid_index.js اتشال في 4713371)	main 2026-12-12''',
    'baseline')

# ٧) التستات اللي بتقيس شاشة اتشالت
rep('app/src/test/java/com/zadmuslim/app2/IconDistinctTest.kt',
    '''"about", "abudawud", "adabmufrad", "asd", "asma", "azkar", "bidaya", "bookmarks", "bukhari",''',
    '''"about", "abudawud", "adabmufrad", "asd", "asma", "azkar", "bookmarks", "bukhari",''', 'icon-test-list')

rep('app/src/test/java/com/zadmuslim/app2/IconDistinctTest.kt',
    '''setOf("bidaya", "asd", "wiki118", "wd117"),''',
    '''setOf("asd", "wiki118", "wd117"),''', 'icon-test-exempt')

rep('app/src/test/java/com/zadmuslim/app2/BehaviorCoverageTest.kt',
    ''' "bidaya" to "bidayaVolumeSectionReaderFromRealPack",''',
    '', 'behavior-map')


def main():
    bad = 0
    for path, old, new, label, count in EDITS:
        s = io.open(path, encoding='utf-8').read()
        if s.count(old) != count:
            print('FAIL %-20s %s — %d' % (label, path, s.count(old)))
            bad += 1
            continue
        io.open(path, 'w', encoding='utf-8').write(s.replace(old, new))
        print('ok   %s' % label)
    return 1 if bad else 0


if __name__ == '__main__':
    sys.exit(main())
