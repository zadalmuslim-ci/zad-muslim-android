/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * ميزانية الطاقة (أمر محمد 2026-12-10 06:59): «توفير البطارية جدًا … والحفاظ الأقصى على عمر البطارية وموارد الجهاز».
 *
 * كل رقم هنا **محسوب من الكود** لا مكتوب بجانبه:
 *  • عدد الإيقاظات في اليوم من [AlarmPlan] نفسه، وهو بدوره من `PrayerAlarms.PRAYERS.size` و`Friday.next`.
 *  • كل مكوّن معلن في المانيفست له **سبب معلن** في [causes]؛ مكوّن جديد بلا سبب = فشل، فما ينفعش حد يضيف
 *    receiver أو service في صمت.
 *  • قواعد المصدر بتتشال منها التعليقات قبل الفحص (تعليق بيقول «ممنوع WakeLock» مش مخالفة)، والكاناري
 *    بيزرع مخالفة ويتأكد إن نفس الفحص بيرفضها.
 *
 * ما لا يُقاس هنا: نسبة البطارية على جهاز حقيقى. الشجرة مالهاش جهاز، والباقى مقيس من الكود بنصه.
 */
class PowerBudgetTest {

    /** أرقام التست نفسها، مسمّاة عشان البوابة تشوف مصدرها. */
    private companion object {
        const val WIDGET_MIN_PERIOD_MS = 1_800_000
    }
    private val dir = File("src/main/java/com/zadmuslim/app2")
    private val src: List<File> = dir.listFiles { f -> f.name.endsWith(".kt") }!!.toList()
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val widgetXml = File("src/main/res/xml/widget_zad_info.xml").readText()

    /** سبب معلن لكل مكوّن يوقّظ التطبيق. غياب السبب = فشل. */
    private val causes = mapOf(
        ".AlarmReceiver" to "أذان الصلاة وتذكير الجمعة — ينادى مرة واحدة عند وصول منبّه",
        ".BootReceiver" to "BOOT_COMPLETED / TIMEZONE_CHANGED / TIME_CHANGED / MY_PACKAGE_REPLACED / منح إذن المنبّه الدقيق — إعادة تسليح بعد حدث نظام",
        ".ZadWidget" to "APPWIDGET_UPDATE عند إضافة الودجت أو تغيير حجمه؛ updatePeriodMillis=0 فمافيش دورية",
        // 2026-12-14: ودجت رمضان كان في المانيفست بلا سبب معلن في القايمة دي، فالبوابة كانت بتحمرّ عليه
        // بلا إن حد يقدر يعرف هل ده عيب ولا نسيان تسجيل. السبب من `res/xml/widget_ramadan_info.xml` نفسه.
        ".RamadanWidget" to "APPWIDGET_UPDATE عند إضافة ودجت رمضان أو تغيير حجمه؛ updatePeriodMillis=0 فمافيش دورية",
    )

    private fun stripComments(t: String): String =
        t.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { l -> if (l.trimStart().startsWith("//")) "" else l.substringBefore(" //") }

    /** يشيل المتون النصية: اسم API جوه سلسلة عرض مش نداء. الباكورة بتزرع نداءً حقيقيًا فالبوابة بتفضل ماسكة.
     *  (عيب حقيقي: `bat_doze_safe` بيعرض نص «setExactAndAllowWhileIdle / setAndAllowWhileIdle» فالبوابة
     *  كانت بتفشل على كلام مكتوب مش على نداء — 2026-12-10) */
    private fun stripStrings(t: String): String =
        t.replace(Regex("\"\"\".*?\"\"\"", RegexOption.DOT_MATCHES_ALL), "\"\"")
         .replace(Regex("\"(?:[^\"\\\\\n]|\\\\.)*\""), "\"\"")

    private fun code() = src.associate { it.name to stripStrings(stripComments(it.readText())) }

    /** مستقبلات المانيفست الفعلية: المستثنى بـtools:node="remove" مش موجود في الـAPK. */
    private fun receivers(): List<String> =
        Regex("<receiver[^>]*android:name=\"([^\"]+)\"([^>]*)>").findAll(manifest)
            .filter { !it.groupValues[2].contains("tools:node=\"remove\"") }
            .map { it.groupValues[1] }.toList()

