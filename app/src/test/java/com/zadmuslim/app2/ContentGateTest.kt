/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** V18: the home screen must explain a closed pack instead of opening empty. */
class ContentGateTest {

    @Test
    fun sealedBuildSaysDownloadTheOriginal() {
        val m = ContentGate.message(0, "sealed to another certificate", packsReady = false, packError = null)
        assertEquals(ContentGate.SEALED, m)
        assertTrue(m!!.contains("نزّل النسخة الأصلية"))
        assertTrue(m.contains("غير موقّعة بالمفتاح الصحيح"))
        assertTrue(ContentGate.offerCheck(0, false))
    }

    @Test
    fun missingCertificateAlsoExplains() {
        val m = ContentGate.message(0, "no certificate", packsReady = false, packError = null)
        assertEquals(ContentGate.SEALED, m)
    }

    @Test
    fun closedPackWithKeysNamesThePack() {
        val m = ContentGate.message(4, "device key, 4 packs", packsReady = false, packError = "chunk 3 failed")
        assertEquals(ContentGate.PACKS, m)
        assertTrue(ContentGate.reason(4, "device key, 4 packs", false, "chunk 3 failed").contains("chunk 3 failed"))
        assertTrue(ContentGate.offerCheck(4, false))
    }

    @Test
    fun healthyStateShowsNothing() {
        assertNull(ContentGate.message(4, "device key, 4 packs", packsReady = true, packError = null))
        assertEquals("", ContentGate.reason(4, "device key, 4 packs", true, null))
        assertFalse(ContentGate.offerCheck(4, true))
    }

    @Test
    fun reasonIsNeverEmptyWhenTheGateShows() {
        for (k in listOf(0, 1)) for (r in listOf(false, true)) {
            val m = ContentGate.message(k, "sealed to another certificate", r, null)
            if (m != null) assertNotNull(ContentGate.reason(k, "sealed to another certificate", r, null))
            if (m != null) assertTrue(ContentGate.reason(k, "sealed to another certificate", r, null).isNotEmpty())
        }
    }
}
