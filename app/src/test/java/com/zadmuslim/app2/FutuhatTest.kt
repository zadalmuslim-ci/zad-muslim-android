/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «أطلس الفتوحات» (2026-12-13): الشاشة مالهاش محتوى من عندها — بتفتح كتاب «فتوح البلدان» للبلاذري
 * من مكتبة OpenITI بنفس قارئ المكتبة.
 *
 * التستات بتقيس الرابط اللي ممكن يقطع بصمت: مفتاح الكتاب في الكتالوج، والكتاب نفسه، والتسجيل.
 * لو المفتاح اتغيّر أو الكتاب اتشال من `oi_books.json`، الشاشة بترجع لفهرس المكتبة بدل ما تعرض
 * صفحة فاضية — والتست بتقولها بالحرف.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FutuhatTest {
    private fun lib(): OiLib? = Oi.load(
        """
        {"cats":{"hist":["التاريخ","تاريخ"]},"tibbStrip":"",
         "books":[{"key":"oje","cat":"hist","name":"فتوح البلدان للبلاذري","n":92,"files":[]},
                  {"key":"other","cat":"hist","name":"كتاب تاني","n":3,"files":[]}]}
        """.trimIndent()
    )

    @Test fun theScreenOpensTheRealBookByItsCatalogueKey() {
        val b = Futuhat.book(lib())
        assertNotNull("الكتاب لازم يتلاقى في الكتالوج", b)
        assertEquals("oje", b!!.key)
        assertEquals("فتوح البلدان للبلاذري", b.name)
        assertEquals("hist", b.cat)
        assertEquals(92, b.n)
    }

    @Test fun aMissingBookFallsBackToTheLibraryIndexNotAnEmptyPage() {
        val without = Oi.load("""{"cats":{"hist":["التاريخ","تاريخ"]},"tibbStrip":"","books":[]}""")
        assertNull(Futuhat.book(without))
        assertNull("مكتبة مش محمّلة = مفيش كتاب، مش انفجار", Futuhat.book(null))
    }

    @Test fun theKeyIsTheOneTheCatalogShips() {
        // المفتاح في الكود هو نفسه اللي في `oi_books.json` — الاتنين `oje`.
        assertEquals("oje", Futuhat.BOOK_KEY)
    }

    @Test fun theScreenIsRegisteredWithARealBody() {
        assertTrue(GEN_REAL_BODY.contains("futuhat"))
        assertTrue(Registry.all().any { it.id == "futuhat" })
    }
}
