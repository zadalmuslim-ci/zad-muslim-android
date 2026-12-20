/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * غلاف كل كتاب: مقيس، مش موصوف.
 *
 * ثلاث دعاوى في أمر محمد («كل كتب هيبقى ليه غلاف واضح في البرنامج») لازم تبقى أرقام مش كلام:
 *  ١. **مفيش كتاب بلا غلاف** — كل صف ظاهر في الكتالوج المشحون بيطلع له غلاف.
 *  ٢. **مفيش غلافين متطابقين** — بصمة كل غلاف مختلفة، والكتب المتجاورة لونها متباعد مش متقارب.
 *  ٣. **الغلاف مقروء** — حبره على أغمق نقطة في تدرّجه فوق حد النص الصغير، في الوضعين الفاتح والغامق.
 *
 * التست بيقرا نفس الملف اللي التطبيق بيقراه (`src/main/assets/oi_books.json`)، مش نسخة مصغّرة،
 * وبيشغّل نفس الدالة اللي الشاشة بتشغّلها ([BookCoverArt.assign]).
 */
class BookCoverTest {

    private fun catalogue(): OiLib {
        val text = File("src/main/assets/oi_books.json").readText()
        return requireNotNull(Oi.load(text)) { "the shipped catalogue must parse" }
    }

    private fun synthetic(n: Int): List<OiBook> =
        (0 until n).map { OiBook("k%03d".format(it), "sunna", "كتاب " + ar(it), "", "", "الكتاب - المؤلف (ت 100هـ) والنص في الملك العام", 1, null) }

    @Test fun everyVisibleBookGetsItsOwnCover() {
        val lib = catalogue()
        val art = BookCoverArt.assign(lib.books)
        assertEquals("every visible book must have a cover", lib.books.size, art.size)
        for (b in lib.books) assertTrue("no cover for " + b.key, art.containsKey(b.key))
        val signatures = lib.books.map { art.getValue(it.key).signature }
        assertEquals("no two books may share a cover", signatures.size, signatures.toSet().size)
        println("COVERBOOKS visible=${lib.books.size} covers=${art.size} distinct=${signatures.toSet().size}")
    }

    @Test fun neighbouringBooksAreNotNeighbouringColours() {
        val lib = catalogue()
        val art = BookCoverArt.assign(lib.books)
        val sorted = lib.books.sortedBy { it.key }
        var worst = 360f
        for (i in 1 until sorted.size) {
            val a = art.getValue(sorted[i - 1].key).hue
            val b = art.getValue(sorted[i].key).hue
            val d = Math.abs(a - b).let { if (it > 180f) 360f - it else it }
            if (d < worst) worst = d
        }
        // الخطوة الأولى (١٩٧ من ٥١٢ خانة) بتخلي أقرب كتابين ~١٣٨°، فحد ٤٥° هامش واسع ومقيس.
        assertTrue("two neighbouring books are too close in colour: " + worst + "°", worst >= 45f)
        println("COVERHUE worst_gap_deg=" + worst)
    }

    @Test fun everyCoverIsReadableInLightAndDark() {
        val lib = catalogue()
        val art = BookCoverArt.assign(lib.books)
        var worst = Float.MAX_VALUE
        var worstKey = ""
        for (b in lib.books) {
            val a = art.getValue(b.key)
            for (dark in listOf(false, true)) {
                val c = BookCoverArt.colors(a, dark)
                for (ground in listOf(c.top, c.bottom)) {
                    val k = BookCoverArt.contrast(c.ink, ground)
                    if (k < worst) { worst = k; worstKey = b.key + if (dark) "/dark" else "/light" }
                }
            }
        }
        assertTrue("ink contrast " + worst + ":1 on " + worstKey + " is under the small-text floor",
            worst >= DesignTokens.COVER_INK_MIN_CONTRAST)
        println("COVERCONTRAST worst=" + worst + " on=" + worstKey + " floor=" + DesignTokens.COVER_INK_MIN_CONTRAST)
    }

    @Test fun aGrowingCatalogueStaysDistinct() {
        // الكتالوج المرشّح عليه پاتش ٣١٨ كتابًا؛ الغلاف بيتحسب من الترتيب، فلازم يفضل فريد على ٥١٢.
        val art = BookCoverArt.assign(synthetic(DesignTokens.COVER_SLOTS))
        val signatures = art.values.map { it.signature }
        assertEquals("512 books must still be 512 different covers", DesignTokens.COVER_SLOTS, signatures.toSet().size)
        val hues = art.values.map { it.hue }.toSet()
        assertEquals("every book must have its own hue", DesignTokens.COVER_SLOTS, hues.size)
        println("COVERGROWTH books=" + DesignTokens.COVER_SLOTS + " distinct=" + signatures.toSet().size)
    }

    @Test fun authorAndYearsComeFromTheCatalogueOnly() {
        val lib = catalogue()
        var named = 0
        var years = 0
        for (b in lib.books) {
            val by = BookCoverArt.bylineOf(b)
            assertTrue("byline must never print the source placeholder", !by.contains("مؤلف الكتاب"))
            if (BookCoverArt.authorOf(b).isNotEmpty()) named++
            if (BookCoverArt.yearsOf(b).isNotEmpty()) years++
        }
        // الرقمين مقيسين على الكتالوج المشحون (٦٢ صفًا ظاهرًا): المؤلف في ١٩ صفًا (الباقي مكتوب
        // «مؤلف الكتاب» في المصدر، فمايتعرضش على الغلاف)، وسنة الوفاة في ٦٢ — يعني كل كتاب على الأقل
        // بياخد سطر تعريف واحد، ومفيش سطر مختلق.
        assertTrue("authors resolved: " + named, named >= 19)
        assertEquals("every visible book must show a death year", lib.books.size, years)
        println("COVERBYLINE authors=" + named + " years=" + years + " of=" + lib.books.size)
    }
}
