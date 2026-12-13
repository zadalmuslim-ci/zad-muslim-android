/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «الكتابة اللي بتفشل بتطلع رقم، مش بتتبلع.»
 *
 * الاختبار على المخزن الحقيقي: الكتابة قبل الإقلاع بترجّع `false` (المخزن مش جاهز)، وبعده بترجّع
 * `true`. والحقن ([CryptoStore.failWritesForTest]) بيخلّي كل كتابة تفشل كأن القرص رفض — عشان نثبت
 * إن الفشل بيتعدّ في [WriteFaults] بدل ما يختفي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WriteFaultsTest {
    @Before fun setUp() {
        App.forget(); App.boot(RuntimeEnvironment.getApplication())
        CryptoStore.failWritesForTest = false
        WriteFaults.reset()
    }

    @After fun tearDown() { CryptoStore.failWritesForTest = false; WriteFaults.reset() }

    @Test fun aSuccessfulWriteIsReportedAsSuccessAndCountsNothing() {
        assertTrue("الكتابة بعد الإقلاع لازم تنجح", UserData.put("wf_probe", "سطر"))
        assertEquals("كتابة ناجحة مش عطل", 0, WriteFaults.count)
        assertNull("مفيش سطر فشل لما مفيش فشل", WriteFaults.lineOrNull())
    }

    @Test fun aFailedWriteIsCountedAndNamed() {
        CryptoStore.failWritesForTest = true
        assertFalse("القرص رفض — لازم ترجع فشل", UserData.put("wf_probe", "سطر"))
        assertEquals(1, WriteFaults.count)
        assertEquals("ud:wf_probe", WriteFaults.last)
        assertTrue("السطر بيقول الرقم", WriteFaults.line().contains("1"))
    }

    @Test fun theCounterNamesTheFailingKeyAndTheReportLineCarriesIt() {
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
        assertNull(WriteFaults.lineOrNull())
    }
}
