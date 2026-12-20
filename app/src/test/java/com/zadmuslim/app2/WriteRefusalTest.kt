/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 2026-12-11 (F9): قرار «الكتابة اترفضت وليه». كل تست بيحمرّ لو رجع صمت تاني.
 */
class WriteRefusalTest {
    @Test fun aWritableAppRefusesNothing() = assertNull(WriteRefusal.reason(false, false, ""))

    @Test fun safeModeIsRefusedEvenWhenTheKeyIsFine() =
        assertEquals(WriteRefusal.SAFE, WriteRefusal.reason(true, false, ""))

    @Test fun safeModeWinsOverTheKeyReason() =
        assertEquals(WriteRefusal.SAFE, WriteRefusal.reason(true, true, "سبب تانى"))

    @Test fun aReadOnlyKeyGivesTheUsersOwnReason() =
        assertEquals("المفتاح غير متاح — التفضيلات للقراءة فقط", WriteRefusal.reason(false, true, "المفتاح غير متاح — التفضيلات للقراءة فقط"))

    @Test fun aReadOnlyKeyWithoutAReasonStillSaysSomething() =
        assertEquals(WriteRefusal.NO_KEY, WriteRefusal.reason(false, true, "   "))

    @Test fun theStatusLineIsEmptyOnlyOnSuccess() {
        assertEquals("", WriteRefusal.line(null))
        assertEquals(WriteRefusal.SAFE, WriteRefusal.line(WriteRefusal.SAFE))
    }
}
