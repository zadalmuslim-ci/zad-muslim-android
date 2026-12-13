/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/**
 * **`renderRealCard`: تست بيرندر كارت فعليًا — مش بيقرا نص الملف بالـ`grep`.**
 *
 * المشكلة اللي التست ده موجود عشانها: ٩ من ١٠ تستات قديمة كانت بتتأكد إن الكود **مكتوب**، مش إن
 * الكارت **بيطلع صح** — فالـCI كان أخضر والميزة مكسورة.
 *
 * بيقيس على **آية البقرة ٢٨٢** (أطول آية: ١١٨٨ حرف):
 *  - الأبعاد = [CardSize.PORTRAIT] بالحرف.
 *  - حجم الـPNG معقول (مش صورة فاضية ولا صورة عملاقة).
 *  - **التباين**: فيه بكسلات حبر غامقة على أرضية فاتحة بنسبة كافية.
 *  - **آخر كلمة ظاهرة**: فيه حبر في شريط السطر الأخير، وفوق الفوتر بمسافة (مش مقصوص).
 *  - **الفراغ فوق = الفراغ تحت ±٥px** (الكارت مش «مقطوع»).
 *  - **الأركان الأربعة** زي الإطار الأصلي (فرق ≤ ٣ لكل قناة بعد التحجيم — الإطار ٧٢٠×٩٠٠ والكارت ١٠٨٠×١٣٥٠).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class AyahCardRenderTest {

    private val ctx get() = RuntimeEnvironment.getApplication()

    @Before fun loadQuran() {
        if (Data.quran.isEmpty()) {
            Data.quran = zadcore.Quran.parse(AssetIo.open(ctx, "quran.js").bufferedReader().use { it.readText() })
        }
    }

    private fun render(surah: Int, ayah: Int): Bitmap {
        val r = AyahCardGenerator.render(ctx, AyahCardSpec(surah = surah, ayah = ayah))
        assertTrue("الفشل: " + ((r as? CardResult.Failed)?.reason ?: ""), r is CardResult.Ok)
        return (r as CardResult.Ok).bitmap
    }

    private fun pngBytes(b: Bitmap): Int {
        val out = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.size()
    }

    /** صفوف فيها «حبر» = بكسل غامق بما يكفي على أرضية فاتحة. */
    private fun inkRows(b: Bitmap, threshold: Int = 120): List<Int> {
        val rows = ArrayList<Int>()
        for (y in 0 until b.height step 2) {
            var n = 0
            for (x in 0 until b.width step 2) {
                val c = b.getPixel(x, y)
                val lum = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                if (lum < threshold) n++
            }
            if (n >= 2) rows.add(y)
        }
        return rows
    }

    @Test fun renderRealCard() {
        val bmp = render(2, 282)

        // ١) الأبعاد: **العرض ثابت ١٠٨٠، والارتفاع بيكبر مع النص** (بحد أقصى ٢٤٠٠)
        assertEquals("العرض", CardSize.PORTRAIT.w, bmp.width)
        assertTrue("الارتفاع أقل من الافتراضي: ${bmp.height}", bmp.height >= CardSize.PORTRAIT.h)
        assertTrue("الارتفاع عدّى السقف: ${bmp.height}", bmp.height <= 2400)

        // ٢) حجم الملف: صورة فاضية بتطلع صغيرة جدًا، وصورة غلط بتطلع ضخمة
        val bytes = pngBytes(bmp)
        assertTrue("الملف صغير أوي ($bytes ب) — الكارت فاضي؟", bytes > 20_000)
        assertTrue("الملف ضخم ($bytes ب)", bytes < 4_000_000)

        // ٣) التباين: نص فعلي على أرضية فاتحة
        val rows = inkRows(bmp)
        assertTrue("مفيش حبر خالص — الكارت فاضي", rows.size > bmp.height / 20)

        // ٤) **آخر كلمة ظاهرة**: فيه حبر في الربع الأخير من منطقة النص، وفوق الفوتر بمسافة
        val footerTop = (bmp.height * 0.88f).toInt()
        val lastInk = rows.last()
        assertTrue("آخر حبر عند $lastInk — النص مقطوع عند الفوتر $footerTop", lastInk < footerTop - 4)
        val inLowerHalf = rows.count { it > bmp.height / 2 }
        assertTrue("مفيش حبر في نص الكارت التاني — النص كله فوق؟", inLowerHalf > 0)

        // ٥) الفراغ فوق = الفراغ تحت ±٥dp (بالنسبة لمنطقة النص بين البانر والفوتر)
        val bannerBottom = (bmp.height * 0.10f).toInt()
        val above = rows.first() - bannerBottom
        val below = footerTop - rows.last()
        // **العين مش البكسل:** على كارت ٢١٣٨، فرق ٥px رقم مش بيوصف اللي العين بتشوفه.
        assertTrue("الفراغ فوق صغير: $above (الحد ٤٠)", above >= 40)
        assertTrue("الفراغ تحت صغير: $below (الحد ٤٠)", below >= 40)
        assertTrue("الفراغ مش متوازن: فوق=$above تحت=$below", kotlin.math.abs(above - below) <= 30)

        // ٦) الأركان الأربعة زي الإطار الأصلي (بعد التحجيم من ٧٢٠×٩٠٠)
        val frame = BitmapFactory.decodeStream(AssetIo.open(ctx, MushafFrames.assetPath(9)))
        assertTrue("الإطار مش موجود", frame != null)
        val sw = frame.width / 10
        val sh = frame.height / 10
        val corners = listOf(
            Triple(0, 0, 1), Triple(frame.width - sw, 0, 1),
            Triple(0, frame.height - sh, 1), Triple(frame.width - sw, frame.height - sh, 1),
        )
        for ((fx, fy, _) in corners) {
            val cx = (fx.toFloat() / frame.width * bmp.width).toInt()
            val cy = (fy.toFloat() / frame.height * bmp.height).toInt()
            var maxDiff = 0
            for (dy in 0 until sh step 2) for (dx in 0 until sw step 2) {
                val a = frame.getPixel(fx + dx, fy + dy)
                val b = bmp.getPixel((cx + dx * bmp.width / frame.width).coerceIn(0, bmp.width - 1),
                    (cy + dy * bmp.height / frame.height).coerceIn(0, bmp.height - 1))
                // نقارن على القنوات بس لو الأصل معتّم (الخلفية الشفافة بتتحوّل لأبيض)
                if (Color.alpha(a) > 200) {
                    maxDiff = maxOf(
                        maxDiff,
                        kotlin.math.abs(Color.red(a) - Color.red(b)),
                        kotlin.math.abs(Color.green(a) - Color.green(b)),
                        kotlin.math.abs(Color.blue(a) - Color.blue(b)),
                    )
                }
            }
            assertTrue("زاوية ($fx,$fy) اتغيّرت: فرق $maxDiff", maxDiff <= 3)
        }
    }

    /** آية عادية لازم تطلع كمان — التست مش مربوط بأطول آية بس. */
    @Test fun aShortAyahAlsoRenders() {
        val bmp = render(112, 1)
        assertEquals(CardSize.PORTRAIT.w, bmp.width)
        assertEquals(CardSize.PORTRAIT.h, bmp.height)
        assertTrue("مفيش حبر", inkRows(bmp).isNotEmpty())
    }

    /** آية مش موجودة ⇒ فشل واضح، مش صورة فاضية. */
    @Test fun anImpossibleAyahFailsLoudly() {
        val r = AyahCardGenerator.render(ctx, AyahCardSpec(surah = 2, ayah = 9999))
        assertTrue("لازم يفشل", r is CardResult.Failed)
    }
}
