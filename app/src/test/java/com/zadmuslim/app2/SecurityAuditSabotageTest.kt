/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * Proof that the security axis actually detects and repairs: a deliberate hole is planted, the audit must find it,
 * the repair must remove it, and the re-check must come back clean. Without this the axis would be decoration.
 * JVM (Robolectric), not a device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SecurityAuditSabotageTest {
    @Test
    fun plantedHoleIsFoundThenRepairedThenClean() {
        val ctx = RuntimeEnvironment.getApplication()
        KeyHolder.init(ctx)
        val dex = File(ctx.filesDir, "planted_payload.dex").also { it.writeBytes(ByteArray(64) { 1 }) }
        val loot = File(ctx.filesDir, "planted_loot.bin").also { it.writeBytes(ByteArray(8)) }
        loot.setReadable(true, false)                     // readable by every other app: the hole
        assertTrue("plant must exist", dex.isFile && loot.isFile)

        val before = SecurityAudit.run(ctx)
        val hole = before.first { it.name == "sec_storage_clean" }
        println("SEC_AXIS before=" + SecurityAudit.line(before))
        assertTrue("the audit must see the planted hole: " + hole.value, !hole.ok)

        val phase = SecurityAudit.repair(ctx)
        println("SEC_FIX found=${phase.found} fixed=${phase.fixed} remaining=${phase.remaining}")

        val after = SecurityAudit.run(ctx)
        val clean = after.first { it.name == "sec_storage_clean" }
        println("SEC_AXIS after=" + SecurityAudit.line(after))
        assertTrue("the repair must clear it: " + clean.value, clean.ok)
        assertTrue("the planted code file must be gone", !dex.exists())
        assertEquals("nothing may be left over", 0, phase.remaining.size)
    }
}