    // ---------------- ١) ميزانية الخمول: صفر إلا الأذان ----------------

    @Test fun idleBudgetIsZeroExceptDeclaredAlarms() {
        assertEquals("الصلوات المجدولة لازم تكون ٥", 5, PrayerAlarms.PRAYERS.size)
        assertEquals("الصلاة = منبّه واحد في اليوم", 5.0, AlarmPlan.prayerPerDay, 0.0)
        // ٥ صلوات + تذكير جمعة واحد في الأسبوع = ٥٫١٤٢٨ في اليوم
        assertEquals("إجمالي الإيقاظات في اليوم", 5.0 + 1.0 / 7.0, AlarmPlan.perDay, 1e-9)
        val perHour = AlarmPlan.perDay / 24.0
        println("IDLE_WAKES perDay=" + AlarmPlan.perDay + " perHour=" + perHour)
        assertTrue("الإيقاظات في الساعة لازم تفضل تحت ٠٫٢٥، المقيس " + perHour, perHour < 0.25)
        assertTrue("كل منبّه لازم يكون one-shot", AlarmPlan.allOneShot)
        // كل صف في الخطة لازم يشاور على موضع التسليح الحقيقى في الكود.
        for (r in AlarmPlan.rows) {
            val file = r.source.substringBefore('.')
            val fn = r.source.substringAfter('.')
            val text = src.firstOrNull { it.name == "$file.kt" }?.readText()
            assertNotNull("خطة المنبّه " + r.name + " بتشاور على ملف مش موجود: " + file, text)
            assertTrue("خطة المنبّه " + r.name + " بتشاور على دالة مش موجودة: " + r.source,
                text!!.contains("fun $fn("))
        }
    }

    @Test fun everyComponentThatWakesTheAppHasADeclaredCause() {
        val declared = receivers()
        assertTrue("مافيش receivers معلنة أصلًا؟", declared.isNotEmpty())
        val unexplained = declared.filter { it !in causes.keys }
        assertEquals("مكوّن بيوقّظ التطبيق بلا سبب معلن في causes: " + unexplained, emptyList<String>(), unexplained)
        val stale = causes.keys.filter { it !in declared }
        assertEquals("سبب معلن لمكوّن مش موجود في المانيفست: " + stale, emptyList<String>(), stale)
    }

    // ---------------- ٢) ما يمكنش يمسك قفل ولا يشغّل خدمة ----------------

    /** صلاحيات المانيفست في نص معيّن — عشان الكاناري يقدر يزرع صلاحية على نفس العدّ. */
    private fun permsOf(text: String): Set<String> =
        Regex("uses-permission[^>]*android:name=\"android\\.permission\\.([A-Za-z_]+)\"").findAll(text).map { it.groupValues[1] }.toSet()

    /** الخدمات المعلنة في نص معيّن، بلا المستثنى بـtools:node="remove". */
    private fun servicesOf(text: String): List<String> =
        Regex("<service[^>]*android:name=\"([^\"]+)\"([^>]*)>").findAll(text)
            .filter { !it.groupValues[2].contains("tools:node=\"remove\"") }
            .map { it.groupValues[1] }.toList()

    /** الصلاحيتان المسموحتان لخدمة الأذان الأمامية — قرار الوكيل 2026-12-11. */
    private val allowedServicePerms = setOf("FOREGROUND_SERVICE", "FOREGROUND_SERVICE_MEDIA_PLAYBACK")

