/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** سلوك [ReadingPrefs]: سلّم واحد، لكل نوع نص اختيار مستقل، والقيم التالفة ما بتوقعش القارئ. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReadingPrefsTest {
    private lateinit var app: Context

    @Before fun setUp() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        for (k in ReadingPrefs.TextKind.values()) CryptoStore.writeNow("readsize_" + k.key, ReadingPrefs.DEFAULT_INDEX.toString().toByteArray())
    }

    @Test fun defaultsAreTheMiddleStepWithItsLineHeight() {
        assertEquals(ReadingPrefs.DEFAULT_INDEX, ReadingPrefs.index(ReadingPrefs.TextKind.MUSHAF))
        assertEquals(16, ReadingPrefs.spFor(ReadingPrefs.TextKind.MUSHAF))
        assertEquals("ارتفاع السطر = الحجم × ١٫٦", 26, ReadingPrefs.lineHeightFor(ReadingPrefs.TextKind.MUSHAF))
        assertEquals(listOf(14, 16, 18, 20, 24), ReadingPrefs.steps())
    }

    @Test fun setIndexClampsAndIsIndependentPerTextKind() {
        ReadingPrefs.setIndex(ReadingPrefs.TextKind.MUSHAF, 9)
        assertEquals("فوق السلّم بيتقصّر لآخر درجة", 4, ReadingPrefs.index(ReadingPrefs.TextKind.MUSHAF))
        assertEquals(24, ReadingPrefs.spFor(ReadingPrefs.TextKind.MUSHAF))
        assertEquals("الكتب ما اتغيّرتش", 16, ReadingPrefs.spFor(ReadingPrefs.TextKind.BOOKS))
        ReadingPrefs.setIndex(ReadingPrefs.TextKind.MUSHAF, -3)
        assertEquals("تحت السلّم بيتقصّر لأول درجة", 0, ReadingPrefs.index(ReadingPrefs.TextKind.MUSHAF))
    }

    @Test fun largeShiftsOneStepAndStopsAtTheEnd() {
        ReadingPrefs.setIndex(ReadingPrefs.TextKind.TAFSIR, 0)
        assertEquals("مكبّر = درجة واحدة فوق", 16, ReadingPrefs.spFor(ReadingPrefs.TextKind.TAFSIR, large = true))
        ReadingPrefs.setIndex(ReadingPrefs.TextKind.TAFSIR, 4)
        assertEquals("آخر درجة بتفضل آخر درجة", 24, ReadingPrefs.spFor(ReadingPrefs.TextKind.TAFSIR, large = true))
        assertEquals("والمخزّن ما اتغيّرش بالتوسيع", 4, ReadingPrefs.index(ReadingPrefs.TextKind.TAFSIR))
    }

    @Test fun corruptStoredIndexFallsBackToDefault() {
        CryptoStore.writeNow("readsize_books", "zz".toByteArray())
        assertEquals(ReadingPrefs.DEFAULT_INDEX, ReadingPrefs.index(ReadingPrefs.TextKind.BOOKS))
        CryptoStore.writeNow("readsize_books", "99".toByteArray())
        assertEquals("رقم برّه السلّم بيتقصّر", ReadingPrefs.SCALE.size - 1, ReadingPrefs.index(ReadingPrefs.TextKind.BOOKS))
    }
}
