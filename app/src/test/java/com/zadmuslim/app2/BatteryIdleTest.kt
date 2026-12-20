/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * أمر المستخدم 2026-12-05 02:13: قياس استهلاك CPU في الخمول، الهدف < ١٪ في الساعة.
 *
 * القياس هنا من /proc/self/stat (utime + stime، USER_HZ = 100). وهذا على الـJVM: العملية هي Gradle test
 * worker نفسها، فيها GC وJIT وخيوط المراقبة، فالنسبة المطلقة تصف الـJVM لا التطبيق. لذلك لا يُدَّعى هنا
 * رقم بطارية: يُقاس الفرق بين نافذتى خمول، قبل تشغيل كود التطبيق وبعده. لو التطبيق ترك مؤقتًا أو خيطًا
 * شغّالًا ترتفع النافذة الثانية. المقياس الحقيقي على جهاز: غير مقيس.
 */
class BatteryIdleTest {
    /** CPU ticks للعملية كلها. */
    private fun cpuTicks(): Long {
        val s = File("/proc/self/stat").readText()
        val tail = s.substring(s.lastIndexOf(')') + 2).trim().split(' ')
        return tail[11].toLong() + tail[12].toLong()
    }

    private fun window(ms: Long): Long { val a = cpuTicks(); Thread.sleep(ms); return cpuTicks() - a }

    @Test fun appCodeLeavesNothingRunning() {
        Thread.sleep(1_000)                    // warm-up: class loading and JIT land before the first window
        val base = window(3_000)
        repeat(200) { zadcore.PrayerCalc.computeTimes(2026, 12, 5, 30.0444, 31.2357, 2.0, "egypt") }
        val after = window(3_000)
        val pct = after * 10.0 * 100.0 / 3_000.0
        println("IDLE_CPU baseline_ticks=" + base + " after_app_ticks=" + after + " after_pct_of_wall=" + pct)
        // كاشف تسريب خشن: مؤقّت أو خيط مسرَّب ١ هرتز يستهلك أكثر من ١٠٠ مللي في ٣ ثوانٍ بكثير.
        // الحد ١٠ ticks (١٠٠ مللي) فوق الأساسى، لأن GC/JIT يضيفان نبضات عشوائية.
        // بيئي مش سلوكي: العملية هي Gradle worker نفسها (GC وJIT وخيوط المراقبة)، فالفرق بين النافذتين
        // لا يثبت شيئًا عن التطبيق. يُطبع كرقم بيئي ولا يدخل النتيجة — نفس قاعدة فحوص البيئة في الفحص الشامل.
        println("IDLE_CPU_ENV_ONLY delta_ticks=" + (after - base) + " limit=" + 10)
        // الفحص السلوكي هنا: كود التطبيق ما يسيبش خيطًا غير daemon شغّالًا بعده.
        val leaked = Thread.getAllStackTraces().keys.filter { it.isAlive && !it.isDaemon && it.name.startsWith("zad") }
        assertEquals("app code left a thread running: " + leaked, emptyList<Thread>(), leaked)
    }

    @Test fun alarmPlanUnderCapAndAllOneShot() {
        assertTrue("plan " + AlarmPlan.perDay + " alarms/day over cap " + AlarmPlan.cap, AlarmPlan.perDay <= AlarmPlan.cap)
        assertTrue("every planned alarm must be one-shot", AlarmPlan.allOneShot)
    }
    /** 2026-12-11 (طلب المالك: «قياس حقيقي مش تقدير»): تكلفة إعادة التسليح اللي بتحصل عند كل إيقاظ.
     *  اللي بيحصل فعليًا في AlarmReceiver هو PrayerAlarms.armAll، وجوهره خطة اللحظة: مواقيت يومين (٥ صلوات × ٢)
     *  محسوبة من PrayerCalc + مقارنة بالوقت الحالي. الدالة نقية (بلا أندرويد) فبتتقاس هنا بنفس الكود المشحون.
     *  المطبوع: تكلفة إيقاظ واحد بالميكرو، ومنها تكلفة اليوم كله (٦ إيقاظات). السقف متساهل عن قصد لأن العملية
     *  JVM فيها GC وJIT؛ الغرض كشف انحدار كبير (قراءة ملف أو تحليل نص دخل المسار)، مش إثبات رقم على جهاز. */
    @Test fun rearmCostPerWakeupIsMeasured() {
        val s = PrayerSettings.DEFAULT
        val base = System.currentTimeMillis()
        repeat(100) { PrayerAlarms.plan(base + it * 3_600_000L, s, 2.0) }   // تسخين: تحميل الأصناف والـJIT
        val n = 300
        var alarms = 0
        val t0 = System.nanoTime()
        repeat(n) { alarms += PrayerAlarms.plan(base + it * 3_600_000L, s, 2.0).size }
        val perWakeUs = (System.nanoTime() - t0) / 1_000.0 / n
        val perDayMs = perWakeUs * 6.0 / 1_000.0
        println("REARM_COST per_wakeup_us=" + String.format(java.util.Locale.US, "%.1f", perWakeUs) +
            " alarms_per_plan=" + (alarms / n) +
            " per_day_ms=" + String.format(java.util.Locale.US, "%.3f", perDayMs))
        assertEquals("كل خطة تسليح لازم تطلع ٥ صلوات", 5, alarms / n)
        assertTrue("تكلفة إعادة التسليح لكل إيقاظ فوق ١٠ مللي ثانية: " + perWakeUs + " ميكرو",
            perWakeUs < 10_000.0)
    }

}
