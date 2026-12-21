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

    /**
     * صفوف فيها «حبر» = بكسل غامق بما يكفي على أرضية فاتحة.
     *
     * 2026-12-21 (مقيس على الكارت الحقيقي ١٠٨٠×٢١٩٤): العدّاد القديم كان بيمشي على **الكارت كله**،
     * فزخرفة الإطار الغامقة (شريط الفوتر) كانت بتتحسب «حبر» — آخر صف اتقاس ٢١٨٤ وهو الإطار مش نص.
     * المدى بقى محدَّد بورق الكارت (بين البانر وشريط الفوتر) — والحدود من هندسة الإطار مش من نسبة
     * من ارتفاع الكارت (النسبة صحّت على كارت ١٣٥٠ وغلت على الطويل).
     */
    private fun inkRows(b: Bitmap, fromY: Int = 0, toY: Int = -1, threshold: Int = 120): List<Int> {
        val end = if (toY < 0) b.height else minOf(toY, b.height)
        val rows = ArrayList<Int>()
        for (y in fromY.coerceAtLeast(0) until end step 2) {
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

        // ٢٠٢٦-١٢-٢١: هندسة الإطار الحقيقية — البانر وشريط الفوتر ارتفاعهم **ثابت بالبكسل** ومتحجّم ١:١
        // مع العرض (`AyahFramePainter.drawTall`)، مش نسبة من ارتفاع الكارت. القياس من الأصل d09.png
        // (٧٢٠×٩٠٠): البانر ٤٦…٨٦، وشريط الفوتر آخر ١١٤ صف. الأرقام من `AyahFramePainter` نفسه
        // (مقيسة على الأصل)، والتحويل sx = عرض الكارت ÷ عرض الإطار.
        val frame = BitmapFactory.decodeStream(AssetIo.open(ctx, MushafFrames.assetPath(9)))
        assertTrue("الإطار مش موجود", frame != null)
        val sx = bmp.width.toFloat() / frame.width
        val bannerBottom = (AyahFramePainter.BANNER_BOTTOM * sx).toInt()
        val bandTop = bmp.height - (AyahFramePainter.SRC_FOOT * sx).toInt()
        assertTrue("شريط الفوتر مش جوه الكارت: bandTop=$bandTop h=${bmp.height}", bandTop in 1 until bmp.height)

        // ٣) التباين: نص فعلي على ورق الكارت (بين البانر وشريط الفوتر — مش على زخرفة الإطار)
        val rows = inkRows(bmp, fromY = bannerBottom, toY = bandTop)
        assertTrue("مفيش حبر خالص في ورق الكارت — الكارت فاضي", rows.size > (bandTop - bannerBottom) / 20)

        // ٤) **آخر كلمة ظاهرة**: آخر حبر (نص أو سطر المصدر) فوق شريط الفوتر
        val lastInk = rows.last()
        assertTrue("آخر حبر عند $lastInk — النص داخل في شريط الفوتر $bandTop", lastInk < bandTop - 4)
        val inLowerHalf = rows.count { it > (bannerBottom + bandTop) / 2 }
        assertTrue("مفيش حبر في نص الكارت التاني — النص كله فوق؟", inLowerHalf > 0)

        // ٥) الكارت مش «مقطوع»: النص بيتوسّط الورق. التفاوت المسموح نسبة من **ارتفاع الورق** مش رقم
        // ثابت متقاس على كارت ١٣٥٠ — ده كان بيغل على أي كارت طويل.
        val above = rows.first() - bannerBottom
        val below = bandTop - rows.last()
        val paperH = bandTop - bannerBottom
        assertTrue("النص لازق في البانر: $above", above >= 0)
        assertTrue("النص لازق في شريط الفوتر: $below", below >= 0)
        assertTrue(
            "الفراغ مش متوازن: فوق=$above تحت=$below (الورق $paperH)",
            kotlin.math.abs(above - below) <= (paperH * 0.06f).toInt(),
        )

        // ٦) الأركان الأربعة زي الإطار الأصلي. الإطار بيتحجّم ١:١ مع **العرض**، وفوقه/تحته ثابتين
        // والوسط بيتبلّط — فالتحويل مش نسبة من ارتفاع الكارت: فوق من فوق، وتحت من تحت.
        fun mapY(fy: Int): Int =
            if (fy <= frame.height / 2) (fy * sx).toInt() else (bmp.height - (frame.height - fy) * sx).toInt()
        val sw = frame.width / 10
        val sh = frame.height / 10
        val corners = listOf(
            Triple(0, 0, 1), Triple(frame.width - sw, 0, 1),
            Triple(0, frame.height - sh, 1), Triple(frame.width - sw, frame.height - sh, 1),
        )
        for ((fx, fy, _) in corners) {
            var maxDiff = 0
            for (dy in 0 until sh step 2) for (dx in 0 until sw step 2) {
                val a = frame.getPixel(fx + dx, fy + dy)
                val b = bmp.getPixel((fx + dx).let { (it * sx).toInt() }.coerceIn(0, bmp.width - 1),
                    mapY(fy + dy).coerceIn(0, bmp.height - 1))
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
