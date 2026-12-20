/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** قسم «السير الشعبية»: كل كتاب متاح لازم يوصل لملفه الخاص، والسير المرفوضة ما تدخلش أبدًا،
 *  وبانر «غير متاح» يفضل بنصه المعتمد حرفيًا. */
class FolkSiraTest {

    @Test fun everyAvailableBookResolvesToItsOwnFile() {
        for (e in FolkSira.available) {
            val b = FolkSira.book(e)
            assertEquals("data/oi_lz/${e.key}01.lzma", OiPaths.volumePath(b, 1))
        }
        // the two new books store their sections under "<key>1", the shape the pack already uses
        assertEquals("oir_hilal1", OiPaths.dbKey(FolkSira.book(FolkSira.available[0]), 1))
        assertEquals("oir_tabacina1", OiPaths.dbKey(FolkSira.book(FolkSira.available[1]), 1))
        // «الزير سالم» is a plain catalogue book: no parts, and the bare key is accepted too
        val oiz = FolkSira.book(FolkSira.available[2])
        assertTrue(oiz.parts.isEmpty())
        assertEquals("oiz1", OiPaths.dbKey(oiz, 1))
        assertTrue(OiPaths.dbKeys(oiz, 1).contains("oiz"))
    }

    @Test fun noScannedTextIsOffered() {
        // عنترة وبيبرس وسيف بن ذي يزن: نسخهم المتاحة مسح آلي غير مصحّح، فما ينفعش يكونوا «متاحين»
        for (key in listOf("oir_antara", "oir_baybars", "oir_sayf")) {
            assertFalse("$key must not be offered as a readable book",
                FolkSira.available.any { it.key == key })
            assertTrue("$key must be listed as unavailable", FolkSira.unavailable.any { it.key == key })
        }
    }

    @Test fun theUnavailableBannerIsTheApprovedText() {
        assertEquals(
            "السير الأصلية الكاملة لعنترة والظاهر بيبرس وسيف بن ذي يزن مش متاحة بترخيص مفتوح في نسخة سليمة. " +
                "المتاح نسخ مسح آلي غير مصحّحة فيها أخطاء بالآلاف، فمش بنعرضها. النص المعروض هنا تعريف بالسيرة مش السيرة نفسها.\n" +
                "سيرة سيف بن ذي يزن نفسها موجودة كاملة جوه «سيرة الملوك التباعنة» في قسم «متاح كاملًا».",
            FolkSira.MISSING
        )
    }

    @Test fun everyOfferedTextCarriesItsLicence() {
        for (e in FolkSira.available) {
            assertTrue("${e.key} has no licence line", e.lic.isNotBlank())
            assertTrue("${e.key} has no note", e.note.isNotBlank())
        }
    }
}
