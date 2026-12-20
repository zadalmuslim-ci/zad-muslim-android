/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11 (F10): لو البرومبت رمى استثناء، المستخدم بيشوف سطر بدل زرار ميت.
 */
class BioPromptTest {
    private class NoHardware : RuntimeException("java.lang.IllegalStateException at /data/user/0/secret")

    @Test fun theLineNamesWhatHappened() {
        val line = BioPrompt.unavailable(NoHardware())
        assertTrue("لازم يقول إيه اللى حصل: $line", line.contains("البصمة"))
        assertTrue("نوع الاستثناء بيساعد التشخيص: $line", line.contains("NoHardware"))
    }

    @Test fun theExceptionMessageIsNeverShown() {
        val line = BioPrompt.unavailable(NoHardware())
        assertTrue("رسالة الاستثناء فيها مسار ومش المفروض تتعرض: $line", !line.contains("/data/user"))
        assertTrue(!line.contains("secret"))
    }

    @Test fun theLogLineCarriesOnlyTheType() {
        assertEquals("prompt failed: NoHardware", BioPrompt.logLine(NoHardware()))
    }

    @Test fun anOrdinaryThrowableStillGetsALine() {
        assertTrue(BioPrompt.unavailable(IllegalStateException()).contains("IllegalStateException"))
    }
}
