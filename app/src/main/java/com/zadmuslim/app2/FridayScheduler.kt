/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.util.TimeZone

/**
 * بند ١٣٠ — تذكير سورة الكهف يوم الجمعة (قرار الوكيل 2026-12-05: receiver مسموح، بلا wakelock وبلا polling).
 * التذكير منبّه واحد one-shot، يُعاد تسليحه عند وصوله وعند فتح التطبيق وبعد إعادة التشغيل وبعد تحديث
 * التطبيق (BootReceiver)، وصفر تسليح من التطبيق عند فتحه ما كانش موجود قبل 2026-12-11.
 * 2026-12-11 (البطارية): بقى غير دقيق عن قصد عبر [AlarmScheduler.scheduleInexact] — تذكير يوم كامل مش محتاج
 * دقة الثانية، ومنبّه دقيق كل أسبوع كان بيحجز مسار المنبّه الدقيق من غير داعي. لسه Doze-safe فبيوصل في الخمول.
 * بلا أي تكرار وبلا مؤقت خلفي: كل التسليح يحدث في لحظة وصول التنبيه أو فتح التطبيق أو بعد إعادة التشغيل.
 */
object FridayScheduler {
    const val ACTION_FRIDAY = "com.zadmuslim.app2.FRIDAY"
    const val CHANNEL = "friday"
    private const val REQ = 130

    fun nextAt(nowMillis: Long): Long =
        Friday.next(nowMillis, Friday.DEFAULT_HH, Friday.DEFAULT_MM, TimeZone.getDefault())

    private fun pending(context: Context): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java).setAction(ACTION_FRIDAY)
        return PendingIntent.getBroadcast(context, REQ, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** يسجّل المنبّه القادم. يرجع "inexact" أو "failed" — التذكير مش دقيق عن قصد (مفيش مسار دقيق هنا). */
    fun armNext(context: Context): String = AlarmScheduler.scheduleInexact(context, nextAt(System.currentTimeMillis()), pending(context))

    /** إذن الإشعارات حالة يقرأها التطبيق ولا يطلبها من هنا (الطلب مرة واحدة من الشاشة). */
    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return context.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED
    }

    fun notifyFriday(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "تذكير الجمعة", NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "تذكير أسبوعي بسورة الكهف وسنن الجمعة"
            nm.createNotificationChannel(ch)
        }
        // 2026-12-12: الحارس الموحّد ([NotifyGuard]) — بيقرا الحالة كاملة (الإذن + قفل التطبيق من النظام)
        // وبيسجّل المسار، فالرئيسية بتقول للمستخدم إن تذكير الجمعة اتشال.
        if (!NotifyGuard.allow(context, NotifyPaths.FRIDAY)) return
        val open = PendingIntent.getActivity(
            context, REQ + 1, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = android.app.Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("الجمعة: سورة الكهف وسنن الجمعة")
            .setContentText("الغسل والتبكير وسورة الكهف والصلاة على النبي ﷺ وتحري ساعة الإجابة")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { nm.notify(REQ, n) } catch (e: Exception) { ErrLog.log("FRIDAY", "notify failed: " + e.javaClass.simpleName + ": " + (e.message ?: "").take(120)) }
    }
}

