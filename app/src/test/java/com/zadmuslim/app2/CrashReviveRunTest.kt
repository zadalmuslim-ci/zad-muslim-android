/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * الإنعاش التلقائي بيتنفّذ فعلًا — مش سطر في ملف.
 *
 * بينادي نفس المدخل اللي `MainActivity` بيناديه، وبيتأكد إن المحرك اشتغل واتسجّل تقريره،
 * وإن السطر اللي المستخدم بيشوفه مبني على التقرير ده (نفس عدد الخطوات اللي اتنفّذت).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CrashReviveRunTest {

    @Test fun theAutomaticReviveRunsTheEngineAndRecordsTheReport() {
        val ctx = RuntimeEnvironment.getApplication()
        val r = CrashRevive.run(ctx)
        assertNotNull("الإنعاش التلقائي ما رجّعش تقرير", r)
        val report = r!!
        assertTrue("مفيش خطوات في التقرير", report.steps.isNotEmpty())
        assertNotNull("التقرير مش محفوظ — الشاشة والسجل مش هيشوفوه", CrashRevive.last)
        val line = CrashRevive.lastLine()
        assertNotNull("مفيش سطر للمستخدم", line)
        assertTrue("السطر مش بيقول إنه إنعاش تلقائي: $line", line!!.contains("إنعاش تلقائي"))
        assertTrue("عدد الخطوات في السطر مش من التقرير: $line", line.contains(report.steps.size.toString()))
        // كل خطوة لازم تكون مسجّلة في السجل — الإنعاش اللي بيسكت مش إنعاش.
        assertTrue(
            "الإنعاش مش مسجّل في سجل الأعطال",
            ErrLog.snapshot().any { it.contains("REVIVE_AUTO") },
        )
    }
}
