/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.graphics.Color
import org.junit.Test

/**
 * غلاف كل كتاب: مقيس، مش موصوف.
 *
 * أربع دعاوى في أمر محمد («كل كتب هيبقى ليه غلاف واضح في البرنامج») لازم تبقى أرقام:
 *  ١. **مفيش كتاب بلا غلاف** — كل صف ظاهر في الكتالوج المشحون بيطلع له غلاف.
 *  ٢. **مفيش غلافين متطابقين** — البصمة (العلم + العنوان) مختلفة لكل كتاب.
 *  ٣. **الغلاف مقروء** — الحبر على الورقة فوق حد النص الصغير، والأبيض على شيب العلم كمان، في الوضعين.
 *  ٤. **لون العلم بيفرّق العلوم** — كل علم له درجة، ومفيش علمين بنفس الدرجة.
 *
 * التست بيقرا نفس الملف اللي التطبيق بيقراه (`src/main/assets/oi_books.json`)، وبيشغّل نفس الدالة
 * اللي الشاشة بتشغّلها ([BookCoverArt.assign]).
 */
class BookCoverTest {

    private fun catalogue(): OiLib {
        val text = File("src/main/assets/oi_books.json").readText()
        return requireNotNull(Oi.load(text)) { "the shipped catalogue must parse" }
    }

    @Test fun everyVisibleBookGetsItsOwnCover() {
        val lib = catalogue()
        val art = BookCoverArt.assign(lib.books)
        assertEquals("every visible book must have a cover", lib.books.size, art.size)
        for (b in lib.books) assertTrue("no cover for " + b.key, art.containsKey(b.key))
        val signatures = lib.books.map { art.getValue(it.key).signature }
        assertEquals("no two books may share a cover", signatures.size, signatures.toSet().size)
        println("COVERBOOKS visible=${lib.books.size} covers=${art.size} distinct=${signatures.toSet().size}")
    }

