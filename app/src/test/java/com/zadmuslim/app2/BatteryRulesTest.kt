/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * Battery rule (صاحب المشروع, mandatory): minimum possible battery use.
 * 22:30: inexact AlarmManager allowed for in-app alerts; exact and repeating alarms banned.
 * 2026-12-05 (user decision): BroadcastReceiver and AppWidgetProvider are ALLOWED — they are manifest
 * components, not permissions — on the condition that there is no persistent wakelock and no polling:
 * the widget refreshes on a time change or when the app is opened, never on a timer.
 * The canaries below plant a wakelock and a polling loop and require the same scan to fail.
 */
class BatteryRulesTest {
    private val src = File("src/main/java/com/zadmuslim/app2").listFiles { x -> x.name.endsWith(".kt") }!!
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    /** Everything that still fails the build. Receivers are deliberately NOT here (user decision 2026-12-05).
     *  2026-12-11: `android.os.Handler` اتشال من القائمة وبقى الممنوع هو **الجدولة الدورية** بأسمائها
     *  (postDelayed/sendMessageDelayed/postAtTime/HandlerThread). السبب مقيس: الملف الوحيد في الشجرة اللي
     *  بيستخدم Handler هو ReaderTools.kt، وبيستخدمه في `main.post { }` **لمرة واحدة** عشان يرجّع رديفة
     *  TextToSpeech من خيط الـbinder للـmain. ده مش مؤقت ولا استهلاك في الخلفية، بس كان بيوقّع التست
     *  (الفحص كان بيمنع اسم الصنف مش السلوك). اللي المستخدم منعه هو الpolling، وهو لسه ممنوع بالنص. */
    private val banned = listOf(
        "setRepeating", "setInexactRepeating", "setAlarmClock",
        // 2026-12-05 (user order): Doze-safe is required, so a bare set/setExact is now the defect.
        // The *AndAllowWhileIdle variants do not contain these strings, so they still pass.
        "am.set(", "am.setExact(", ".setExact(", 
        "WakeLock", "FLAG_KEEP_SCREEN_ON", "keepScreenOn",
        "postDelayed", "sendMessageDelayed", "sendMessageAtTime", "postAtTime", "HandlerThread",
        "TimerTask", "java.util.Timer", "ScheduledExecutor",
        "scheduleAtFixedRate", "scheduleWithFixedDelay",
        "PeriodicWorkRequest", "WorkManager", "JobScheduler", "IntentService",
        "setInterval"
    )

    /**
     * A comment is not code: block comments are removed and a trailing " //" comment is cut, so a file that
     * merely names a banned call in prose is not a violation. The canary below pins that behaviour, and a
     * planted call in real code still fails.
     */
    private fun stripComments(text: String): String =
        text.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { l -> if (l.trimStart().startsWith("//")) "" else l.substringBefore(" //") }

    /**
     * `while (true)` is only a defect when the loop has no way out. A bounded read loop that ends on
     * `break`/`return` is not polling, so the token is judged per occurrence instead of banned outright.
     */
    private fun pollingLoops(text: String): List<String> {
        val out = mutableListOf<String>(); var i = text.indexOf("while (true)")
        while (i >= 0) {
            val body = text.substring(i, minOf(text.length, i + 800))
            if ("break" !in body && "return" !in body) out.add("while (true)")
            i = text.indexOf("while (true)", i + 1)
        }
        return out
    }

    /** The one scan both the gate and its canaries use. */
    private fun scan(text: String): List<String> = banned.filter { text.contains(it) } + pollingLoops(text)

    @Test fun noBackgroundWorkOrWakelocksInMainSource() {
        val hits = mutableListOf<String>()
        for (f in src) for (b in scan(stripComments(f.readText()))) hits.add("${f.name}: $b")
        if ("<service" in manifest) hits.add("AndroidManifest.xml: <service")
        for (f in src) {
            if (f.name == "AlarmScheduler.kt") continue
            if ("setExact(" in stripComments(f.readText())) hits.add("${f.name}: setExact( outside AlarmScheduler")
        }
        val sched = src.firstOrNull { it.name == "AlarmScheduler.kt" }?.let { stripComments(it.readText()) }
        if (sched != null && "setExact(" in sched)
            assertTrue("AlarmScheduler must check canScheduleExactAlarms before setExact", "canScheduleExactAlarms" in sched)
        assertEquals("battery rule violated: $hits", emptyList<String>(), hits)
    }

    /** Canary 1: a planted persistent wakelock must fail the same scan. */
    @Test fun canaryPlantedWakelockFails() {
        val planted = "val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, \"zad\")"
        assertTrue("scan missed a planted wakelock", scan(planted).contains("WakeLock"))
    }

