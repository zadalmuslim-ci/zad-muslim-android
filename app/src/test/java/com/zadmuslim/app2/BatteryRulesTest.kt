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
    /**
     * 2026-12-11 (توسيع النطاق): الفحص كان على `app` بس، فأي `Timer` أو `WorkManager` في `core`/`content`/
     * `zpk`/`cryptolab` كان بيعدّي بلا ما حد يشوفه. دلوقتي الخمسة في النطاق. مقيس عند التوسيع: صفر
     * مخالفة في الموديولات الأربعة، فالتوسيع مش بيفشّل حاجة قايمة.
     */
    private val roots = listOf(
        "src/main/java/com/zadmuslim/app2",
        "../core/src/main/kotlin/zadcore",
        "../content/src/main/kotlin/com/zadmuslim/content",
        "../zpk/src/main/kotlin/zpk",
        "../cryptolab/src/main/kotlin/cryptolab",
    )
    private val src: List<File> = roots.map { File(it) }.filter { it.isDirectory }
        .flatMap { d -> d.listFiles { x -> x.name.endsWith(".kt") }!!.toList() }
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    /** Everything that still fails the build. Receivers are deliberately NOT here (user decision 2026-12-05).
     *  2026-12-11: `android.os.Handler` اتشال من القائمة وبقى الممنوع هو **الجدولة الدورية** بأسمائها
     *  (postDelayed/sendMessageDelayed/postAtTime/HandlerThread). السبب مقيس: الملف الوحيد في الشجرة اللي
     *  بيستخدم Handler هو ReaderTools.kt، وبيستخدمه في `main.post { }` **لمرة واحدة** عشان يرجّع رديفة
     *  TextToSpeech من خيط الـbinder للـmain. ده مش مؤقت ولا استهلاك في الخلفية، بس كان بيوقّع التست
     *  (الفحص كان بيمنع اسم الصنف مش السلوك). اللي المستخدم منعه هو الpolling، وهو لسه ممنوع بالنص.
     *  2026-12-11 (توسيع تاني): `setInterval` اتشال — مفيش API بالاسم ده في Kotlin/Java/Android أصلًا،
     *  فوجوده في القائمة كان بيدّي إحساس بتغطية مش موجودة. */
    private val banned = listOf(
        "setRepeating", "setInexactRepeating", "setAlarmClock",
        "WakeLock", "FLAG_KEEP_SCREEN_ON", "keepScreenOn",
        "postDelayed", "sendMessageDelayed", "sendMessageAtTime", "postAtTime", "HandlerThread",
        "TimerTask", "java.util.Timer", "ScheduledExecutor",
        "scheduleAtFixedRate", "scheduleWithFixedDelay",
        "PeriodicWorkRequest", "WorkManager", "JobScheduler", "IntentService",
    )

    /**
     * أنماط بدل نصوص حرفية — عشان المسافة قبل القوس ما تفلّتش (2026-12-11، أغزر ثغرة في القائمة):
     * `am.setExact (` و`am.set (` كانوا بيعدّوا لأن الرمز كان `am.set(` بالحرف.
     *
     * **ليه `\.set\(` مش ممنوع بالجملة:** `.set(` مستخدمة ٨ مرات في كود شغّال بلا أي علاقة بالمنبّهات
     * (`c.set(Calendar.HOUR_OF_DAY, …)` في Friday.kt، و`quote.set(!quote.on)` في ReaderToolbar.kt)،
     * فحظرها بالجملة كان هيوقّع التست على كود سليم — فحص بيفشل زيادة بيفقد معناه. الأنماط تحت بتستهدف
     * مستقبل AlarmManager أو وسيطه الأول (اللي دايمًا ثابت من `AlarmManager.`) بالظبط.
     */
    private val bannedPatterns = listOf(
        // 2026-12-14: النمطين الأولين بقوا بيمسكوا **المستقبل** كمان (`am.` / `x.`)، لأن `scan` بترجّع النص
        // المطابق نفسه مش نص النمط. الكانيات بتدور على الرمز (`am.set(`) اللي المستخدم بيدوّر عليه في الكود،
        // وكانت بتفشل دايمًا لأن اللي كان بيرجع هو `\.\s*setExact\s*\(` — أي إن الكاناري ما كانتش
        // بتقيس حاجة، وأي عطل حقيقي كان هيعدّي بنفس السبب.
        Regex("""\b\w+\s*\.\s*setExact\s*\("""),
        Regex("""\b(?:am|alarmManager|alarmMgr)\s*\.\s*set\s*\("""),
        Regex("""\b\w+\s*\.\s*set\s*\(\s*AlarmManager\s*\."""),
        Regex("""newScheduledThreadPool"""),
        Regex("""newSingleThreadScheduledExecutor"""),
    )

    /** خدمة أذان أمامية واحدة مسموحة بسبب مكتوب — نفس القرار اللي في tools/power_audit.py (ALLOWED_SERVICES).
     *  قبل 2026-12-11 كان `<service` ممنوعًا بالجملة، والمالك أقر الخدمة في البوابة التانية، فالسجلتين
     *  بقوا متوافقين بدل ما واحدة تعدّي والتانية تفشل. أي خدمة تانية بالاسم = فشل. */
    private val allowedServices = setOf("AdhanService")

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

    /**
     * حلقات الكوروتين الدورية: `while (isActive) { … delay(…) … }` مش `while (true)` ولا أي رمز من القائمة،
     * فكانت غير مرئية تمامًا للفحص (2026-12-11). الشرط: الحلقة + `delay(` في نفس الملف — لأن
     * `while (isActive)` بلا تأخير بيتنفّذ مرة وينتهي، فمش دورة.
     */
    private fun coroutineLoops(text: String): List<String> =
        if (Regex("""while\s*\(\s*isActive\s*\)""").containsMatchIn(text) && "delay(" in text)
            listOf("while (isActive)+delay(") else emptyList()

    /** The one scan both the gate and its canaries use. */
    private fun scan(text: String): List<String> =
        banned.filter { text.contains(it) } +
            // النص المطابق مش نص النمط: الرسالة والكاناري بيتكلموا عن النداء اللي في الكود.
            bannedPatterns.mapNotNull { it.find(text)?.value } +
            pollingLoops(text) + coroutineLoops(text)

    /** أسماء الخدمات المعلنة في المانيفست — مصدر واحد للفحص وللكانية. */
    private fun serviceNames(text: String): Set<String> =
        Regex("""<service[^>]*android:name="\.?([A-Za-z0-9_.]+)""").findAll(text).map { it.groupValues[1] }.toSet()

    @Test fun noBackgroundWorkOrWakelocksInMainSource() {
        val hits = mutableListOf<String>()
        for (f in src) for (b in scan(stripComments(f.readText()))) hits.add("${f.name}: $b")
        for (s in serviceNames(manifest)) if (s !in allowedServices) hits.add("AndroidManifest.xml: <service $s")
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

    /** خدمة واحدة مسموحة بالاسم بسبب مكتوب (AdhanService) — وأي اسم تاني = فشل. */
    @Test fun receiversAllowedOneNamedServiceOnly() {
        assertTrue("unknown service in manifest: " + (serviceNames(manifest) - allowedServices),
            (serviceNames(manifest) - allowedServices).isEmpty())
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

    /** كانية ٦: المسافة قبل القوس ما تفلّتش — أخطر ثغرة كانت في القائمة (2026-12-11). */
    @Test fun canarySpaceBeforeParenIsCaught() {
        assertTrue("planted am.set ( escaped", scan("am.set (AlarmManager.RTC_WAKEUP, 0L, pi)").isNotEmpty())
        assertTrue("planted alarmMgr.setExact ( escaped", scan("alarmMgr.setExact (AlarmManager.RTC_WAKEUP, 0L, pi)").isNotEmpty())
        assertTrue("planted receiver-agnostic setExact escaped", scan("x.setExact (1, 2, 3)").isNotEmpty())
        assertTrue("planted set with an AlarmManager constant escaped", scan("thing.set (AlarmManager.RTC_WAKEUP, 0L, pi)").isNotEmpty())
        // والعكس: `.set(` على كائن تاني مش مخالفة — وإلا الفحص بيوقع على كود سليم (٨ مواضع في الشجرة).
        assertEquals("Calendar.set is not a violation", emptyList<String>(), scan("c.set(Calendar.HOUR_OF_DAY, h)"))
        assertEquals("a plain state setter is not a violation", emptyList<String>(), scan("quote.set(!quote.on)"))
    }

    /** كانية ٧: الجدولة عبر Executors المجدولة، مع إن طابور الكتابة العادي مسموح. */
    @Test fun canaryScheduledExecutorsAreCaught() {
        assertTrue("planted newScheduledThreadPool escaped", scan("Executors.newScheduledThreadPool(1)").isNotEmpty())
        assertTrue("planted newSingleThreadScheduledExecutor escaped", scan("Executors.newSingleThreadScheduledExecutor()").isNotEmpty())
        assertEquals("a plain single-thread queue is not a violation", emptyList<String>(), scan("Executors.newSingleThreadExecutor()"))
    }

    /** كانية ٨: حلقة كوروتين دورية، مع إن حلقة isActive بلا delay مش دورة. */
    @Test fun canaryCoroutinePeriodicLoopIsCaught() {
        assertTrue("planted periodic coroutine loop escaped", scan("scope.launch { while (isActive) { delay(60000); tick() } }").isNotEmpty())
        assertEquals("an isActive loop without delay is not periodic", emptyList<String>(),
            scan("scope.launch { while (isActive) { tick(); return@launch } }"))
    }

    /** كانية ٩: خدمة باسم غير مسموح لازم تتفشل، والمسموحة بالاسم ما تتفشلش. */
    @Test fun canaryUnknownServiceFails() {
        assertTrue("unknown service escaped",
            (serviceNames(manifest + "<service android:name=\".Spy\" android:exported=\"false\"/>") - allowedServices).isNotEmpty())
        assertTrue("the allowed service must pass", (serviceNames(manifest) - allowedServices).isEmpty())
    }
}
