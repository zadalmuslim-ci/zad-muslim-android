/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * نقطتا الحقن اللي كانت ACCEPT_UNTESTED:
 *  - NarratorCardsApp.rowsFor: صف تخرِيج قصير (أقل من ٣ أعمدة) كان بيوقع الشاشة.
 *  - KBank.hitFor: صف شارد قصير كان بيوقع البحث.
 * تست JVM خالص: مفيش أصول ولا Compose.
 */
class InjectionPointsTest {

    // ---------- NarratorCardsApp.rowsFor ----------

    @Test
    fun rowsFor_shortRow_isSkippedNotThrown() {
        val refs = listOf(
            intArrayOf(1, 2),        // قصير: عمودين — كان يرمي ArrayIndexOutOfBoundsException
            intArrayOf(1, 2, 3),     // سليم: ٣ أعمدة
            intArrayOf(9)            // أقصر
        )
        val out = NarratorCardsApp.rowsFor({ "صحيح البخاري" }, refs)
        assertEquals("صف واحد سليم بس", 1, out.size)
        assertEquals(3, out[0].num)
        assertEquals(2, out[0].row)
        assertEquals("صحيح البخاري", out[0].label)
    }

    @Test
    fun rowsFor_goodRow_carriesBookId() {
        val out = NarratorCardsApp.rowsFor({ "صحيح البخاري" }, listOf(intArrayOf(1, 7, 42)))
        assertEquals(1, out.size)
        assertTrue("bookId لازم يتحل من جدول READABLE", out[0].bookId.isNotEmpty())
        assertEquals(42, out[0].num)
        assertEquals(7, out[0].row)
    }

    @Test
    fun rowsFor_emptyInput_returnsEmpty() {
        assertTrue(NarratorCardsApp.rowsFor({ "" }, emptyList()).isEmpty())
    }

    // ---------- KBank.hitFor ----------

    private val snip: (String, String) -> String = { t, term -> "$t|$term" }

    @Test
    fun hitFor_shortRow_isNullNotThrown() {
        // ٣ أعمدة بس: العمود ٣ (النص) غايب — كان يرمي IndexOutOfBounds
        assertNull(KBank.hitFor("sr_bukhari", listOf<Any?>("k", 5.0, 7.0), listOf("كلمة"), snip))
        assertNull(KBank.hitFor("sr_bukhari", emptyList<Any?>(), listOf("كلمة"), snip))
    }

    @Test
    fun hitFor_goodRow_buildsHit() {
        val row = listOf<Any?>("k1", 5.0, 7.0, "نص فيه كلمة")
        val h = KBank.hitFor("sr_bukhari", row, listOf("كلمة"), snip)
        assertNotNull(h)
        assertEquals("k1", h!!.key)
        assertEquals(5, h.a)
        assertEquals(7, h.b)
        assertEquals("نص فيه كلمة|كلمة", h.text)
        assertEquals(KBank.label("sr_bukhari"), h.label)
    }

    @Test
    fun hitFor_termNotInText_isNull() {
        val row = listOf<Any?>("k1", 5.0, 7.0, "نص تاني")
        assertNull(KBank.hitFor("sr_bukhari", row, listOf("كلمة"), snip))
    }

    @Test
    fun hitFor_secondTermMissing_isNull() {
        val row = listOf<Any?>("k1", 5.0, 7.0, "فيه كلمة بس")
        assertNull(KBank.hitFor("sr_bukhari", row, listOf("كلمة", "غايب"), snip))
    }
}