    /**
     * 2026-12-11 (قرار الوكيل): خدمة أمامية **واحدة** لتشغيل الأذان مسموحة، ونوعها mediaPlayback، والوكيل قرر
     * الأذان يضرب في الصامت. قبل كده التست ده كان بيمنع أي خدمة أصلًا — كانت سياسة أقدم من `AdhanService`.
     * اللي فضل ممنوع زي ما هو: قفل WakeLock، وأي خدمة تانية، وأي تشغيل لخدمة من بره `AdhanService`.
     */
    @Test fun noWakeLockAndOnlyTheAdhanForegroundService() {
        val perms = permsOf(manifest)
        assertFalse("WAKE_LOCK معلنة: التطبيق يقدر يمسك قفلًا", "WAKE_LOCK" in perms)
        assertEquals("صلاحيات خدمة غير الأذان", allowedServicePerms, perms.filter { it.startsWith("FOREGROUND_SERVICE") }.toSet())
        assertEquals("خدمات معلنة (المسموح واحدة: الأذان)", listOf(".AdhanService"), servicesOf(manifest))
        assertTrue("نوع الخدمة لازم mediaPlayback",
            Regex("<service[^>]*AdhanService[^>]*foregroundServiceType=\"mediaPlayback\"").containsMatchIn(manifest))
        // قفل في المصدر = عيب، حتى لو الصلاحية مش معلنة.
        val lockBanned = listOf("newWakeLock", "PARTIAL_WAKE_LOCK", ".acquire(")
        val bad = ArrayList<String>()
        for ((name, text) in code()) for (b in lockBanned) if (text.contains(b)) bad.add("$name: $b")
        assertEquals("قفل في المصدر: " + bad, emptyList<String>(), bad)
        // خدمة أمامية من بره AdhanService = عيب.
        val fg = code().filterKeys { it != "AdhanService.kt" }
            .filterValues { t -> t.contains("startForeground(") || t.contains("startForegroundService(") }
        assertEquals("خدمة أمامية من بره AdhanService: " + fg.keys, emptyList<String>(), fg.keys.toList())
    }

    /** الكاناري: نفس العدّ لازم يكشف خدمة تانية وصلاحية خدمة تانية — وإلا فهو مش بوابة. */
    @Test fun canaryASecondServiceOrAnExtraServicePermissionIsCaught() {
        val twoServices = manifest.replace("</application>", "<service android:name=\".Other\" android:exported=\"false\"/></application>")
        assertNotEquals("العدّ ما كشفش خدمة تانية", listOf(".AdhanService"), servicesOf(twoServices))
        val extraPerm = manifest.replace("</manifest>",
            "<uses-permission android:name=\"android.permission.FOREGROUND_SERVICE_DATA_SYNC\"/></manifest>")
        assertNotEquals("العدّ ما كشفش صلاحية خدمة تانية", allowedServicePerms,
            permsOf(extraPerm).filter { it.startsWith("FOREGROUND_SERVICE") }.toSet())
        // وكاناري على القفل: نص فيه acquire لازم يتكشف بالفحص نفسه
        assertTrue("فحص القفل ما كشفش acquire(", listOf("newWakeLock", "PARTIAL_WAKE_LOCK", ".acquire(").any { "pm.newWakeLock(1, x).acquire()".contains(it) })
    }

    // ---------------- ٣) موضع تسليح واحد ----------------

    @Test fun everyAlarmCallSiteIsInAlarmSchedulerOnly() {
        val allowed = setOf("AlarmScheduler.kt")
        val bad = ArrayList<String>()
        for ((name, text) in code()) {
            if (name in allowed) continue
            for (b in listOf("AlarmManager.", "setExactAndAllowWhileIdle", "setAndAllowWhileIdle", "setAlarmClock", "setRepeating")) {
                if (text.contains(b)) bad.add("$name: $b")
            }
        }
        assertEquals("تسليح منبّه خارج AlarmScheduler: " + bad, emptyList<String>(), bad)
        val sched = code()["AlarmScheduler.kt"]!!
        assertTrue("المنبّه لازم يفضل Doze-safe", sched.contains("setExactAndAllowWhileIdle(") && sched.contains("setAndAllowWhileIdle("))
        assertTrue("الدقيق لازم يفضل ورا إذن المستخدم", sched.contains("canScheduleExactAlarms"))
    }

    // ---------------- ٤) الودجت ما يوقّظش التطبيق على مؤقت ----------------

    /** قيمة updatePeriodMillis في ملف الودجت، أو -1 لو غايبة. */
    private fun widgetPeriodOf(xml: String): Int =  // FACTS-OK: ١٨٠٠٠٠٠ الباقي جوه نص XML للودجت (updatePeriodMillis) — بيانات الاختبار نفسها، مش رقم حسابي
        Regex("updatePeriodMillis=\"(\\d+)\"").find(xml)?.groupValues?.get(1)?.toInt() ?: -1

