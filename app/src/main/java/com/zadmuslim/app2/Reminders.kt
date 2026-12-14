/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar
import java.util.TimeZone

/**
 * تذكيرات المستخدم اليومية: تذكير الأذكار، والإشعارات اللطيفة.
 *
 * **الفرق بينها وبين كل اللي كان قبلها:** الشاشة كانت بتخزّن مفتاح وبس. المفتاح ده ما كانش بيوصل
 * لحاجة في النظام، فالمستخدم بيفتح التذكير ومفيش أي تذكير بييجي — وعد معلّق. الملف ده بيسلّح
 * منبّهًا حقيقيًا واحدًا لكل وقت ([AlarmScheduler.scheduleInexact]، لمرة واحدة، Doze-safe) وبيسلّح
 * اللي بعده في لحظة الوصول، فمفيش تكرار ولا مؤقّت خلفي.
 *
 * ثلاث قواعد متّبعة هنا حرفيًا:
 *  ١. صفر تكرار: كل تسليح منبّه واحد، والتالي بيتسلّح عند وصول السابق (زي [FridayScheduler]).
 *  ٢. الإذن بيتطلب لحظة فتح المفتاح، ولو مقفول المفتاح بيرجع مقفول والنص بيقول السبب ([set]).
 *  ٣. كل إشعار بيمرّ من [NotifyGuard]، فلو الإذن اتقفل بعد كده المستخدم بيلاقي سطر على الرئيسية.
 *
 * «الإشعارات اللطيفة» مش اسم على الفاضي: قناتها IMPORTANCE_LOW (بلا صوت ولا اهتزاز)، وما بتبعتش
 * إشعارًا داخل ساعات الهدوء (٢٢:٠٠–٠٧:٠٠) — والمنبّه بيفضل متسلّح لليوم اللي بعده.
 */
object Reminders {
    const val ACTION_PREFIX = "com.zadmuslim.app2.REMINDER."

    /** تذكير الأذكار — صباحًا ومساءً. */
    const val ADHKAR = "adhkar"

    /** الإشعارات اللطيفة — مرة واحدة في نص النهار. */
    const val QUIET = "quiet"

    /** محاسبة النفس — تذكير واحد هادي في اليوم (قرار 2026-12-13: نظام واحد مش اتنين). */
    const val MUHASABA = "muhasaba"

    /** تذكير الدواء — منبّه لكل دواء في الوقت المكتوب في سطره. */
    const val MEDS = "meds"

    /** أوقات كل تذكير (ساعة، دقيقة) في اليوم. */
    val TIMES: Map<String, List<IntArray>> = mapOf(
        // كل صف ساعتين [ساعة، دقيقة] — الحجم ثابت هنا، وhm[0]/hm[1] في arm() بتقرا عليه.
        ADHKAR to listOf(intArrayOf(7, 0), intArrayOf(19, 0)),
        // arity:2 src:intArrayOf(7, 0)
        QUIET to listOf(intArrayOf(12, 30)),
        // arity:2 src:intArrayOf(12, 30)
        MUHASABA to listOf(intArrayOf(21, 0)),
        // arity:2 src:intArrayOf(21, 0)
    )

    /** معرّف المخزن في [UserData] — نفس المعرّف اللي الشاشة بتقراه. */
    fun udId(kind: String): String = when (kind) {
        ADHKAR -> "adhkarRem"
        QUIET -> "b12Quiet"
        MUHASABA -> "muhasabaRem"
        else -> kind
    }

    private fun reqBase(kind: String): Int = when (kind) {
        ADHKAR -> 7300
        QUIET -> 7320
        MUHASABA -> 7360
        else -> 7340
    }

    private fun channelName(kind: String): String = when (kind) {
        ADHKAR -> "تذكير الأذكار"
        QUIET -> "إشعارات لطيفة"
        MEDS -> "تذكير الدواء"
        MUHASABA -> "تذكير محاسبة النفس"
        else -> kind
    }

    /** اختبار فقط: ساعة قابلة للتثبيت بدل ساعة الحائط. */
    @Volatile var now: () -> Long = { System.currentTimeMillis() }

    /** اختبار فقط: المنطقة الزمنية. */
    @Volatile var zone: () -> TimeZone = { TimeZone.getDefault() }

