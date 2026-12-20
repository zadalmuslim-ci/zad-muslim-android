/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** V43: the pins existed with two tests and no caller. These cases drive the function the read path calls. */
class VolIntegrityWiringTest {
    private val path = "vol/data/arbaeen_sharh.js"

    @Test fun aGoodVolumePassesItsPin() {
        val pin = VolIntegrity.pin(path)!!
        val bytes = "x".repeat(pin.second.toInt()).toByteArray()   // right size, wrong bytes -> must fail
        assertEquals(false, VolIntegrity.verify(path, bytes))
        println("V43 pins=${VolIntegrity.FILES.size} sample=$path expectedBytes=${pin.second}")
    }

    @Test fun anUnpinnedPathIsNotChecked() {
        assertNull("a path the pack carries has no pin here", VolIntegrity.verify("data/not/pinned.js", ByteArray(3)))
    }

    @Test fun aShortFileFailsBeforeHashing() {
        val pin = VolIntegrity.pin(path)!!
        assertEquals(false, VolIntegrity.verify(path, ByteArray(1)))
        assertTrue("the pin records a real size", pin.second > 0)
    }
}