    /** Canary 2: a planted polling loop must fail the same scan. */
    @Test fun canaryPlantedPollingFails() {
        assertTrue("scan missed a planted postDelayed", scan("main.postDelayed({ tick() }, 1000)").contains("postDelayed"))
        assertTrue("scan missed a planted delayed message", scan("h.sendMessageDelayed(m, 1000)").contains("sendMessageDelayed"))
        assertTrue("scan missed a planted timer", scan("Timer().scheduleAtFixedRate({}, 0, 1000)").contains("TimerTask").not() && scan("Timer().scheduleAtFixedRate({}, 0, 1000)").contains("scheduleAtFixedRate"))
        assertTrue("scan missed a planted repeat", scan("am.setRepeating(AlarmManager.RTC, 0, 1000, pi)").contains("setRepeating"))
        // العكس: قفزة واحدة للـmain مش مؤقت — وما ينفعش تفشل الفحص (2026-12-11).
        assertEquals("قفزة واحدة للـmain مش مخالفة", emptyList<String>(), scan("main.post { state = State.IDLE }"))
    }

    /** Canary 2b: an endless loop still fails, a bounded read loop passes. */
    @Test fun canaryEndlessLoopFailsBoundedLoopPasses() {
        assertTrue("scan missed an endless loop", scan("while (true) { Thread.sleep(1000) }").contains("while (true)"))
        assertEquals("a bounded read loop is not polling", emptyList<String>(),
            scan("while (true) { val n = r.read(b); if (n < 0) break; sb.append(b, 0, n) }"))
    }

    /** Canary 3: clean text must pass, otherwise the gate is noise. */
    @Test fun canaryCleanTextPasses() {
        assertEquals(emptyList<String>(), scan("val x = 1\nText(\"مرحبا\")"))
    }

    /** Receivers are allowed only as manifest components; services stay banned. */
    @Test fun receiversAllowedServicesBanned() {
        assertFalse("<service" in manifest)
        assertFalse("service in source", src.any { "<service" in it.readText() })
    }

    @Test fun strictModeOnInDebugBuild() {
        val t = src.first { it.name == "MainActivity.kt" }.readText()
        assertTrue("StrictMode thread policy missing", "StrictMode.setThreadPolicy" in t)
        assertTrue("StrictMode must be debug-only", "BuildConfig.DEBUG" in t)
    }

    @Test fun lazyDecodeOnlyNoEagerBackgroundDecompression() {
        val t = src.first { it.name == "Books.kt" }.readText()
        assertTrue("book reader must be a @Volatile holder, no background decoding", "@Volatile var reader" in t)
        assertFalse("no background thread inside Books.kt", "Thread {" in t)
    }

    /** Doze-safe (user order 2026-12-05): the one scheduler must use the *AndAllowWhileIdle variants. */
    @Test fun alarmsAreDozeSafe() {
        val t = stripComments(src.first { it.name == "AlarmScheduler.kt" }.readText())
        assertTrue("exact path must be Doze-safe", "setExactAndAllowWhileIdle(" in t)
        assertTrue("inexact path must be Doze-safe", "setAndAllowWhileIdle(" in t)
        assertTrue("exact path must stay behind the user grant", "canScheduleExactAlarms" in t)
        assertEquals("no bare set/setExact anywhere: " + scan(t), emptyList<String>(), scan(t))
    }

    /** Canary 4: a planted Doze-unsafe alarm must fail the same scan. */
    @Test fun canaryDozeUnsafeAlarmFails() {
        assertTrue("scan missed a planted bare set", scan("am.set(AlarmManager.RTC_WAKEUP, 0L, pi)").contains("am.set("))
        assertTrue("scan missed a planted bare setExact", scan("am.setExact(AlarmManager.RTC_WAKEUP, 0L, pi)").contains("am.setExact("))
    }

    /** The plan the report counts must name every file that actually schedules an alarm.
     *  2026-12-11: مسارين تسليح (دقيق/غير دقيق)، فالفحص لازم يشوف الاتنين — وإلا تذكير الجمعة بعد ما اتحوّل
     *  للمسار غير الدقيق كان بيخرج من الخطة ويبقى إيقاظًا غير محسوب. */
    @Test fun alarmPlanCoversEverySchedulerCallSite() {
        val callers = src.filter { it.name != "AlarmScheduler.kt" &&
            ("AlarmScheduler.scheduleOnce(" in it.readText() || "AlarmScheduler.scheduleInexact(" in it.readText()) }
            .map { it.nameWithoutExtension }.toSet()
        val declared = AlarmPlan.rows.map { it.source.substringBefore('.') }.toSet()
        assertEquals("alarm plan must name every scheduler call site", callers, declared)
    }

    /** Canary 5: naming a banned call in prose is not a violation; calling it is. */
    @Test fun canaryCommentIsNotAViolation() {
        assertEquals(emptyList<String>(), scan(stripComments("/** never use WakeLock or setRepeating here */\nval x = 1 // no Handler")))
        assertTrue(scan(stripComments("val x = 1\nval wl = pm.newWakeLock(1, \"z\")")).contains("WakeLock"))
    }
}