    /** أول مرة بيحصل فيها (ساعة:دقيقة) بعد `nowMillis` — نقي، بيتست على الـJVM. */
    fun nextAt(hour: Int, minute: Int, nowMillis: Long, tz: TimeZone): Long {
        val c = Calendar.getInstance(tz)
        c.timeInMillis = nowMillis
        c.set(Calendar.HOUR_OF_DAY, hour)
        c.set(Calendar.MINUTE, minute)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        if (c.timeInMillis <= nowMillis) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    /** ساعات الهدوء: من ٢٢ لـ٧. نقي، بيتست. */
    fun inQuietHours(hourOfDay: Int, from: Int = 22, to: Int = 7): Boolean =
        if (from <= to) hourOfDay in from until to else hourOfDay >= from || hourOfDay < to

    /** التذكير مفتوح؟ بيقرا من نفس المخزن اللي الشاشة بتكتب فيه. */
    fun enabled(context: Context, kind: String): Boolean = Guard.safe("rem:on:" + kind, false) {
        UserData.flags(udId(kind))["on"] == true
    }

    private fun pending(context: Context, kind: String, slot: Int): PendingIntent {
        // نية صريحة للمكوّن: ما بتحتاجش intent-filter، والحزمة نفسها هي اللي بتستقبلها.
        val i = Intent(context, AlarmReceiver::class.java)
            .setAction(ACTION_PREFIX + kind)
            .putExtra("slot", slot)
        return PendingIntent.getBroadcast(
            context, reqBase(kind) + slot, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** يسلّح كل أوقات المسار. بيرجّع عدد المنبّهات اللي اتسلّحت فعلًا. */
    fun arm(context: Context, kind: String): Int {
        val times = TIMES[kind] ?: return 0
        var armed = 0
        val tz = zone()
        times.forEachIndexed { slot, hm ->
            val at = nextAt(hm[0], hm[1], now(), tz)
            if (AlarmScheduler.scheduleInexact(context, at, pending(context, kind, slot)) != "failed") armed++
        }
        return armed
    }

    /** يلغي كل منبّهات المسار. */
    fun cancel(context: Context, kind: String) {
        val times = TIMES[kind] ?: return
        times.indices.forEach { slot -> AlarmScheduler.cancel(context, pending(context, kind, slot)) }
    }

    /** كل المسارات المفتوحة — بتتنادى بعد إعادة التشغيل. */
    fun armEnabled(context: Context): Int =
        TIMES.keys.sumOf { kind -> if (enabled(context, kind)) arm(context, kind) else 0 } +
            // الدواء مالوش مفتاح: وجود سطور في المخزن هو التشغيل.
            if (medList(context).isEmpty()) 0 else medList(context).size.coerceAtMost(MED_MAX)

    /**
     * قلب المفتاح. `null` = نفّذ. نص = ما اتنفّذش، والشاشة بترجّع المفتاح مقفول وبتعرض النص.
     *
     * الإذن بيتطلب هنا بالحرف — لحظة فتح المفتاح مش على الإقلاع — ولو مقفول بنودّي المستخدم على
     * إعدادات إشعارات التطبيق نفسه ونرجّع السبب.
     */
    fun set(context: Context, kind: String, on: Boolean): String? {
        if (!on) {
            // 2026-12-13: المفتاح بيتغيّر على الشاشة بس لما يتكتب على القرص.
            if (!UserData.setFlag(udId(kind), "on", false)) return SaveNote.PREFS_FAILED
            cancel(context, kind)
            return null
        }
        if (!PrayerAlarms.canNotify(context)) {
            openNotificationSettings(context)
            return "محتاج إذن الإشعارات — من الإعداد اللي فتحناه، اسمح بإشعارات التطبيق وارجع افتح المفتاح"
        }
        if (!UserData.setFlag(udId(kind), "on", true)) return SaveNote.PREFS_FAILED
        val n = arm(context, kind)
        return if (n <= 0) {
            if (!UserData.setFlag(udId(kind), "on", false)) SaveNote.PREFS_FAILED
            else "النظام رفض تسليح التذكير — المفتاح رجع مقفول"
        } else null
    }

    private fun openNotificationSettings(context: Context) {
        Guard.safe("rem:notify-settings", Unit) {
            val i = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }

    private fun channel(context: Context, kind: String): String {
        val id = "rem_" + kind
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return id
            if (nm.getNotificationChannel(id) == null) {
                // «لطيف» بالحرف: أهمية منخفضة = بلا صوت وبلا اهتزاز وبلا ظهور على الشاشة.
                // «هادي» بالحرف: محاسبة النفس زي الإشعار اللطيف — بلا صوت وبلا اهتزاز.
                val quiet = kind == QUIET || kind == MUHASABA
                val imp = if (quiet) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_DEFAULT
                val ch = NotificationChannel(id, channelName(kind), imp)
                ch.description = when (kind) {
                    QUIET -> "تنبيه هادئ مرة واحدة في اليوم، وما بيوصلش في ساعات الهدوء"
                    MUHASABA -> "تذكير واحد هادي في اليوم لمراجعة النفس، وبس لما اليوم يبقى ناقص"
                    else -> "تذكير أذكار الصباح والمساء"
                }
                if (quiet) ch.setSound(null, null)
                nm.createNotificationChannel(ch)
            }
        }
        return id
    }

    /** إشعار التذكير. بيرجّع true لو الإشعار اتبعت فعلًا. */
    fun notify(context: Context, kind: String): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        val c = Calendar.getInstance(zone())
        c.timeInMillis = now()
        // ساعات الهدوء: «الإشعار اللطيف» ما بيصحّيش حد. المنبّه بيفضل متسلّح لليوم اللي بعده.
        if (kind == QUIET && inQuietHours(c.get(Calendar.HOUR_OF_DAY))) {
            ErrLog.log("REM", "quiet reminder skipped: quiet hours")
            return false
        }
        // محاسبة النفس: ما بنبعتش تذكير ليوم اتسأل بالكامل — «بدون أي إزعاج».
        if (kind == MUHASABA) {
            val day = com.zadmuslim.app2.muhasaba.MuhasabaStore.today()
            val log = com.zadmuslim.app2.muhasaba.MuhasabaStore.load(context)
            val deeds = com.zadmuslim.app2.deeds.DeedsStore.load(context)
            if (com.zadmuslim.app2.muhasaba.MuhasabaView.complete(log, deeds, day)) {
                ErrLog.log("REM", "muhasaba reminder skipped: today complete")
                return false
            }
        }
        if (!NotifyGuard.allow(context, "rem_" + kind)) return false
        val open = PendingIntent.getActivity(
            context, reqBase(kind) + 90, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = when (kind) {
            ADHKAR -> "أذكار الصباح والمساء"
            MUHASABA -> "محاسبة النفس"
            else -> "وقفة قصيرة"
        }
        val body = when (kind) {
            ADHKAR -> "﴿ألا بذكر الله تطمئن القلوب﴾ — افتح أذكارك دقيقة واحدة"
            MUHASABA -> "دقيقة واحدة: عدّد على نفسك وأكمل اللي فات من يومك"
            else -> "آية أو ذكر صغير في نص يومك"
        }
        val n = android.app.Notification.Builder(context, channel(context, kind))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        return try { nm.notify(reqBase(kind), n); true } catch (e: Exception) {
            ErrLog.log("REM", "notify failed: " + e.javaClass.simpleName + ": " + (e.message ?: "").take(120)); false
        }
    }

    // ── تذكير الدواء ─────────────────────────────────────────────────────────
    // الدواء مش مفتاح: المستخدم بيكتب «أسبرين 8:00 ص» في سطر، والسطر ده بيبقى منبّه. الوقت بيتقرا
    // من نص السطر (رقم عربي أو إنجليزي، بـ: أو .، مع ص/م اختيارية)، ولو مفيش وقت بناخد ٩:٠٠ ص
    // ونقولها في الشاشة — بدل ما السطر يفضل مخزّن وما يحصلش حاجة.

    private const val MED_REQ_BASE = 7400
    private const val MED_MAX = 20
    private val TIME_RE = Regex("(\\d{1,2})[:.](\\d{2})\\s*(ص|صباحا|صباحًا|صباح|م|مساء|مساءً|مسا)?")

    /** مخزنين للدواء في التطبيق (`meds` و`b20Meds`) — التذكير بيقرا الاتنين، فمافيش سطر بيتجاهل. */
    fun medStores(): List<String> = listOf("meds", "b20Meds")

    /** الأوقات اللي في نص السطر. نقي، بيتست على الـJVM. */
    fun timesIn(text: String): List<Pair<Int, Int>> {
        val norm = text.map { c -> if (c in '٠'..'٩') ('0' + (c - '٠')) else c }.joinToString("")
        return TIME_RE.findAll(norm).mapNotNull { m ->
            var h = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val mi = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            if (h > 23 || mi > 59) return@mapNotNull null
            val mark = m.groupValues[3]
            if (mark == "م" || mark.startsWith("مسا")) { if (h < 12) h += 12 }
            if (mark == "ص" || mark.startsWith("صباح")) { if (h == 12) h = 0 }
            h to mi
        }.toList()
    }

    /** وقت السطر: المكتوب، أو ٩:٠٠ ص كافتراضي معلن. */
    fun timeOf(text: String): Pair<Int, Int> = timesIn(text).firstOrNull() ?: (9 to 0)

    /** اسم الدواء بلا الوقت — اللي بيتقال في الإشعار. */
    fun medName(text: String): String = text.replace(TIME_RE, "").trim().ifBlank { "الدواء" }

    /** كل أدوية المستخدم من المخزنين: (اسم، وقت). */
    fun medList(context: Context): List<Pair<String, Pair<Int, Int>>> = Guard.safe("rem:meds", emptyList()) {
        medStores().flatMap { store -> UserData.rows(store).map { r -> medName(r.title) to timeOf(r.title) } }
    }

    private fun medPending(context: Context, slot: Int): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java)
            .setAction(ACTION_PREFIX + MEDS)
            .putExtra("slot", slot)
        return PendingIntent.getBroadcast(context, MED_REQ_BASE + slot, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /**
     * يعيد بناء منبّهات الدواء من المخزن. بيتنادى بعد كل إضافة، وبعد الإقلاع، وعند وصول أي منبّه.
     * بيرجّع السطر اللي الشاشة بتعرضه — نجاح أو سبب الفشل، مفيش حالة ساكتة.
     */
    fun syncMeds(context: Context): String {
        for (i in 0 until MED_MAX) AlarmScheduler.cancel(context, medPending(context, i))
        val list = medList(context)
        if (list.isEmpty()) return "مفيش دواء متسجّل — اكتب الاسم ووقته (مثال: أسبرين ٨:٠٠ ص)"
        if (!PrayerAlarms.canNotify(context)) {
            openNotificationSettings(context)
            return "محتاج إذن الإشعارات — من غيره التذكير مش هيوصلك، والدواء محفوظ زي ما هو"
        }
        val tz = zone()
        var armed = 0
        list.take(MED_MAX).forEachIndexed { i, m ->
            val at = nextAt(m.second.first, m.second.second, now(), tz)
            if (AlarmScheduler.scheduleInexact(context, at, medPending(context, i)) != "failed") armed++
        }
        if (armed <= 0) return "النظام رفض تسليح تذكير الدواء — الدواء محفوظ بس مش هينبّهك"
        val first = list.first()
        val hh = first.second.first.toString().padStart(2, '0') + ":" + first.second.second.toString().padStart(2, '0')
        return "متسلّح: " + armed + " تذكير · أول واحد " + first.first + " الساعة " + hh
    }

    private fun notifyMed(context: Context, name: String): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!NotifyGuard.allow(context, "rem_" + MEDS)) return false
        val open = PendingIntent.getActivity(
            context, MED_REQ_BASE + 90, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = android.app.Notification.Builder(context, channel(context, MEDS))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("وقت الدواء: " + name)
            .setContentText("خد دواءك في ميعاده — التطبيق بيفكّرك كل يوم في نفس الوقت")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        return try { nm.notify(MED_REQ_BASE, n); true } catch (e: Exception) {
            ErrLog.log("REM", "med notify failed: " + e.javaClass.simpleName); false
        }
    }

    /** وصول منبّه: إشعار ثم تسليح اليوم اللي بعده — بلا مؤقّت وبلا خدمة. */
    fun onFire(context: Context, action: String, slot: Int) {
        val kind = action.removePrefix(ACTION_PREFIX)
        if (kind == MEDS) {
            // الدواء: الاسم بيتقرا من المخزن دلوقتي (مش من الإكسترا)، فلو المستخدم عدّل السطر
            // الإشعار بيقول الاسم الحالي. وبعدين كل المنبّهات بتتعاد من جديد.
            val m = medList(context).getOrNull(slot) ?: run { syncMeds(context); return }
            notifyMed(context, m.first)
            syncMeds(context)
            return
        }
        if (TIMES[kind] == null) return
        if (!enabled(context, kind)) { cancel(context, kind); return }
        notify(context, kind)
        arm(context, kind)
    }
}