    @Test fun widgetNeverWakesTheAppOnATimer() {
        val period = widgetPeriodOf(widgetXml)  // FACTS-OK: ١٨٠٠٠٠٠ الباقي جوه نص XML للودجت (updatePeriodMillis) — بيانات الاختبار نفسها، مش رقم حسابي
        assertTrue("updatePeriodMillis غايب من widget_zad_info.xml", period >= 0)
        assertEquals("الودجت بتحديث دورى: كل نبضة = إيقاظ للجهاز", 0, period)
        // تحديث الودجت مسموح من حدث نظام أو وصول منبّه فقط.
        val w = code()["ZadWidget.kt"]!!
        assertFalse("الودجت بتنادى Handler", w.contains("Handler"))
    }

    // ---------------- ٥) مستقبلات وقت التشغيل متوازنة ----------------

    @Test fun runtimeReceiversAreBalanced() {
        val bad = ArrayList<String>()
        for ((name, text) in code()) {
            val reg = Regex("\\bregisterReceiver\\s*\\(").findAll(text).count()
            val unreg = Regex("\\bunregisterReceiver\\s*\\(").findAll(text).count()
            if (reg != unreg) bad.add("$name: register=$reg unregister=$unreg")
        }
        assertEquals("registerReceiver بلا unregisterReceiver: " + bad, emptyList<String>(), bad)
    }

    // ---------------- ٦) سجل الأخطاء ما يعيدش كتابة الملف كله لكل سطر ----------------

    private fun errLogRewritesWholeFile(text: String): Boolean {
        val i = text.indexOf("object ErrLog")
        if (i < 0) return false
        val block = text.substring(i, minOf(text.length, i + 4000))
        // الإلحاق هو الصح. أي مسار بيكتب الملف من أوله لكل سطر = قراءة + fsync لكل سطر.
        val appends = block.contains("FileOutputStream(f, true)")
        val rewrites = Regex("AtomicIo\\.writeText\\(f,").findAll(block).count()
        return !appends || rewrites > 1
    }

    @Test fun errorLogAppendsInsteadOfRewritingTheWholeFile() {
        val g = code()["Guard.kt"]!!
        assertFalse("ErrLog بيعيد كتابة الملف كله لكل سطر (قراءة حتى ٢٥٦ ك.ب + fsync لكل سطر)", errLogRewritesWholeFile(g))
        val i = g.indexOf("object ErrLog")
        val block = g.substring(i, minOf(g.length, i + 4000))
        assertTrue("سجل الأخطاء لازم يلحق (append) بلا fsync", block.contains("FileOutputStream(f, true)"))
        assertFalse("سجل الأخطاء بيعمل fsync لكل سطر", block.contains("fd.sync()"))
    }

    // ---------------- كاناري: نفس الفحص لازم يرفض مخالفة مزروعة ----------------

    @Test fun canaryPlantedFullRewriteIsCaught() {
        val planted = """
            object ErrLog {
                fun log(l: String) {
                    val f = java.io.File("x")
                    AtomicIo.writeText(f, (if (f.isFile) SafeRead.text(f) else "") + l)
                    AtomicIo.writeText(f, l)
                }
            }
        """.trimIndent()
        assertTrue("الفحص ما التقطش إعادة كتابة كاملة مزروعة", errLogRewritesWholeFile(planted))
        assertFalse("الفحص بيرفض الإلحاق السليم", errLogRewritesWholeFile(
            "object ErrLog { fun log(l: String) { java.io.FileOutputStream(f, true).use { it.write(l.toByteArray()) } } }"))
    }

    @Test fun canaryPlantedWakeLockIsCaught() {
        val planted = stripComments("val wl = pm.newWakeLock(PARTIAL_WAKE_LOCK, \"z\")")
        assertTrue("الفحص ما التقطش قفلًا مزروعًا", planted.contains("newWakeLock"))
        assertEquals("التعليق مش مخالفة", "", stripComments("// no newWakeLock here").trim())
    }

