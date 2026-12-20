/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * تست بالبكسل على مسار أندرويد الحقيقي: [toneBitmap] بياخد Bitmap ويرجّع Bitmap معدّل التباين.
 *
 * المقيس: العرض والارتفاع زي ما هما · بكسل واحد على الأقل اتغيّر · المستوى صفر بيرجّع نفس البكسل.
 * (الرسم بـGraphicsMode.NATIVE زي باقي تستات الرسم في المشروع.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MushafTonePixelTest {

    private fun page(): Bitmap {
        val b = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        for (y in 0 until 8) for (x in 0 until 8) {
            b.setPixel(x, y, if ((x + y) % 2 == 0) 0xFFE0E0E0.toInt() else 0xFF404040.toInt())
        }
        return b
    }

    private fun diff(a: Bitmap, b: Bitmap): Int {
        var n = 0
        for (y in 0 until a.height) for (x in 0 until a.width) if (a.getPixel(x, y) != b.getPixel(x, y)) n++
        return n
    }

    @Test fun contrastKeepsDimensionsAndChangesPixels() {
        val src = page()
        val out = toneBitmap(src, 2)
        assertNotNull("الصفحة المعدّلة لازم تترجع", out)
        out!!
        assertEquals("العرض زي ما هو", src.width, out.width)
        assertEquals("الارتفاع زي ما هو", src.height, out.height)
        assertTrue("لازم بكسل واحد على الأقل يتغيّر", diff(src, out) > 0)
    }

    @Test fun levelZeroIsTheSamePixels() {
        val src = page()
        val out = toneBitmap(src, 0)
        assertNotNull(out)
        assertEquals("المستوى صفر = نفس البكسل", 0, diff(src, out!!))
    }

    @Test fun theSourcePageIsNotModified() {
        val src = page()
        val before = IntArray(64).also { src.getPixels(it, 0, 8, 0, 0, 8, 8) }
        toneBitmap(src, 3)
        val after = IntArray(64).also { src.getPixels(it, 0, 8, 0, 0, 8, 8) }
        assertEquals("الأصل ما بيتغيّرش", before.toList(), after.toList())
    }
}
