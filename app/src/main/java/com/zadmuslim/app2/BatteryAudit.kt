/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.content.pm.PackageManager

/**
 * محور البطارية (أمر المستخدم 2026-12-05 02:13): صفر WakeLock، صفر شغل خلفي غير AlarmManager،
 * خمسة تنبيهات في اليوم كحد أقصى، وكل تنبيه Doze-safe.
 *
 * ما يُقاس هنا وقت التشغيل: الصلاحيات المطلوبة فعلًا (بدون WAKE_LOCK لا يمكن التطبيق أن يمسك قفلًا)،
 * وعدد الخدمات المعلنة، وحساب الخطة. أما قواعد المصدر (لا Handler ولا Timer ولا setRepeating)
 * فدليلها BatteryRulesTest على الـJVM، لا هذا الكائن.
 */
object AlarmPlan {
    /**
     * صف واحد لكل منبّه يجده التطبيق. كل cadence مأخوذة من الكود نفسه، لا رقم مكتوب بجانب المنبّه:
     * Friday.next() ترجع الجمعة القادمة دائمًا، فالمدة 168 ساعة بالضبط.
     */
    class Row(val name: String, val everyHours: Double, val source: String, val oneShot: Boolean = true,
              /** هل ده إيقاظ دقيق (بياخد مسار المنبّه الدقيق ويستاهل دقة الثانية)؟ */
              val exact: Boolean = true,
              /** 2026-12-14: هل المنبّه **مسلَّح دايمًا** بلا تدخّل المستخدم؟ الأذان والجمعة آه؛ التذكيرات
               *  وساعة/إيقامة المستخدم لأ — دول صفر إيقاظ لحد ما المستخدم يفعّلهم، فمابيدخلوش في الميزانية. */
              val onByDefault: Boolean = true) {
        val perDay: Double get() = 24.0 / everyHours
    }

    /** كل صلاة صفها، من نفس قائمة PrayerAlarms.PRAYERS المجدولة فعلًا في armAll.
     *  الصف الواحد "prayers" كان بيدي ٢٤/٢٤ = ١ في اليوم بينما الواقع ٥، فالفحص كان بيعدّي على رقم غلط
     *  (قرار 2026-12-06: فحص بيعدّي على رقم غلط أخطر من فحص غايب). */
    val rows: List<Row> = listOf(Row("friday", 168.0, "FridayScheduler.armNext", exact = false)) +
        PrayerAlarms.PRAYERS.map { Row(it, 24.0, "PrayerAlarms.armAll") } +
        // 2026-12-14: تلات مواقع تسليح كانت **برّه الخطة** خالص، والبوابة بتقارن مواقع الكود بالصفوف
        // (BatteryRulesTest.alarmPlanCoversEverySchedulerCallSite: المرجّع [FridayScheduler, PrayerAlarms,
        // Reminders, ClockAlarms, IqamaAlarms] مقابل صفّين). يعني إيقاظات المستخدم ما كانتش محسوبة ولا مرئية.
        // كلهم **مقفولين افتراضيًا** (onByDefault = false): التذكير بيُسلَّح لما المستخدم يفعّله
        // (Reminders.arm)، والمنبّه/الإيقامة كمان (ClockAlarms.arm · IqamaAlarms.armAll)، فالميزانية
        // الافتراضية تفضل ٥ صلوات + جمعة/٧ بالحرف.
        listOf(
            Row("reminders", 24.0, "Reminders.arm", exact = false, onByDefault = false),
            Row("clock", 24.0, "ClockAlarms.arm", onByDefault = false),
            Row("iqama", 24.0, "IqamaAlarms.armAll", onByDefault = false),
        )

    /** الإيقاظات في اليوم للمنبّهات المسلَّحة دايمًا — اللي المستخدم بيفعّله بيتحسب في تقريره، مش هنا. */
    val perDay: Double get() = rows.filter { it.onByDefault }.sumOf { it.perDay }
    /** الإيقاظات الدقيقة في اليوم (٢٠٢٦-١٢-١١). المفروض تساوي عدد الصلوات بالظبط: الصلاة وحدها محتاجة دقة الثانية،
     *  وتذكير الجمعة مش محتاجها فمابياخدش مسار المنبّه الدقيق. قبل التغيير كان ٥ + ١/٧ = ٥٫١٤، يعني منبّه دقيق
     *  زيادة في الأسبوع من غير داعي. */
    val exactPerDay: Double get() = rows.filter { it.exact && it.onByDefault }.sumOf { it.perDay }
    val inexactPerDay: Double get() = rows.filter { !it.exact && it.onByDefault }.sumOf { it.perDay }
    /** المساواة بالظبط، مش «أقل من»: عدّاد دقيق بيقرا أقل من الواقع هو نفس العيب اللي capExact اتعمل عشانه. */
    fun exactIsOnlyPrayers(exactPerDay: Double, scheduled: Int): Boolean =
        scheduled > 0 && exactPerDay == scheduled.toDouble()
    /** سقف المستخدم: ٥ تنبيهات في اليوم للصلوات. */
    val prayerCap: Double = 5.0
    val prayerPerDay: Double get() = rows.filter { it.name in PrayerAlarms.PRAYERS }.sumOf { it.perDay }
    /** عدد الصلوات المجدولة فعلًا في PrayerAlarms.armAll — مرجع العدّاد، مش رقم مكتوب. */
    val scheduledPrayers: Int get() = PrayerAlarms.PRAYERS.size
    /** السقف الكلي: ٥ صلوات + تذكير الجمعة الأسبوعي = أقصى يوم ٦، والمتوسط ٥٫١٤. */
    val cap: Double = 6.0
    val allOneShot: Boolean get() = rows.all { it.oneShot }
}

object BatteryAudit {
    class Item(val name: String, val ok: Boolean, val value: String)

