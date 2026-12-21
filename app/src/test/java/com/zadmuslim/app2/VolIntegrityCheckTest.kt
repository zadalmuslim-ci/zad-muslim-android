package com.zadmuslim.app2

import com.zadmuslim.app2.VolIntegrity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VolIntegrityCheckTest {
    private val path = VolIntegrity.FILES.keys.first()

    @Test fun pinnedPathWithWrongSizeIsBadWithReason() {
        val c = VolIntegrity.check(path, ByteArray(1))
        assertTrue(c is VolIntegrity.Check.Bad)
        assertTrue((c as VolIntegrity.Check.Bad).reason.startsWith("size"))
    }

    @Test fun unpinnedPathIsNotPinnedNotOk() {
        assertEquals(VolIntegrity.Check.NotPinned, VolIntegrity.check("data/not/pinned.js", ByteArray(3)))
        assertNull(VolIntegrity.verify("data/not/pinned.js", ByteArray(3)))
    }

    @Test fun wrongBytesAreBadWithShaReason() {
        val n = VolIntegrity.FILES.getValue(path).second.toInt()
        val c = VolIntegrity.check(path, ByteArray(n) { 7 })
        assertTrue(c is VolIntegrity.Check.Bad)
        assertTrue((c as VolIntegrity.Check.Bad).reason.startsWith("sha256"))
        assertEquals(false, VolIntegrity.verify(path, ByteArray(n) { 7 }))
    }
}
