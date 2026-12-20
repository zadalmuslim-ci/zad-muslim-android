/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build

/**
 * تنبيه الإقامة (٢٠٢٦-١٢-١١) — منفصل عن تنبيه الأذان: الأذان بيفتح الخدمة الأمامية ويشغّل صوت الأذان،
 * والإقامة تنبيه واحد قصير في وقت الإقامة نفسها.
 *
 * **بيتسلّح بس لما يكون فيه فرق معروف:** مسجد محفوظ وفيه فرق للصلاة دي. يعني المستخدم اللي مامسجّلش
 * مسجده بيفضل على ٥ منبّهات في اليوم زي قبل الميزة — والتكلفة الزيادة (٥ إيقاظات دقيقة كحد أقصى)
 * بتظهر بس لما هو يطلبها. الرقم مكتوب في `AlarmPlan.configuredPerDay` ومفحوص في البوابة.
 *
 * الإلغاء جزء من التسليح: صلاة مقفولة أو فرق اتشال ⇒ المنبّه بيتلغي في نفس النداء.
 */
object IqamaAlarms {
    const val ACTION = "com.zadmuslim.app2.IQAMA"
    const val CHANNEL = "iqama"
    private const val BASE_REQ = 300
    private const val NOTIF_BASE = 0xADA1

    fun reqOf(p: String): Int = BASE_REQ + PrayerAlarms.PRAYERS.indexOf(p)
    fun actionFor(p: String): String = "$ACTION.$p"
    fun prayerOf(action: String?): String? =
        if (action == null) null else PrayerAlarms.PRAYERS.firstOrNull { actionFor(it) == action }
    /** معرّف إشعار الإقامة — داخلي عشان التست يقيس الإشعار اللي ظهر فعلًا (زي `reqOf` للأذان). */
    internal fun notifId(p: String): Int = NOTIF_BASE + PrayerAlarms.PRAYERS.indexOf(p)

    /**
     * اختبار فقط (كاناري): تعطيل احترام وضع التقييد لإثبات إن الشرط نفسه هو اللي بيوقّف الإقامة،
     * مش حاجة تانية في المسار.
     */
    @Volatile var honorStandby: Boolean = true

    /** النظام في وضع بيخنق المنبّهات لدرجة إن تنبيه الإقامة مش هينفع؟ */
    fun suppressedByStandby(context: Context): Boolean = honorStandby && AppStandby.throttlesIqama(context)

    /** سطر للمستخدم لما الإقامة بتتنازل — بيقول السبب، ما بيسكتش. null = مفيش تقييد. */
    fun statusLine(context: Context): String? =
        if (suppressedByStandby(context))
            "تنبيه الإقامة مش مسلّح: النظام حاطط التطبيق في وضع " + AppStandby.label(context) +
                " (حد المنبّهات ساعة واحدة) — الأذان شغّال، والإقامة بتتأجل لحد ما تفتح التطبيق."
        else null

    private fun pending(context: Context, p: String): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java).setAction(actionFor(p))
        return PendingIntent.getBroadcast(context, reqOf(p), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /**
     * قناة الإقامة: HIGH بصوت النظام بـUSAGE_ALARM — التنبيه لازم يتسمع في الصامت زي الأذان،
     * بس من غير ملف أذان: الإقامة نداء للصلاة، مش أذان تاني.
     */
    fun ensureChannel(context: Context): String {
        if (Build.VERSION.SDK_INT < 26) return CHANNEL
        val nm = context.getSystemService(NotificationManager::class.java) ?: return CHANNEL
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "الإقامة", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "تنبيه في وقت إقامة مسجدك — بيظهر بس لو سجّلت فروق مسجدك"
            ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            ch.enableVibration(true)
            nm.createNotificationChannel(ch)
        }
        return CHANNEL
    }

    /**
     * يسجّل تنبيه إقامة لكل صلاة عندها فرق معروف، ويلغي تنبيه كل صلاة مالهاش فرق أو مقفولة.
     * يُرجع عدد التنبيهات المجدولة. لا يرمي استثناء.
     */
    fun armAll(context: Context, now: Long = AppClock.nowMillis()): Int = Guard.safe("iqama-arm", 0) {
        App.boot(context)
        // 2026-12-11 (App Standby): في وضع التقييد النظام بيسمح بمنبّه واحد في الساعة، والأذان+إقامته
        // اتنين في نفس الساعة. الفرض بيفضل (الأذان بيتسلّح من PrayerAlarms)، والتذكير بيتنازل هنا.
        if (suppressedByStandby(context)) {
            for (p in PrayerAlarms.PRAYERS) AlarmScheduler.cancel(context, pending(context, p))
            ErrLog.log("IQAMA", "iqama alerts not armed: app standby bucket = " + AppStandby.label(context))
            return@safe 0
        }
        val s = PrayerSettings.load(context)
        val m = MasjidStore.load(context)
        val plan = PrayerAlarms.plan(now, s)
        var n = 0
        for (p in PrayerAlarms.PRAYERS) {
            val off = if (m == null || !s.isOn(p)) IqamaRules.NONE else m.offset(p)
            val adhan = plan[p]
            val at = if (off != IqamaRules.NONE && adhan != null) IqamaRules.at(adhan, p, off) else null
            if (at != null && at > now) {
                if (AlarmScheduler.scheduleOnce(context, at, pending(context, p)) != "failed") n++
            } else {
                AlarmScheduler.cancel(context, pending(context, p))
            }
        }
        n
    }

    fun cancelAll(context: Context) {
        for (p in PrayerAlarms.PRAYERS) AlarmScheduler.cancel(context, pending(context, p))
    }

    /** يعرض تنبيه الإقامة. بلا إذن إشعارات يخرج بهدوء ويُسجَّل — الشاشة بتقول الحالة للمستخدم. */
    fun notifyIqama(context: Context, p: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val id = ensureChannel(context)
        if (!PrayerAlarms.canNotify(context)) {
            ErrLog.log("IQAMA", "no notifications, iqama alert for " + p + " skipped")
            return
        }
        val mosque = MasjidStore.load(context)?.name.orEmpty()
        val open = PendingIntent.getActivity(context, reqOf(p) + 40, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = "الإقامة الآن — " + (PrayerAlarms.LABEL[p] ?: p)
        val text = if (mosque.isEmpty()) "زاد المسلم" else mosque
        val n = Notification.Builder(context, id)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        Guard.safe("iqama-notify", Unit) { nm.notify(notifId(p), n) }
        ErrLog.log("IQAMA", "iqama alert shown for " + p)
    }
}
