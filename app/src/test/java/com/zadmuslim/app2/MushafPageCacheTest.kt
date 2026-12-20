/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * نافذة صفحات المصحف: **٣ بالكتير**. ٦٠٤ صفحة × ١٫٦٤ ميجا (RGB_565، مقاس الصفحة الحقيقي ٦٢٠×١٣٨٣)
 * = ١ جيجا رام، فتحميلهم كلهم مش خيار. التست ده بيثبت إن الرابع بيقفل الأول، وإن الرقم مش مخفي في
 * مكان تاني: هو `MushafPageCache.WINDOW` وبيتقاس.
 */
@RunWith(RobolectricTestRunner::class)
class MushafPageCacheTest {

    private fun page(): Bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.RGB_565)

    @Test
    fun windowIsThreePages() {
        assertEquals(3, MushafPageCache.WINDOW)
        assertEquals(3, MushafPageCache().maxSize())
    }

    @Test
    fun theFourthPageEvictsTheFirst() {
        val c = MushafPageCache()
        for (p in 1..4) c.put(p, page())
        assertEquals("النافذة اتعدّت ٣", 3, c.size())
        assertNull("الصفحة ١ لازم تكون اتحررت", c.get(1))
        assertNotNull("الصفحة ٤ لازم تكون موجودة", c.get(4))
    }

    @Test
    fun theWindowFollowsTheCurrentPage() {
        val c = MushafPageCache()
        c.put(50, page()); c.put(51, page()); c.put(52, page())
        assertNotNull(c.get(50)); assertNotNull(c.get(51)); assertNotNull(c.get(52))
        c.put(53, page())
        assertNull(c.get(50))
        assertEquals(3, c.size())
    }
}
