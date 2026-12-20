/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11 — حكم مقاومة العبث. الفحص اللى ما قدرش يشتغل مش فحص نجح.
 * قبل التغيير: `/proc` غير مقروء ⇒ `Probe(false,false)` ⇒ "نضيف". التست ده بيثبت الحالة دى بقت غير نضيفة.
 */
class TamperPolicyTest {
    private fun why(dbg: Boolean = false, hooks: Boolean = false, blind: Boolean = false, debuggable: Boolean = false) =
        TamperPolicy.reasons(dbg, hooks, blind, debuggable)

    @Test fun aCleanProbeHasNoReasons() = assertTrue(why().isEmpty())

    @Test fun anUnreadableProbeIsNotClean() {
        assertEquals(listOf(TamperPolicy.BLIND), why(blind = true))
    }

    @Test fun aDebuggerOnAReleaseBuildIsReported() {
        assertEquals(listOf(TamperPolicy.DEBUGGER), why(dbg = true))
    }

    @Test fun hooksAreReportedEvenOnADebuggableBuild() {
        assertEquals(listOf(TamperPolicy.HOOKS), why(hooks = true, debuggable = true))
    }

    @Test fun aDebugBuildDoesNotBlockOnTheDebuggerOrOnBlindProbes() {
        assertTrue(why(dbg = true, blind = true, debuggable = true).isEmpty())
    }

    @Test fun everyReasonIsReportedOnceAndInOrder() {
        assertEquals(listOf(TamperPolicy.DEBUGGER, TamperPolicy.HOOKS, TamperPolicy.BLIND), why(dbg = true, hooks = true, blind = true))
    }
}
