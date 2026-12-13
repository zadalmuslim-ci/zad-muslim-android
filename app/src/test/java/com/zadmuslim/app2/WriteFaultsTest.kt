/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «الكتابة اللي بتفشل بتطلع رقم، مش بتتبلع.»
 * الاختبار على المخزن الحقيقي: قبل الإقلاع الكتابة بترجّع `false` (المخزن مقفول)، وبعده بترجّع `true`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WriteFaultsTest {
    @Before fun setUp() { WriteFaults.reset() }

    @Test fun aSuccessfulWriteIsReportedAsSuccessAndCountsNothing() {
        App.forget(); App.boot(RuntimeEnvironment.getApplication())
        assertTrue("الكتابة بعد الإقلاع لازم تنجح", UserData.put("wf_probe", "سطر"))
        assertEquals("كتابة ناجحة مش عطل", 0, WriteFaults.count)
    }

    @Test fun theCounterCountsAndNamesTheFailingKey() {
        WriteFaults.fail("ud:budget")
        WriteFaults.fail("ud:qada")
        assertEquals(2, WriteFaults.count)
        assertEquals("ud:qada", WriteFaults.last)
        assertEquals("  كتابات فاشلة: 2 (آخرها: ud:qada)", WriteFaults.line())
    }

    @Test fun resetClearsItForTheNextReport() {
        WriteFaults.fail("x")
        WriteFaults.reset()
        assertEquals(0, WriteFaults.count)
        assertEquals("  كتابات فاشلة: 0", WriteFaults.line())
    }
}
