/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * التباعد والهوامش في قارئ الكتب: القصّ والحساب.
 *
 * **مقيس هنا:** إن المعامل بيتقصّ على مداه · إن ارتفاع السطر بيكبر مع التباعد · إن الهامش عند ١٠٠٪
 * هو هامش الشاشة الأساسي بالحرف.
 * **غير مقيس:** إن النص فعلًا بيبان أحسن — ده بصري وعلى جهاز.
 */
class ReaderSpacingTest {

    @Test fun spaceIsClampedToItsRange() {
        assertEquals(Reader.MIN_SPACE, clampSpace(0.1f), 0.0001f)
        assertEquals(Reader.MAX_SPACE, clampSpace(9f), 0.0001f)
        assertEquals(1.2f, clampSpace(1.2f), 0.0001f)
    }

    @Test fun marginIsClampedToItsRange() {
        assertEquals(Reader.MIN_MARGIN, clampMargin(0f), 0.0001f)
        assertEquals(Reader.MAX_MARGIN, clampMargin(5f), 0.0001f)
        assertEquals(1f, clampMargin(1f), 0.0001f)
    }

    @Test fun atHundredPercentTheReaderLooksLikeItDidBefore() {
        // ١٠٠٪ = الأساس: نفس ارتفاع السطر ونفس الهامش اللي كانوا قبل الإعدادين
        assertEquals(Type.title.value * 1.35f, lineHeightSp(1f), 0.001f)
        assertEquals(DesignTokens.SCREEN_MARGIN.toFloat(), readerMarginDp(1f), 0.001f)
    }

    @Test fun moreSpaceMeansTallerLinesAndMoreMarginMeansWiderInset() {
        assertTrue("التباعد مش بيكبر", lineHeightSp(1.4f) > lineHeightSp(1.0f))
        assertTrue("الهامش مش بيكبر", readerMarginDp(1.4f) > readerMarginDp(1.0f))
        assertTrue("التباعد مش بيصغر", lineHeightSp(0.9f) < lineHeightSp(1.0f))
    }
}
