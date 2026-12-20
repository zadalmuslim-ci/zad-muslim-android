/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11 — قرار قفل القارئ. القاعدة: الفشل بيقفل، مش بيفتح.
 * ده التست اللى كان بيفشل قبل التغيير: الحالة `decide(true, null)` — ملف مكتوب ومش بيتفك.
 */
class LockPolicyTest {
    @Test fun noStoredRequestMeansTheShippedDefault() {
        assertFalse("أول تشغيل: مفيش طلب محفوظ، والقفل مش مفعّل", LockPolicy.decide(false, null))
        assertFalse(LockPolicy.DEFAULT_ON)
    }

    @Test fun aStoredOnStaysOn() = assertTrue(LockPolicy.decide(true, "1"))

    @Test fun aStoredOffStaysOff() = assertFalse(LockPolicy.decide(true, "0"))

    /** الحالة اللى القفل وُجد عشانها: المفتاح ضاع، فالملف موجود ومش بيتفك. */
    @Test fun storedButUnreadableFailsClosed() {
        assertTrue("ملف موجود ومش مقروء = مقفول، مش مفتوح", LockPolicy.decide(true, null))
    }

    @Test fun anExceptionFailsClosed() = assertTrue(LockPolicy.onError())

    @Test fun whitespaceAroundTheValueIsTolerated() {
        assertTrue(LockPolicy.decide(true, " 1\n"))
        assertFalse(LockPolicy.decide(true, "0 "))
    }
}