    @Test fun everyIlmHasItsOwnColour() {
        val hues = listOf(
            DesignTokens.COVER_HUE_TAFSIR, DesignTokens.COVER_HUE_HADITH, DesignTokens.COVER_HUE_FIQH,
            DesignTokens.COVER_HUE_AQIDA, DesignTokens.COVER_HUE_SIRA, DesignTokens.COVER_HUE_RAQAIQ,
            DesignTokens.COVER_HUE_LUGHA, DesignTokens.COVER_HUE_ADAB, DesignTokens.COVER_HUE_TAJWID,
            DesignTokens.COVER_HUE_TIBB, DesignTokens.COVER_HUE_MATN,
        )
        assertEquals("two disciplines share a hue", hues.size, hues.toSet().size)
        // أقرب درجتين لازم يبانوا مختلفين: ٢٠° على الأقل بين أى علمين.
        val sorted = hues.sorted()
        var worst = 360f
        for (i in 1 until sorted.size) worst = minOf(worst, sorted[i] - sorted[i - 1])
        assertTrue("two disciplines are too close in colour: " + worst + "°", worst >= 20f)
        println("COVERILM hues=" + hues.size + " closest_gap_deg=" + worst)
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
                val k = BookCoverArt.contrast(c.ink, c.page)
                if (k < worst) { worst = k; worstKey = b.key + if (dark) "/dark" else "/light" }
                // الشيب: حبر أبيض على لون العلم — نفس الحد.
                val chip = BookCoverArt.contrast(Color(DesignTokens.COVER_CHIP_INK), c.chip)
                assertTrue("chip contrast " + chip + " on " + b.key + " is under the small-text floor",
                    chip >= DesignTokens.COVER_INK_MIN_CONTRAST)
            }
        }
        assertTrue("ink contrast " + worst + ":1 on " + worstKey + " is under the small-text floor",
            worst >= DesignTokens.COVER_INK_MIN_CONTRAST)
        println("COVERCONTRAST worst=" + worst + " on=" + worstKey + " floor=" + DesignTokens.COVER_INK_MIN_CONTRAST)
    }

    @Test fun aGrowingCatalogueStaysDistinct() {
        // الكتالوج المرشّح عليه پاتش ٣١٨ كتابًا: العنوان بيفضل فريد، والبصمة بتبني عليه.
        val books = (0 until 318).map {
            OiBook("k%03d".format(it), "sunna", "كتاب " + ar(it), "", "", "الكتاب - المؤلف (ت 100هـ) والنص في الملك العام", 1, null)
        }
        val art = BookCoverArt.assign(books)
        assertEquals("318 books must be 318 different covers", 318, art.values.map { it.signature }.toSet().size)
        println("COVERGROWTH books=318 distinct=" + art.values.map { it.signature }.toSet().size)
    }

    @Test fun authorAndYearsComeFromTheCatalogueOnly() {
        val lib = catalogue()
        var named = 0
        var years = 0
        for (b in lib.books) {
            val a = BookCoverArt.authorOf(b)
            assertTrue("author must never print the source placeholder", !a.contains("مؤلف الكتاب"))
            assertTrue("author must stay a name, not a sentence: " + a, a.length <= 40)
            if (a.isNotEmpty()) named++
            if (BookCoverArt.yearsOf(b).isNotEmpty()) years++
        }
        // مقيس على الكتالوج المشحون: سنة الوفاة في كل الـ٦٢، والمؤلف في ٢٢ صفًا (اللي بيقول
        // المصدر فيهم «مؤلف الكتاب» بيفضل بلا سطر مؤلف — مفيش اسم مختلق).
        // 2026-12-21 (قرار main): التست بيحمي **السلوك**، والعدد بيتطبع ويتحذّر — مش بوابة على داتا.
        // كل كتاب الكتالوج فيه له اسم صريح (`author_ar`) الغلاف لازم يعرض له اسم. والعدد الكلي
        // بيطلع في التقرير؛ لما ينزل بيطلع تحذير ظاهر بدل ما يوقّع التست.
        var withAuthorInData = 0
        for (b in lib.books) {
            if (b.authorAr.isEmpty()) continue
            withAuthorInData++
            assertTrue("الكتالوج فيه اسم والغلاف مش بيعرضه: " + b.key,
                BookCoverArt.authorOf(b).isNotEmpty())
        }
        println("COVERAUTHORS with=" + withAuthorInData + " of=" + lib.books.size + " shown=" + named)
        if (named < withAuthorInData) {
            println("::warning::COVERAUTHORS اسم في الكتالوج مش واصل للغلاف: shown=" + named + " with=" + withAuthorInData)
        }
        // السنة المعروضة لازم تكون سنة وفاة، مش تاريخ تحقق: «(تحقق ١٠ ديسمبر ٢٠٢٦)» كان بيطلع
        // «توفي حقق ١٠ ديسمبر ٢٠٢٦» على الغلاف. الصيغة مقفولة، والعدد مسموح ينقص واحد
        // (omm: سنة وفاته في معرّف ملف المصدر بس، فمفيش سطر سنة بدل رقم غلط).
        for (b in lib.books) {
            val y = BookCoverArt.yearsOf(b)
            if (y.isNotEmpty()) {
                assertTrue("year must be a death year, not a verification date: " + y + " on " + b.key,
                    Regex("^توفي [٠-٩]+هـ$").matches(y))
            }
        }
        // 2026-12-21: نفس القاعدة — كل كتاب الكتالوج فيه سنة وفاة، الغلاف لازم يعرضها. والعدد
        // اللي مش عنده سنة هو حالة المكتبة، بيتطبع ويتحذّر عليه ومش بيفشّل التست.
        var withYearInData = 0
        for (b in lib.books) {
            if (!Regex("\\(ت\\s*[0-9٠-٩]").containsMatchIn(b.note)) continue
            withYearInData++
            assertTrue("الكتالوج فيه سنة والغلاف مش بيعرضها: " + b.key,
                BookCoverArt.yearsOf(b).isNotEmpty())
        }
        println("COVERYEARS with=" + withYearInData + " of=" + lib.books.size + " shown=" + years)
        if (years < withYearInData) {
            println("::warning::COVERYEARS سنة في الكتالوج مش واصلة للغلاف: shown=" + years + " with=" + withYearInData)
        }
        println("COVERBYLINE authors=" + named + " years=" + years + " of=" + lib.books.size)
    }

    /**
     * سعة سلّم الدرجات: ٨ درجات × ٨ زخارف = ٦٤ تركيبة لكل مجموعة درجة. لو مجموعة واحدة عدّت ٦٤،
     * التوزيع بيفشل — فالبوابة بتطبع الرقم وتفشل بدل ما تصادم بصمت.
     */
    @Test fun toneLadderCapacityIsStatedNotSilent() {
        val lib = catalogue()
        val slots = DesignTokens.COVER_TONE_STEPS * DesignTokens.COVER_ORNAMENTS
        val perHue = lib.books.groupingBy { BookCoverArt.ilmOf(it.cat).hue }.eachCount()
        val largest = perHue.values.maxOrNull() ?: 0
        println("COVERCAP largest-hue-group=" + largest + " of " + slots)
        assertTrue("largest colour group " + largest + " is over the " + slots + " slots", largest <= slots)
        val art = BookCoverArt.assign(lib.books)
        val looks = art.values.map { Triple(it.ilm.hue, it.tone, it.orna) }
        assertEquals("two books share colour, tone and ornament", lib.books.size, looks.toSet().size)
    }
}
