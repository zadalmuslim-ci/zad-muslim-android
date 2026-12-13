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

    /** أوقات كل تذكير (ساعة، دقيقة) في اليوم. */
    val TIMES: Map<String, List<IntArray>> = mapOf(
        ADHKAR to listOf(intArrayOf(7, 0), intArrayOf(19, 0)),
        QUIET to listOf(intArrayOf(12, 30)),
    )

    /** معرّف المخزن في [UserData] — نفس المعرّف اللي الشاشة بتقراه. */
    fun udId(kind: String): String = when (kind) {
        ADHKAR -> "adhkarRem"
        QUIET -> "b12Quiet"
        else -> kind
    }

    private fun reqBase(kind: String): Int = when (kind) {
        ADHKAR -> 7300
        QUIET -> 7320
        else -> 7340
    }

    private fun channelName(kind: String): String = when (kind) {
        ADHKAR -> "تذكير الأذكار"
        QUIET -> "إشعارات لطيفة"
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
        TIMES.keys.sumOf { kind -> if (enabled(context, kind)) arm(context, kind) else 0 }

    /**
     * قلب المفتاح. `null` = نفّذ. نص = ما اتنفّذش، والشاشة بترجّع المفتاح مقفول وبتعرض النص.
     *
     * الإذن بيتطلب هنا بالحرف — لحظة فتح المفتاح مش على الإقلاع — ولو مقفول بنودّي المستخدم على
     * إعدادات إشعارات التطبيق نفسه ونرجّع السبب.
     */
    fun set(context: Context, kind: String, on: Boolean): String? {
        if (!on) {
            UserData.setFlag(udId(kind), "on", false)
            cancel(context, kind)
            return null
        }
        if (!PrayerAlarms.canNotify(context)) {
            openNotificationSettings(context)
            return "محتاج إذن الإشعارات — من الإعداد اللي فتحناه، اسمح بإشعارات التطبيق وارجع افتح المفتاح"
        }
        UserData.setFlag(udId(kind), "on", true)
        val n = arm(context, kind)
        return if (n <= 0) {
            UserData.setFlag(udId(kind), "on", false)
            "النظام رفض تسليح التذكير — المفتاح رجع مقفول"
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
                val imp = if (kind == QUIET) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_DEFAULT
                val ch = NotificationChannel(id, channelName(kind), imp)
                ch.description = if (kind == QUIET) "تنبيه هادئ مرة واحدة في اليوم، وما بيوصلش في ساعات الهدوء" else "تذكير أذكار الصباح والمساء"
                if (kind == QUIET) ch.setSound(null, null)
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
        if (!NotifyGuard.allow(context, "rem_" + kind)) return false
        val open = PendingIntent.getActivity(
            context, reqBase(kind) + 90, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = if (kind == ADHKAR) "أذكار الصباح والمساء" else "وقفة قصيرة"
        val body = if (kind == ADHKAR) "﴿ألا بذكر الله تطمئن القلوب﴾ — افتح أذكارك دقيقة واحدة" else "آية أو ذكر صغير في نص يومك"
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

    /** وصول منبّه: إشعار ثم تسليح اليوم اللي بعده — بلا مؤقّت وبلا خدمة. */
    fun onFire(context: Context, action: String, slot: Int) {
        val kind = action.removePrefix(ACTION_PREFIX)
        if (TIMES[kind] == null) return
        if (!enabled(context, kind)) { cancel(context, kind); return }
        notify(context, kind)
        arm(context, kind)
    }
}
