/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * نقطتا الحقن: `NarratorCardsApp.rowsFor` و`KBank.hitFor`.
 *
 * 2026-12-14 (مراجعة مستقلة): الحراستان على طول الصف كانتا **كود ميت** — `KBank.shard()` بيبني كل صف
 * بـ٤ أعمدة (`if (row.size < 4) continue`)، و`NarratorIndex.hadiths()` بيبني `intArrayOf(b, r, n)`
 * بالطول ٣ بالبناء. اتشالوا. التستات هنا بتحرس **السلوك** (الصف السليم بيتحوّل صح، وعدم التطابق مش رفض)،
 * مش حراسة مش موجودة.
 *
 * العطل الحقيقي اللي اتقفل: العمود ٣ مش نص ⇒ الصف كان بيسقط بلا عدّ ولا اسم. بقى بيتسقّط باسمه في
 * `KBank.lastRejected`، والتست على الدالة النقية `hitFor` (النص جاهز) + على القايمة نفسها.
 */
class InjectionPointsTest {

    // ---------- NarratorCardsApp.rowsFor ----------

    @Test
    fun rowsFor_mapsEveryRowInOrder() {
        val refs = listOf(intArrayOf(1, 2, 3), intArrayOf(4, 5, 6))
        val out = NarratorCardsApp.rowsFor({ "صحيح البخاري" }, refs)
        assertEquals(2, out.size)
        assertEquals(3, out[0].num)   // ref[2] = رقم الحديث
        assertEquals(2, out[0].row)   // ref[1] = رقم الصف
        assertEquals(6, out[1].num)
        assertEquals(5, out[1].row)
    }

    @Test
    fun rowsFor_goodRow_carriesBookId() {
        val out = NarratorCardsApp.rowsFor({ "صحيح البخاري" }, listOf(intArrayOf(1, 7, 42)))
        assertEquals(1, out.size)
        assertTrue("bookId لازم يتحل من جدول READABLE", out[0].bookId.isNotEmpty())
        assertEquals("صحيح البخاري", out[0].label)
    }

    @Test
    fun rowsFor_emptyInput_returnsEmpty() {
        assertTrue(NarratorCardsApp.rowsFor({ "" }, emptyList()).isEmpty())
    }

    // ---------- KBank.hitFor ----------

    private val snip: (String, String) -> String = { t, term -> "$t|$term" }
    private fun row() = arrayOf<Any?>("k1", 5.0, 7.0, "نص فيه كلمة")

    @Test
    fun hitFor_goodRow_buildsHit() {
        val h = KBank.hitFor("sr_bukhari", row(), "نص فيه كلمة", listOf("كلمة"), snip)
        assertNotNull(h)
        assertEquals("k1", h!!.key)
        assertEquals(5, h.a)
        assertEquals(7, h.b)
        assertEquals("نص فيه كلمة|كلمة", h.text)
        assertEquals(KBank.label("sr_bukhari"), h.label)
    }

    @Test
    fun hitFor_termNotInText_isNull() {
        // null هنا = «مفيش تطابق»، وده طبيعي — مش رفض ومش عطل.
        assertNull(KBank.hitFor("sr_bukhari", row(), "نص تاني", listOf("كلمة"), snip))
    }

    @Test
    fun hitFor_secondTermMissing_isNull() {
        assertNull(KBank.hitFor("sr_bukhari", row(), "فيه كلمة بس", listOf("كلمة", "غايب"), snip))
    }

    @Test
    fun hitFor_missingKeyAndNumbers_degradeToEmptyNotCrash() {
        // صف سليم الطول لكن قيمه مش من النوع المتوقع: المفتاح والأرقام ترجع فاضية/صفر، والنص يفضل هو الحكم.
        val odd = arrayOf<Any?>(null, "٥", null, "نص فيه كلمة")
        val h = KBank.hitFor("sr_bukhari", odd, "نص فيه كلمة", listOf("كلمة"), snip)
        assertNotNull(h)
        assertEquals("", h!!.key)
        assertEquals(0, h.a)
        assertEquals(0, h.b)
    }
}
