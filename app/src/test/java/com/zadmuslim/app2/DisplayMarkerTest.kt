/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import zadcore.DisplayText
import java.io.File

/**
 * علامات البنية (`ms###` · `$BIO_MAN$`) — كاناري في الاتجاهين.
 *
 * **الاتجاه الأول (العرض)**: علامة موجودة في النص ⇒ ما توصلش للشاشة، والحروف العربية قبل = بعد.
 * **الاتجاه التاني (المحتوى)**: العلامات لسه في الملفات المشحونة — يعني الحل فلتر عرض مش حذف،
 * وقرار المالك «صفر حذف من المحتوى المشحون» متحقّق بالقياس.
 *
 * القياس على الملفات المشحونة نفسها (`src/main/assets/vol/data/oi_lz`)، مش على نموذج مصنوع:
 * نموذج مصنوع بيثبت إن الدالة بتشتغل، والملفات بتثبت إن الشكل الحقيقي للعلامة هو اللي اتغطّى.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DisplayMarkerTest {

    private fun letters(s: String): Int = s.count { it in '\u0621'..'\u064A' }

    // ── الاتجاه الأول: العرض ──────────────────────────────────────────────
    @Test fun msAnchorGluedBetweenArabicLettersNeverReachesTheScreen() {
        assertEquals("حتى ليبدو أن أحداث سيرة الهلالية",
            DisplayText.of("حتى ليبدو أن أحداثms01سيرة الهلالية"))
        assertEquals("وقال بعدها", DisplayText.of("وقال  ms0001  بعدها"))
        assertFalse(DisplayText.has(DisplayText.of("نص ms172 ونص ms1 ونص ms0048")))
    }

    @Test fun bioManMarkerNeverReachesTheScreen() {
        assertFalse(DisplayText.has(DisplayText.of("### \$BIO_MAN\$ ترجمة فلان")))
        assertFalse(DisplayText.has(DisplayText.of("ترجمة \$BIO_MAN\$ فلان")))
        assertEquals("ترجمة فلان", DisplayText.of("### \$BIO_MAN\$ ترجمة فلان"))
    }

    @Test fun arabicLettersBeforeEqualAfter() {
        val samples = listOf(
            "أحداثms01سيرة الهلالية",
            "### \$BIO_MAN\$ ترجمة فلان بن فلان",
            "قال ms1 ثم ms02 ثم ms0003",
        )
        for (s in samples) assertEquals(s, letters(s), letters(DisplayText.of(s)))
    }

    @Test fun cleanTextPassesThroughAsTheSameObject() {
        val t = "نص عادي بدون أي مرساة، فيه كلمة ms بلا أرقام."
        assertSame(t, DisplayText.of(t))
    }

    @Test fun shapesThatAreNotMarkersAreLeftAlone() {
        // `ms` بلا أرقام، وأرقام عربية-هندية (مش شكل OpenITI) — ما بتتشالش.
        assertEquals("ms هو اختصار، وms١٢ مش علامة", DisplayText.of("ms هو اختصار، وms١٢ مش علامة"))
    }

    // ── الاتجاه التاني: المحتوى المشحون ──────────────────────────────────
    @Test fun shippedCorpusStillCarriesTheMarkersAndDisplayRemovesThem() {
        val dir = File("src/main/assets/vol/data/oi_lz")
        assertTrue("مجلد الكوربس المشحون مش موجود: ${dir.absolutePath}", dir.isDirectory)
        val files = dir.listFiles { f -> f.name.endsWith(".lzma") }?.sortedBy { it.name } ?: emptyList()
        assertTrue("صفر ملف مشحون — القياس مش مقيس", files.isNotEmpty())

        var markers = 0
        var leftover = 0
        var letterDelta = 0
        var withMarkers = 0
        for (f in files) {
            val bytes = when (val r = LazyData.decode(f.readBytes())) {
                is LazyData.Result.Ok -> r.bytes
                is LazyData.Result.Bad -> throw IllegalStateException("${f.name}: ${r.reason}")
            }
            val raw = String(bytes, Charsets.UTF_8)
            val shown = DisplayText.of(raw)
            val before = Regex("ms[0-9]+").findAll(raw).count() + Regex("\\\$[ \\t]*BIO_MAN\\\$").findAll(raw).count()
            if (before > 0) withMarkers++
            markers += before
            leftover += Regex("ms[0-9]+").findAll(shown).count() + Regex("\\\$[ \\t]*BIO_MAN\\\$").findAll(shown).count()
            letterDelta += kotlin.math.abs(letters(raw) - letters(shown))
        }
        println("DISPLAY_MARKERS files=${files.size} with_markers=$withMarkers markers=$markers leftover=$leftover letter_delta=$letterDelta")
        // الاتجاه التاني: المحتوى لسه فيه العلامات — الحل مش حذف.
        assertTrue("صفر علامة في المحتوى المشحون: الفلتر مش مقيس (العلامات اتشالت من المحتوى؟)", markers > 0)
        // الاتجاه الأول على الشكل الحقيقي: ولا علامة بتوصل للعرض.
        assertEquals("علامة بنية باقية في نص العرض", 0, leftover)
        assertEquals("الفلتر غيّر حروفًا عربية", 0, letterDelta)
    }
}
