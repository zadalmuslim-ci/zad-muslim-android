/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-11 (F9): الكتابة اللي بتترفض لازم تقول ليه. قبل كده `Store.setResume` كانت بترجع في صمت،
 * وشاشة القارئ كانت بتطبع «حُفظت العلامة» بعدها — تأكيد لحفظ مش موجود.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SilentWriteIsVisibleTest {

    @After fun clean() {
        SafeMode.reset()
        KeyHolder.resetAfterTest()
        Store.lastRefusal = null
        Store.resume.clear()
    }

    @Test fun aSafeModeSaveSaysWhyItDidNotHappen() {
        SafeMode.enter("توقيع التطبيق غير مطابق")
        val line = Store.setResume(5, 7)
        assertEquals(WriteRefusal.SAFE, line)
        assertNull("مافيش كتابة في الوضع الآمن", Store.resume[5])
        assertEquals("الشاشة بتعرض نفس السبب", line, Store.lastRefusal)
        assertTrue("السبب لازم يبان في السجل كمان",
            ErrLog.snapshot().any { it.contains("resume write refused") })
    }

    @Test fun aReadOnlyKeySaveNamesTheKey() {
        KeyHolder.simulateKeystoreFailure()
        val line = Store.setResume(6, 2)
        assertEquals(KeyHolder.why, line)
        assertNull(Store.resume[6])
    }

    @Test fun aNormalSaveReturnsNoLineAndWrites() {
        KeyHolder.resetAfterTest()
        assertNull("الحفظ الناجح ما بيرجعش رسالة", Store.setResume(7, 3))
        assertEquals(3, Store.resume[7])
        assertNull(Store.lastRefusal)
    }
}