/**
 * مستقبل المنبّهات: تذكير الجمعة، وأذان كل صلاة.
 * بعد أذان أي صلاة تُعاد جدولة الخمس لليوم التالي في نفس اللحظة — بلا مؤقّت وبلا خدمة.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // تذكيرات المستخدم: فرع مستقل بيخرج قبل الباقي — إشعار + تسليح اليوم اللي بعده.
        val ra = intent.action
        if (ra != null && ra.startsWith(Reminders.ACTION_PREFIX)) {
            Guard.safe("reminder-receive", Unit) {
                App.boot(context)
                Reminders.onFire(context, ra, intent.getIntExtra("slot", 0))
            }
            return
        }
        if (intent.action == FridayScheduler.ACTION_FRIDAY) {
            FridayScheduler.notifyFriday(context); FridayScheduler.armNext(context); return
        }
        // إقامة المسجد: فرع مستقل بيخرج قبل مسار الأذان — إشعار بس، بلا خدمة وبلا صوت.
        // الأذان بيفتح الخدمة الأمامية للصوت؛ الإقامة مش محتاجة صوت، فمفيش استيقاظ زيادة.
        val iq = IqamaAlarms.prayerOf(intent.action)
        if (iq != null) {
            Guard.safe("iqama-receive", Unit) {
                App.boot(context)
                IqamaAlarms.ensureChannel(context)
                IqamaAlarms.notifyIqama(context, iq)
                IqamaAlarms.armAll(context)
            }
            return
        }
        // تنبيه «قبل الأذان»: فرع مستقل بيخرج قبل مسار الأذان — إشعار بس، بلا خدمة وبلا صوت.
        val pre = PrayerAlarms.prayerOfPre(intent.action)
        if (pre != null) {
            Guard.safe("pre-adhan-receive", Unit) { App.boot(context); PreAdhanNotify.show(context, pre) }
            return
        }
        if (intent.action == ClockAlarms.ACTION) {
            Guard.safe("clock-receive", Unit) {
                App.boot(context)
                ClockAlarms.onFire(context, ClockAlarms.saved(context)?.kind ?: ClockAlarms.KIND_TIMER, System.currentTimeMillis())
            }
            return
        }
        val p = PrayerAlarms.prayerOf(intent.action) ?: return
        Guard.safe("adhan-receive", Unit) {
            App.boot(context)
            val s = PrayerSettings.load(context)
            // V42: measure the drift on every real fire before re-arming, so the next arm can compensate it.
            val scheduledAt = intent.getLongExtra(PrayerAlarms.EXTRA_SCHEDULED_AT, 0L)
            if (scheduledAt > 0L) PrayerAlarms.recordDelivery(context, scheduledAt, System.currentTimeMillis())
            if (s.isOn(p)) {
                if (AlarmScheduler.canExactNow(context)) {
                    PrayerAlarms.notifyPrayer(context, p, s.voiceOf(p))
                    // V-FGS: الصوت في خدمة أمامية عشان العملية ما تتقتلش في نص الأذان على الرومات القاتلة.
                    AdhanService.start(context, p, s.voiceOf(p))
                } else {
                    // المسار غير الدقيق: مفيش استثناء يسمح ببدء خدمة أمامية من الخلفية — المستند بيسمّي
                    // «exact alarm» بس. فبدل ما الخدمة تترفض ويطلع تنبيه ساكت، إشعار ناطق.
                    PrayerAlarms.notifyPrayerFallback(context, p, s.voiceOf(p))
                }
            }
            PrayerAlarms.armAll(context)
        }
        // الصلاة عدّت ⇒ الصلاة القادمة اتغيّرت: الودجت يتحدّث في نفس اللحظة بدل ما يقف على صلاة قديمة.
        // في Guard لوحده عشان لو الإشعار أو التسليح وقع، تحديث الودجت يفضل بيحصل.
        Guard.safe("adhan-widget", Unit) { ZadWidget.refresh(context) }
        // نفس المسار للودجت رمضان: كان `refresh` مالهاش مستدعي خالص، فالعدّاد بيقف على أول قيمة.
        Guard.safe("adhan-widget-ramadan", Unit) { RamadanWidget.refresh(context) }
        // ذكر اليوم في ودجت الأذكار بيتغيّر على أول صلاة بعد نص الليل — نفس المسار، صفر إيقاظ إضافي.
        Guard.safe("adhan-widget-adhkar", Unit) { AdhkarWidget.refresh(context) }
    }
}

/**
 * تنبيه «قبل الأذان» — **إشعار عادي على قناة عادية**: بلا `AdhanService`، بلا صوت، بلا `startForeground`.
 *
 * **ليه منفصل:** مسار الأذان في [AlarmReceiver] ما اتلمسش. الفرع بتاع التنبيه المسبق بيخرج قبله،
 * وكل اللي بيعمله إشعار. لو أي حاجة هنا رمت، الأذان نفسه بيتسلّح ويتنادى من مساره زي ما هو.
 */