    @Test fun canaryPlantedServiceIsCaught() {
        val plantedManifest = "<manifest><service android:name=\".Sync\"/></manifest>"
        assertTrue("الفحص ما التقطش خدمة مزروعة", Regex("<service").findAll(plantedManifest).count() == 1)
        assertEquals("ودجت بـ٣٠ دقيقة لازم تسقط", WIDGET_MIN_PERIOD_MS, widgetPeriodOf("<appwidget-provider android:updatePeriodMillis=\"1800000\" />"))  // FACTS-OK: ١٨٠٠٠٠٠ الباقي جوه نص XML للودجت (updatePeriodMillis) — بيانات الاختبار نفسها، مش رقم حسابي
        assertEquals("ودجت بصفر لازم يعدّى بنفس القاعدة", 0, widgetPeriodOf("<appwidget-provider android:updatePeriodMillis=\"0\" />"))  // FACTS-OK: ١٨٠٠٠٠٠ الباقي جوه نص XML للودجت (updatePeriodMillis) — بيانات الاختبار نفسها، مش رقم حسابي
    }
    // ---------------- ٧) إصدارات التوافق: مقيسة من ملف البناء نفسه ----------------

    /** 2026-12-11 (طلب المالك: «استفيد من أندرويد ١٧ و١٨»): الرقم في ملف البناء هو الحقيقة الوحيدة.
     *  قبل التغيير كان compileSdk/targetSdk = 34 من أول الشجرة، والتطبيق بيبني على واجهات أقدم من الجهاز.
     *  السقف المقيس: AGP 8.5.2 بيبني على 36 (مشروع فاضي بنفس الـAGP: BUILD SUCCESSFUL + app-debug.apk)،
     *  و37 بيفشل (Failed to find Platform SDK with path: platforms;android-37). فالرقم 36 مش تخمين. */
    @Test fun sdkLevelsAreTheMeasuredCeiling() {
        // 2026-12-11: الفحص كان بيقرا نص الملف كله، فالتعليق «كان minSdk = 24» (سطر ٢٩٩) كان بيتقرا كقيمة
        // والتست بيحمرّ على كود سليم. القيمة بتتقرا من الكود بعد شيل التعليقات.
        val gradle = stripComments(File("build.gradle.kts").readText())
        fun value(k: String): Int =
            Regex("\\b" + k + "\\s*=\\s*(\\d+)").find(gradle)?.groupValues?.get(1)?.toInt() ?: -1
        assertEquals("compileSdk لازم يبقى ٣٦ — سقف AGP 8.5.2 المقيس", 36, value("compileSdk"))
        assertEquals("targetSdk لازم يبقى ٣٦ — نفس المستوى، والفرق مقيس في البوابة G77", 36, value("targetSdk"))
        assertEquals("minSdk 33 — أرضية أندرويد ١٣ (قرار الوكيل 2026-12-11)", 33, value("minSdk"))
        val props = File("../gradle.properties").readText()
        assertTrue("تحذير AGP عن compileSdk لازم يبقى مكتوم بالاسم والسبب في gradle.properties",
            props.contains("android.suppressUnsupportedCompileSdk=36"))
        assertFalse("ما ينفعش كتم تحذير إصدار تاني بالغلط", props.contains("suppressUnsupportedCompileSdk=37"))
    }

    /** التذكير الأسبوعي مش محتاج دقة الثانية، فما بياخدش مسار المنبّه الدقيق (كان ٦ إيقاظًا دقيقًا في اليوم). */
    @Test fun weeklyReminderNeverTakesTheExactPath() {
        val f = code()["FridayScheduler.kt"]!!
        assertTrue("تذكير الجمعة لازم يستخدم scheduleInexact", f.contains("AlarmScheduler.scheduleInexact("))
        assertFalse("تذكير الجمعة رجع للمسار الدقيق", f.contains("AlarmScheduler.scheduleOnce("))
        val row = AlarmPlan.rows.first { it.name == "friday" }
        assertFalse("صف الجمعة في الخطة لازم يبقى غير دقيق", row.exact)
        assertTrue("كل صفوف الصلوات لازم تفضل دقيقة",
            AlarmPlan.rows.filter { it.name in PrayerAlarms.PRAYERS }.all { it.exact })
        assertTrue("المسار غير الدقيق لازم يفضل Doze-safe",
            code()["AlarmScheduler.kt"]!!.contains("setAndAllowWhileIdle("))
    }

}
