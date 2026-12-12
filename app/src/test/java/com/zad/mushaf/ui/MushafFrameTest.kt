package com.zad.mushaf.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * التستات التلاتة اللي اتطلبت:
 *   ١) الكاش بيفك مرة واحدة بس بعد نداءين.
 *   ٢) مصفوفة الليل على بكسلات حقيقية من صفحة ٢٩٣ ⇒ ≥ ٤.٥.
 *   ٣) ألفا داخل مستطيل الصفحة = ٠ (يثبت الـclip، مش القياس).
 *
 * يحتاج Robolectric 4.10+ بوضع NATIVE عشان BitmapFactory يفك WebP حقيقي.
 * الوحدة بتتطلب Android SDK — غير مقاسة على جهاز.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MushafFrameTest {

    // ١) فك ترميز واحد
    @Test
    fun frameIsDecodedOnce() {
        MushafFrame.resetForTest()
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

        val first = MushafFrame.get(ctx)
        val second = MushafFrame.get(ctx)

        assertNotNull(first)
        assertSame("نفس الـBitmap في النداءين", first, second)
        assertEquals("فك الترميز حصل مرة واحدة", 1, MushafFrame.decodeCount)
        assertSame("الكاش هو اللي راجع", first, MushafFrame.cachedOrNull())
    }

    // ٣) صفر ألفا داخل مستطيل الصفحة
    @Test
    fun noAlphaInsidePageWindow() {
        MushafFrame.resetForTest()
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val bmp = MushafFrame.get(ctx)

        assertEquals(MushafFrame.ASSET_W, bmp.width)
        assertEquals(MushafFrame.ASSET_H, bmp.height)

        // حدود مستطيل الصفحة في الأصل = ٤٤ × ١.٥ = ٦٦، وبنبدأ من ٦٧ (١ px جوّه الحد)
        val scale = MushafFrame.ASSET_W.toFloat() / MushafFrame.FRAME_W
        val x0 = (MushafFrame.BORDER * scale).toInt() + 1
        val y0 = x0
        val w = bmp.width - 2 * x0
        val h = bmp.height - 2 * y0
        val row = IntArray(w)

        var worst = 0
        for (y in y0 until y0 + h) {
            bmp.getPixels(row, 0, w, x0, y, w, 1)
            for (p in row) {
                val a = (p ushr 24) and 0xFF
                if (a > worst) worst = a
            }
        }
        assertEquals("أي بيكسل جوّه مستطيل الصفحة لازم يكون شفاف", 0, worst)
    }

    // ٢) التباين بعد مصفوفة الليل
    @Test
    fun nightMatrixKeepsContrastAbove4_5() {
        val stream = javaClass.classLoader!!.getResourceAsStream("page293_crop.png")
            ?: error("fixture page293_crop.png مش موجود في src/test/resources")
        // 2026-12-12: java.awt.image / javax.imageio مش على كلاس باث تستات الوحدة على أندرويد —
        // الفك بقى بـBitmapFactory تحت Robolectric (NATIVE)، والبكسلات بنفس التوكيدات بالحرف.
        val src: Bitmap = stream.use { BitmapFactory.decodeStream(it) }
            ?: error("BitmapFactory رجّع null — مش قادر يفك page293_crop.png")

        val before = DoubleArray(src.width * src.height)
        val after = DoubleArray(src.width * src.height)
        val m = MushafNight.MATRIX
        var i = 0
        for (y in 0 until src.height) {
            for (x in 0 until src.width) {
                val p = src.getPixel(x, y)
                val r = (p ushr 16) and 0xFF
                val g = (p ushr 8) and 0xFF
                val b = p and 0xFF
                before[i] = luminance(r.toDouble(), g.toDouble(), b.toDouble())
                // MATRIX أرقام Float، وclamp بتاخد Double — التحويل صريح بدل ما الكومبايلر يخمّن.
                after[i] = luminance(
                    clamp((m[0] * r + m[1] * g + m[2] * b + m[4]).toDouble()),
                    clamp((m[5] * r + m[6] * g + m[7] * b + m[9]).toDouble()),
                    clamp((m[10] * r + m[11] * g + m[12] * b + m[14]).toDouble())
                )
                i++
            }
        }
        val cBefore = contrast(before)
        val cAfter = contrast(after)
        println("contrast before=$cBefore after=$cAfter")
        assertTrue("التباين النهاري المفروض يبقى عالي", cBefore > 6.0)
        assertTrue("التباين الليلي $cAfter لازم يفضل ≥ 4.5", cAfter >= 4.5)
    }

    private fun clamp(v: Double): Double = max(0.0, min(255.0, v))

    private fun luminance(r: Double, g: Double, b: Double): Double {
        fun ch(v: Double): Double {
            val x = v / 255.0
            return if (x <= 0.03928) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(r) + 0.7152 * ch(g) + 0.0722 * ch(b)
    }

    /** النص = الشريحة ٤٪، الورق = ٩٦٪ (نفس طريقة القياس اللي استخدمتها في السكربت). */
    private fun contrast(lum: DoubleArray): Double {
        val s = lum.clone()
        s.sort()
        val ink = s[(s.size * 0.04).toInt()]
        val paper = s[(s.size * 0.96).toInt()]
        return (max(ink, paper) + 0.05) / (min(ink, paper) + 0.05)
    }
}