object PreAdhanNotify {
    const val CHANNEL = "prayer_pre"
    private const val REQ_BASE = 9200

    private fun req(p: String): Int = REQ_BASE + PrayerAlarms.PRAYERS.indexOf(p)

    private fun channel(context: Context): String {
        if (Build.VERSION.SDK_INT < 26) return CHANNEL
        val nm = context.getSystemService(NotificationManager::class.java) ?: return CHANNEL
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "تنبيه قبل الأذان", NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "تنبيه قبل الأذان بعدد دقايق يختاره المستخدم لكل صلاة"
            nm.createNotificationChannel(ch)
        }
        return CHANNEL
    }

    fun show(context: Context, prayer: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val label = PrayerAlarms.LABEL[prayer] ?: prayer
        val m = PrayerTracker.byId(prayer)?.let { AdhanPrefs.lead(it) } ?: 0
        if (m <= 0) return
        // 2026-12-12 (المسار الوحيد اللي كان بلا حارس): كان بيبعت الإشعار، والنظام بيبلعه بصمت لما الإذن مقفول.
        if (!NotifyGuard.allow(context, NotifyPaths.PRE_ADHAN)) return
        val open = PendingIntent.getActivity(
            context, req(prayer), Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = android.app.Notification.Builder(context, channel(context))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("بعد " + m + " دقيقة: " + label)
            .setContentText("استعد للصلاة — الأذان في ميعاده زي ما هو")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            nm.notify(req(prayer), n)
        } catch (e: Exception) {
            ErrLog.log("PRE", "notify failed: " + e.javaClass.simpleName + ": " + (e.message ?: "").take(120))
        }
    }
}

/** يعيد تسليح منبّهات الأذان وتذكير الجمعة بعد إعادة التشغيل أو تغيّر المنطقة الزمنية أو الوقت،
 *  وبعد تحديث التطبيق، وبعد ما المستخدم يمنح إذن المنبّه الدقيق (2026-12-11). */
class BootReceiver : BroadcastReceiver() {
    companion object {
        /** Injectable clock. The rearm reads "now" from here so a test can pin it instead of racing the wall clock. */
        @Volatile var now: () -> Long = { System.currentTimeMillis() }

        /** البث اللي بيوصل لما المستخدم يمنح إذن المنبّه الدقيق (AlarmManager، API 31+).
         *  القيمة الحرفية مأخوذة من المستند: "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED".
         *  المستند بيقول إن البث ده ما بيتبعتش عند السحب — السحب بيلغي كل المنبّهات الدقيقة، وده بيغطيه
         *  إعادة التسليح عند فتح التطبيق (MainActivity.onCreate). */
        const val ACTION_EXACT_ALARM_GRANTED = "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
    }
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> Guard.safe("boot-rearm", Unit) {
                App.boot(context); PrayerAlarms.armAll(context, now()); FridayScheduler.armNext(context)
                // تذكيرات المستخدم (الأذكار والإشعارات اللطيفة) بتتسلّح كمان بعد إعادة التشغيل.
                Reminders.armEnabled(context)
                ClockAlarms.rearm(context, now())
            }
            ACTION_EXACT_ALARM_GRANTED -> Guard.safe("exact-granted-rearm", Unit) {
                // المستند: لازم نفحص canScheduleExactAlarms() تاني، لأن الإذن ممكن يكون اتسحب في نفس اللحظة.
                if (AlarmScheduler.canExactNow(context)) {
                    App.boot(context); PrayerAlarms.armAll(context, now()); FridayScheduler.armNext(context)
                } else {
                    ErrLog.log("ALARM", "exact-alarm grant broadcast arrived but canScheduleExactAlarms() is false — rearm skipped")
                }
            }
        }
    }
}
