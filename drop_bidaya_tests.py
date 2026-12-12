#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يكمّل إزالة شاشة bidaya من التستات والخرائط."""
import io
import os
import sys

E = []


def rep(path, old, new, label):
    E.append((path, old, new, label))


rep('app/src/main/java/com/zadmuslim/app2/ZadIconV2.kt',
    '''            "tafsirBaghawi", "tafsirSadi", "seerah", "bidaya", "ulum" -> BOOKS''',
    '''            "tafsirBaghawi", "tafsirSadi", "seerah", "ulum" -> BOOKS''', 'icon-v2')

# UiTest: التستين بيقيسوا شاشة اتشالت
src = io.open('app/src/test/java/com/zadmuslim/app2/UiTest.kt', encoding='utf-8').read()
start = src.index('    @Test fun bidayaVolumeSectionReaderFromRealPack() {')
end = src.index('    private fun withRealPack(', start)
E.append(('app/src/test/java/com/zadmuslim/app2/UiTest.kt', src[start:end], '', 'uitest-2'))

# SourceBookTest: نفس الاختبارات بس على عنوان تاني لسه في المكتبة
rep('app/src/test/java/com/zadmuslim/app2/SourceBookTest.kt',
    '''        "bidaya" to "البداية والنهاية",''',
    '''        "seerah" to "السيرة النبوية",''', 'sbt-map')
rep('app/src/test/java/com/zadmuslim/app2/SourceBookTest.kt',
    '''        assertEquals("bidaya", SourceBook.route("البداية والنهاية", titles))''',
    '''        assertEquals("seerah", SourceBook.route("السيرة النبوية", titles))''', 'sbt-exact')
rep('app/src/test/java/com/zadmuslim/app2/SourceBookTest.kt',
    '''        assertEquals("bidaya", SourceBook.route("البِدَايَة وَالنِّهَايَة", titles))''',
    '''        assertEquals("seerah", SourceBook.route("السِّيرَة النَّبَوِيَّة", titles))''', 'sbt-diacritics')
rep('app/src/test/java/com/zadmuslim/app2/SourceBookTest.kt',
    '''        assertEquals("bidaya", SourceBook.route("البداية والنهاية — ابن كثير، ج ١", titles))''',
    '''        assertEquals("seerah", SourceBook.route("السيرة النبوية — ابن هشام، ج ١", titles))''', 'sbt-longer')

bad = 0
for path, old, new, label in E:
    s = io.open(path, encoding='utf-8').read()
    if s.count(old) != 1:
        print('FAIL %-16s %s — %d' % (label, path, s.count(old)))
        bad += 1
        continue
    io.open(path, 'w', encoding='utf-8').write(s.replace(old, new))
    print('ok   %s' % label)

# BooksDiffTest: تست وحيد بيقيس كتاب اتشال (bid) — بيتشال بالملف ومعاه سطره في REMOVED_PATHS
p = 'app/src/test/java/com/zadmuslim/app2/BooksDiffTest.kt'
if os.path.isfile(p):
    os.remove(p)
    print('removed BooksDiffTest.kt (تست وحيد على كتاب اتشال)')
sys.exit(1 if bad else 0)
