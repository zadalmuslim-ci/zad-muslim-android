/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * الاختبار السالب للعيب الأخطر في الشجرة (2026-12-13).
 *
 * الادعاء اللي بيتقاس: `UserData.put`/`add`/`removeAt`/`setFlag`/`setInput` بترجّع فشل لما القرص
 * يرفض، **والصف مش بيتخزن**. قبل الإصلاح كانت كلهم `Unit` والنتيجة بتترمي: المستخدم يضيف ورد،
 * الشاشة تعرضه، وبعد إعادة التشغيل يروح — بلا رسالة وبلا سجل.
 *
 * الحقن: `CryptoStore.failWritesForTest` بيخلّي `commit` ترجّع `false` قبل أي كتابة — نفس اللي بيحصل
 * لما القرص يرفض، من غير ما نلمس الملفات.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UserDataWriteFaultTest {
    private val id = "notes"

    @Before fun setUp() {
        App.forget(); App.boot(RuntimeEnvironment.getApplication())
        CryptoStore.failWritesForTest = false
        WriteFaults.reset()
        assertTrue("تصفير السجل قبل كل تست", UserData.put(id, ""))
        WriteFaults.reset()
    }

    @After fun tearDown() { CryptoStore.failWritesForTest = false; WriteFaults.reset() }

    @Test fun addReportsFailureAndStoresNothing() {
        CryptoStore.failWritesForTest = true
        assertFalse("put لازم تقول إن الحفظ فشل", UserData.add(id, UDRow("ورد الصباح", "", 1L)))
        assertEquals("كل محاولة فاشلة بتتعدّ", 1, WriteFaults.count)
        assertTrue("الصف مش محفوظ — القراءة من المخزن فاضية", UserData.rows(id).isEmpty())
    }

    @Test fun setFlagReportsFailureAndKeepsTheStoredValue() {
        assertTrue(UserData.setFlag(id, "on", true))
        CryptoStore.failWritesForTest = true
        assertFalse(UserData.setFlag(id, "on", false))
        assertEquals("المفتاح فضل زي ما هو", true, UserData.flags(id)["on"])
    }

    @Test fun setInputAndRemoveAtReportFailureToo() {
        assertTrue(UserData.setInput(id, "الدخل", 500L))
        CryptoStore.failWritesForTest = true
        assertFalse(UserData.setInput(id, "الدخل", 900L))
        assertEquals("المدخل القديم هو المحفوظ", 500L, UserData.inputs(id)["الدخل"] ?: -1L)

        CryptoStore.failWritesForTest = false
        assertTrue(UserData.add(id, UDRow("صف", "", 0L)))
        CryptoStore.failWritesForTest = true
        assertFalse(UserData.removeAt(id, 0))
        assertEquals("الصف لسه موجود", 1, UserData.rows(id).size)
    }

    @Test fun theSameWriteSucceedsWhenTheStoreComesBack() {
        CryptoStore.failWritesForTest = true
        assertFalse(UserData.add(id, UDRow("ورد", "", 1L)))
        CryptoStore.failWritesForTest = false
        assertTrue(UserData.add(id, UDRow("ورد", "", 1L)))
        assertEquals(1, UserData.rows(id).size)
        assertEquals("ورد", UserData.rows(id)[0].title)
        assertEquals("الفشل القديم فضل متعدّد — مفيش محو", 1, WriteFaults.count)
    }

    @Test fun removeAtOutsideTheRangeIsNotAFailure() {
        assertTrue("مفيش حاجة تتشال ⇒ مفيش فشل", UserData.removeAt(id, 3))
    }
}