    /**
     * صحة العدّاد مش «أقل من السقف»: لازم يساوي عدد الصلوات المجدولة بالظبط.
     * قبل 2026-12-07 كان الشرط prayerPerDay <= prayerCap، فعدّاد بيقرا ١ صلاة/يوم كان بيعدّي
     * والسقف ٥ — فحص بيعدّي على رقم غلط (أمر محمد 2026-12-07 12:07: الفحص لازم يقع لما العدّاد يغلط).
     */
    fun capExact(counted: Double, scheduled: Int, cap: Double): Boolean =
        scheduled > 0 && counted == scheduled.toDouble() && counted <= cap

    /** نفس فحص المسار الدقيق، متاح من هنا لأن التستات والفحص بيقيسوا من BatteryAudit.
     *  مصدر الحقيقة واحد في AlarmPlan، وده تفويض مش نسخة تانية. */
    fun exactIsOnlyPrayers(exactPerDay: Double, scheduled: Int): Boolean =
        AlarmPlan.exactIsOnlyPrayers(exactPerDay, scheduled)

    private fun fmt(x: Double): String = "%.3f".format(java.util.Locale.US, x)

    /** CPU الزمني للعملية بالمللي ثانية، أو -1 إن لم تتوفر. */
    fun processCpuMs(): Long = try { android.os.Process.getElapsedCpuTime() } catch (e: Exception) { -1L }

    /** [prayerPerDay] و[exactPerDay] قابلين للحقن: التست بيحقن عدّادًا غلطًا ويتأكد إن البند بيقع. */
    fun run(ctx: Context?, prayerPerDay: Double = AlarmPlan.prayerPerDay,
            exactPerDay: Double = AlarmPlan.exactPerDay): List<Item> {
        val out = ArrayList<Item>()
        out.add(Item("bat_plan_cap", AlarmPlan.perDay <= AlarmPlan.cap, fmt(AlarmPlan.perDay) + " منبّه/يوم، السقف " + fmt(AlarmPlan.cap)))
        out.add(Item("bat_prayer_cap", capExact(prayerPerDay, AlarmPlan.scheduledPrayers, AlarmPlan.prayerCap), fmt(prayerPerDay) + " صلاة/يوم، المجدول " + AlarmPlan.scheduledPrayers + "، السقف " + fmt(AlarmPlan.prayerCap)))
        out.add(Item("bat_exact_cap", AlarmPlan.exactIsOnlyPrayers(exactPerDay, AlarmPlan.scheduledPrayers),
            fmt(exactPerDay) + " إيقاظ دقيق/يوم = " + AlarmPlan.scheduledPrayers + " صلوات · غير دقيق " + fmt(AlarmPlan.inexactPerDay) + "/يوم (تذكير الجمعة)"))
        out.add(Item("bat_plan_oneshot", AlarmPlan.allOneShot, AlarmPlan.rows.size.toString() + " منبّه، كلها لمرة واحدة"))
        out.add(Item("bat_doze_safe", AlarmScheduler.DOZE_SAFE, if (AlarmScheduler.DOZE_SAFE) "setExactAndAllowWhileIdle / setAndAllowWhileIdle" else "غير آمن في الخمول"))
        // درس نوكيا (قرار 2026-12-11): «بطارية مقيسة». قبل كده كان الفحص كله أوصاف بنية (صلاحيات
        // وخدمات)، مفيش رقم واحد مقيس وقت التشغيل. وقت CPU للعملية رقم حقيقي من النظام، وبيتعرض
        // زي ما هو — ولو النظام مش راجعه، الصف بيقول كده بدل ما يخترع رقم.
        val cpuMs = processCpuMs()
        out.add(Item("bat_cpu_ms", cpuMs >= 0, "وقت CPU للعملية " + cpuMs + " مللي ثانية"))
        if (ctx != null) {
            Guard.safe("bat", Unit) {
                @Suppress("DEPRECATION")
                val pi = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
                val perms = (pi.requestedPermissions ?: emptyArray()).map { it.substringAfterLast('.') }.toSet()
                // 2026-12-11 (أمر المالك: «البند اللي بيدّعي إنه بيقيس حاجة وبيقيس غيرها = بوابة بتكذب»):
                // الشرط كان بيقيس FOREGROUND_SERVICE كمان، والمانيفست بيعلنه (سطور ٣٦-٣٧) لأن `AdhanService`
                // خدمة أمامية من نوع mediaPlayback (سطر ١٠٣) — فالبند كان بيطلع أحمر كذّاب على صلاحية
                // التطبيق محتاجها. البند اسمه `bat_no_wakelock`، فبيقيس WAKE_LOCK بس. القيمة بتعرض الاتنين.
                out.add(Item("bat_no_wakelock", "WAKE_LOCK" !in perms,
                    "WAKE_LOCK=" + ("WAKE_LOCK" in perms) + " FOREGROUND_SERVICE=" + ("FOREGROUND_SERVICE" in perms)))
                @Suppress("DEPRECATION")
                val si = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_SERVICES)
                val services = si.services?.size ?: 0
                out.add(Item("bat_no_service", services == 0, services.toString() + " خدمة معلنة"))
                // 2026-12-11: targetSdk الفعلي من الحزمة المثبّتة، مش من ملف البناء: لو البناء اتحوّل أو الـAPK
                // اتركب على إصدار أقدم، الرقم ده هو الحقيقة. ٣٦ = أندرويد ١٦ (سقف AGP 8.5.2 المقيس).
                val tsdk = ctx.applicationInfo.targetSdkVersion
                out.add(Item("bat_target_sdk", tsdk >= 36, "targetSdk=" + tsdk + " (الحد الأدنى المقبول ٣٦)"))
            }
        }
        return out
    }
}
