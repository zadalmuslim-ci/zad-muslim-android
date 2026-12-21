/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * مشاركة الآية كصورة: التست بيفتح الصورة نفسها ويقيس **بكسلاتها**، مش نص الكود.
 *
 * اللي بيتقاس: الصورة مش فاضية · فيها أكتر من ٣ ألوان (يعني فيه إطار وزخرفة وخلفية، مش مستطيل لون واحد) ·
 * حجمها PNG أكبر من ٢ ك.ب · والكابشن بيقول اسم السورة ورقم الآية.
 *
 * **مش ترجمة ومش بديل عن مترجم** — وبيتشغّل في الـCI بس (مفيش SDK على جهازي).
 */
@RunWith(RobolectricTestRunner::class)
// 2026-12-21 (مقيس · رن 50710343000 على 3154a80): التست كانت بتقول «الصورة فيها ١ لون بس» — مستطيل
// فاضي. السبب مش المولّد: من غير `@GraphicsMode(NATIVE)` روبوليكتريك بيرسم على كانفس قديم مش بيرسم
// بكسلات، فالـbitmap بيرجع لون واحد. `AyahCardShotTest` اللي عندها NATIVE رندرت نفس الكارت بـ١٤٬٦٧٥ لون.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AyahCardPixelsTest {

    private val ctx get() = RuntimeEnvironment.getApplication()

    /**
     * **نص القرآن لازم يتحمّل قبل التوليد.** `Data.quran` بيتملّى من `MainActivity` في التطبيق،
     * وفي تست JVM بيفضل فاضي — فالمولّد بيرجّع «الآية ١ من سورة ١ مش موجودة» وهو شايف الأصول.
     * ده كان سبب الفشل، مش غياب الباك.
     */
    @org.junit.Before fun loadQuran() {
        if (Data.quran.isEmpty()) {
            val js = AssetIo.open(ctx, "quran.js").bufferedReader().use { it.readText() }
            Data.quran = zadcore.Quran.parse(js)
        }
        assertTrue("quran.js ما اتحمّلش — التوليد هيقول «الآية مش موجودة»", Data.quran.isNotEmpty())
    }

    private fun render(surah: Int, ayah: Int, size: CardSize = CardSize.PORTRAIT): Bitmap {
        val r = AyahCardGenerator.render(ctx, AyahCardSpec(surah = surah, ayah = ayah, template = 9, size = size))
        assertTrue("التوليد فشل: " + (r as? CardResult.Failed)?.reason, r is CardResult.Ok)
        return (r as CardResult.Ok).bitmap
    }

    private fun distinctColors(b: Bitmap): Int {
        val set = HashSet<Int>()
        var y = 0
        while (y < b.height) {
            var x = 0
            while (x < b.width) {
                set.add(b.getPixel(x, y))
                x += 7
            }
            y += 7
        }
        return set.size
    }

    private fun pngBytes(b: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    @Test fun cardIsARealImageNotAnEmptyRectangle() {
        val b = render(2, 255)
        assertEquals(CardSize.PORTRAIT.w, b.width)
        assertEquals(CardSize.PORTRAIT.h, b.height)
        val colors = distinctColors(b)
        assertTrue("الصورة فيها $colors لون بس — يعني مستطيل فاضي", colors > 3)
        val bytes = pngBytes(b)
        assertTrue("PNG أصغر من ٢ ك.ب (${bytes.size} بايت) — يعني مفيش محتوى", bytes.size > 2048)
        assertEquals("PNG لازم يبدأ بتوقيع PNG", 0x89.toByte(), bytes[0])
    }

    @Test fun captionCarriesTheSurahNameAndTheAyahNumber() {
        val cap = AyahCardGenerator.caption(2, 255)
        assertTrue("الكابشن مش فيه اسم السورة: $cap", cap.contains(AyahCardGenerator.surahName(2)))
        assertTrue("الكابشن مش فيه رقم الآية: $cap", cap.contains(ar(255)))
        assertEquals("سورة " + AyahCardGenerator.surahName(2) + " · الآية " + ar(255), cap)
    }

    @Test fun differentAyahsProduceDifferentImages() {
        // آية طويلة وآية قصيرة مينفعش يطلعوا نفس البكسلات — لو حصل، الرسم بيقرا نص واحد ثابت.
        val a = pngBytes(render(1, 1))
        val b = pngBytes(render(2, 255))
        assertTrue("آيتين مختلفتين طلّعوا نفس الصورة", a.size != b.size || !a.contentEquals(b))
    }

    @Test fun squareSizeIsHonoured() {
        val b = render(112, 1, CardSize.SQUARE)
        assertEquals(CardSize.SQUARE.w, b.width)
        assertEquals(CardSize.SQUARE.h, b.height)
    }

    @Test fun unknownAyahFailsLoudlyInsteadOfDrawingABlankCard() {
        val r = AyahCardGenerator.render(ctx, AyahCardSpec(surah = 1, ayah = 99_999))
        assertTrue("آية مش موجودة لازم ترجّع فشل بسبب", r is CardResult.Failed)
        assertNotNull((r as CardResult.Failed).reason)
    }

    @Test fun testCanDumpTheCardForReview() {
        // بيشتغل بس لو الـCI حطّ مسار: -Dayah.card.out=/tmp/card.png — عشان الصورة الحقيقية تتشاف.
        val out = System.getProperty("ayah.card.out") ?: return
        val b = render(2, 255)
        val f = File(out)
        f.parentFile?.mkdirs()
        f.writeBytes(pngBytes(b))
        assertTrue("الملف ما اتكتبش", f.length() > 2048)
    }
}
