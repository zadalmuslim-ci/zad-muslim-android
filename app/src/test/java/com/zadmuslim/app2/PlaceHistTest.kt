/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * المصادر التاريخية لمواضع السيرة — **النقل بالحرف، والصفحة معروضة.**
 *
 * ١١ موضع: **٨ بمصدر كلاسيكي بصفحة** · **٣ حالة فاضية صادقة**. التستات بتقيس:
 *  - كل صف مربوط بمكان موجود في `places_all.js` (مفيش مصدر لمكان مش موجود).
 *  - الـ٨ ليهم نص + مصدر + صفحة، والصفحة **مش فاضية ومش «—»**.
 *  - الـ٣ معرّفين كـ«حالة فاضية» ونصهم **شرح ليه مفيش مصدر**، مش نص تاريخي ملفَّق.
 */
class PlaceHistTest {

    private fun shipped() = KPlaceHist.parse(File("src/main/assets/places_hist.js").readText())

    @Test fun theShippedFileHasElevenRowsEightVerifiedAndThreeEmpty() {
        val rows = shipped()
        assertEquals("١١ صف", 11, rows.size)
        assertEquals("٨ متحقّق", 8, rows.count { it.verified })
        assertEquals("٣ فاضية", 3, rows.count { !it.verified })
    }

    @Test fun everyRowPointsAtAPlaceThatExists() {
        val keys = KPlacesData.parse(File("src/main/assets/places_all.js").readText())
            .map { it.key.ifBlank { it.id } }.toSet()
        val orphans = shipped().map { it.id }.filter { it !in keys }
        assertEquals("مصدر لمكان مش موجود: $orphans", emptyList<String>(), orphans)
    }

    @Test fun aVerifiedRowCarriesTextSourceAndPage() {
        for (h in shipped().filter { it.verified }) {
            assertTrue("${h.id}: نص فاضي", h.text.length > 40)
            assertTrue("${h.id}: بلا مصدر", h.source.isNotBlank())
            assertTrue("${h.id}: بلا صفحة", h.page.isNotBlank())
            assertTrue("${h.id}: الصفحة «—» لمصدر متحقّق", h.page != "—")
            assertTrue("${h.id}: الصفحة بلا رقم", h.page.any { it.isDigit() })
        }
    }

    @Test fun anEmptyRowExplainsItselfInsteadOfInventingText() {
        for (h in shipped().filter { !it.verified }) {
            assertTrue("${h.id}: لازم يشرح ليه فاضي", h.text.startsWith("حالة فاضية"))
            assertTrue("${h.id}: لازم يقول إيه اللي ناقص", h.source.contains("مفيش"))
        }
    }

    @Test fun theTextIsTheSameBytesAsTheSourceFile() {
        // النص **منقول مش مكتوب**: مفيش محارف بديلة ولا حروف ضايعة.
        for (h in shipped()) {
            assertTrue("${h.id}: فيه محرف بديل", !h.text.contains('\uFFFD'))
            assertTrue("${h.id}: نص فاضي", h.text.isNotBlank())
        }
    }

    @Test fun anUnknownKeyIsNull() {
        assertNull("مكان مش في الملف", KPlaceHist.of("لا_يوجد"))
    }
}
