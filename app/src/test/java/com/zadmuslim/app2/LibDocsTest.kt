/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * تعداد مستندات البحث النصّي (libSearchDocs) على ٣ كتب — الجزء اللي كان جوّه الـcomposable ومستحيل يتقاس.
 *
 * المقيس: كل كتب المكتبة بتتمشى · كتاب محتاج باك بيتخطّى من غير ما يوقف المشي · كتاب بلا أجزاء بيتخطّى ·
 * الإلغاء بيوقف بين الكتب · وكتب "direct" فصولها بتيجي من مسارها.
 */
class LibDocsTest {

    private fun book(key: String, name: String, src: String = "oi") =
        OiBook(key, "cat", name, "", "", "", 1, null, src = src)

    private fun lib(vararg books: OiBook) =
        OiLib(listOf("cat" to "تصنيف"), listOf("cat"), "", books.toList())

    private val oneVolume: (OiBook, String) -> List<BookVolume>? = { _, _ -> listOf(BookVolume(1, "الجزء ١", emptyList())) }
    private val oneSection: (OiBook, BookVolume) -> List<BookSection>? = { b, _ -> listOf(BookSection("فصل", "نص " + b.name)) }

    @Test fun everyBookInTheLibraryIsWalked() {
        val docs = libSearchDocs(
            lib(book("a", "كتاب أ"), book("b", "كتاب ب"), book("c", "كتاب ج")), "",
            // 2026-12-14: الكتب هنا وهمية ومفيش باك مفتوح في الـJVM، فـ`Oi.needsPack` الافتراضية بترجّع
            // true لكل كتاب والمسح بيرجّع صفر مستندات — التست كان بيقيس بوابة الباك مش المشي. الافتراض
            // الحقيقي متساب في مكانه، والتست بيستبدله صريحًا (زي ما الـKDoc بيقول) عشان يقيس المشي.
            needsPack = { false },
            volumes = oneVolume, sections = oneSection,
        ).toList()
        assertEquals(3, docs.size) // design: behavior
        assertEquals(listOf("كتاب أ", "كتاب ب", "كتاب ج"), docs.map { it.book })
        // وكاناري على نفس الاستبدال: الكتاب اللي محتاج باك لسه بيتخطّى فعلًا، والاستبدال مش إعفاء.
        val gated = libSearchDocs(
            lib(book("a", "كتاب أ")), "", needsPack = { true },
            volumes = oneVolume, sections = oneSection,
        ).toList()
        assertEquals("كتاب محتاج باك لازم يتخطّى", 0, gated.size) // design: behavior
    }

    @Test fun aBookThatNeedsAPackIsSkippedWithoutStoppingTheWalk() {
        val docs = libSearchDocs(
            lib(book("a", "كتاب أ"), book("b", "كتاب ب"), book("c", "كتاب ج")), "",
            needsPack = { it.key == "b" }, volumes = oneVolume, sections = oneSection,
        ).toList()
        assertEquals(2, docs.size) // design: behavior
        assertEquals(listOf("كتاب أ", "كتاب ج"), docs.map { it.book })
    }

    @Test fun aBookWithNoVolumesIsSkipped() {
        val docs = libSearchDocs(
            lib(book("a", "كتاب أ"), book("b", "كتاب ب")), "",
            needsPack = { false },   // 2026-12-14: نفس سبب التست اللي فوق — البوابة بتتقيس لوحدها.
            volumes = { b, _ -> if (b.key == "b") null else listOf(BookVolume(1, "", emptyList())) },
            sections = oneSection,
        ).toList()
        assertEquals(1, docs.size) // design: behavior
        assertEquals("كتاب أ", docs[0].book)
    }

    @Test fun cancellationStopsTheWalk() {
        var calls = 0
        val docs = libSearchDocs(
            lib(book("a", "كتاب أ"), book("b", "كتاب ب"), book("c", "كتاب ج")), "",
            cancelled = { calls++ >= 1 }, volumes = oneVolume, sections = oneSection,
        ).toList()
        assertTrue("لازم يوقف بدري، مش يكمل المكتبة", docs.size <= 1)
    }

    @Test fun aDirectBookTakesItsSectionsThroughTheDirectPath() {
        val seen = ArrayList<String>()
        libSearchDocs(
            lib(book("d", "كتاب مباشر", src = "direct")), "",
            volumes = oneVolume,
            sections = { b, _ -> seen.add(b.src); listOf(BookSection("فصل", "نص")) },
        ).toList()
        assertEquals(listOf("direct"), seen)
    }

    @Test fun everyParagraphOfEverySectionBecomesADocument() {
        val docs = libSearchDocs(
            lib(book("a", "كتاب أ")), "",
            needsPack = { false },   // 2026-12-14: نفس سبب التست الأول.
            volumes = { _, _ -> listOf(BookVolume(1, "", emptyList()), BookVolume(2, "", emptyList())) },
            sections = { _, v -> listOf(BookSection("فصل " + v.id, "سطر ١\nسطر ٢")) },
        ).toList()
        assertEquals(2, docs.size) // design: behavior
        assertEquals(listOf("سطر ١", "سطر ٢"), docs[0].paras)
    }
}
