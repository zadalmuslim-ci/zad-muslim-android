/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import zadcore.ClockPlan

/**
 * المؤقّت والمنبّه العام: تسليح واحد one-shot عبر [AlarmScheduler] بنفس صلاحيات المنبّه الدقيقة الموجودة
 * (`SCHEDULE_EXACT_ALARM` — **مفيش صلاحية جديدة**)، وبلا خدمة خلفية وبلا مؤقّت في الذاكرة، فبيشتغل
 * والتطبيق مقفول لأن اللي بيوقّظه هو النظام مش العملية.
 *
 * المحفوظ مشفّر في [CryptoStore] بمفتاح `clock` بصيغة «النوع,اللحظة»: النوع `timer` أو `alarm`.
 * بعد إعادة التشغيل [BootReceiver] بيعيد التسليح من المحفوظ، ولو اللحظة عدّت بيتشال.
 */
object ClockAlarms {
    const val ACTION = "com.zadmuslim.app2.CLOCK"
    const val CHANNEL = "clock"
    const val KIND_TIMER = "timer"
    const val KIND_ALARM = "alarm"
    private const val REQ = 140
    private const val KEY = "clock"

    class Saved(val kind: String, val fireAt: Long)

    @Volatile private var cached: Saved? = null
    @Volatile private var loaded = false

    fun saved(context: Context? = null): Saved? {
        if (!loaded && context != null) load(context)
        return cached
    }

    fun load(context: Context) {
        if (loaded) return
        val raw = Guard.safe<String?>("clock-read", null) { CryptoStore.read(KEY)?.let { String(it) } }
        val parts = raw?.split(",") ?: emptyList()
        val kind = parts.getOrNull(0)?.trim()
        val at = parts.getOrNull(1)?.trim()?.toLongOrNull()
        cached = if ((kind == KIND_TIMER || kind == KIND_ALARM) && at != null && at > 0L) Saved(kind, at) else null
        loaded = true
    }

    /** للاختبارات: يرجع الحالة إلى «لم تُقرأ بعد» من غير ما يمسح المخزّن. */
    fun forget() { cached = null; loaded = false }

    private fun persist(kind: String, fireAt: Long): Boolean {
        // 2026-12-13: لو الحفظ فشل، الحالة على الشاشة ما تقولش «محفوظ» — الساعة هتضيع بعد إعادة التشغيل.
        val ok = Guard.safe("clock-write", false) { CryptoStore.writeNow(KEY, "$kind,$fireAt".toByteArray()) }
        if (!ok) WriteFaults.fail("clock-write")
        cached = Saved(kind, fireAt); loaded = ok
        return ok
    }

    private fun clear(): Boolean {
        val ok = Guard.safe("clock-clear", false) { CryptoStore.writeNow(KEY, "".toByteArray()) }
        if (!ok) WriteFaults.fail("clock-clear")
        cached = null; loaded = ok
        return ok
    }

    private fun pending(context: Context): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java).setAction(ACTION)
        return PendingIntent.getBroadcast(context, REQ, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** يسليح الخطة. بيرجع "exact" أو "inexact" أو "failed" أو "rejected:<سبب>". */
    fun arm(context: Context, kind: String, plan: ClockPlan.Plan): String {
        if (!plan.ok) return "rejected:" + plan.why
        persist(kind, plan.fireAt)
        return AlarmScheduler.scheduleOnce(context, plan.fireAt, pending(context))
    }

    fun armTimer(context: Context, nowMillis: Long, seconds: Int): String =
        arm(context, KIND_TIMER, ClockPlan.timer(nowMillis, seconds))

    fun armAlarm(context: Context, nowMillis: Long, hour: Int, minute: Int): String =
        arm(context, KIND_ALARM, ClockPlan.alarm(nowMillis, hour, minute))

    fun cancel(context: Context) {
        AlarmScheduler.cancel(context, pending(context))
        clear()
    }

    /** بعد إعادة التشغيل أو تغيير الوقت: يعيد تسليح اللي لسه في المستقبل، ويشيل اللي عدّى. */
    fun rearm(context: Context, nowMillis: Long): String {
        val s = saved(context) ?: return "none"
        if (s.fireAt <= nowMillis) { clear(); return "expired" }
        return AlarmScheduler.scheduleOnce(context, s.fireAt, pending(context))
    }

    /** لحظة الإطلاق وصلت: تنبيه واحد، وبعدها مفيش تسليح تاني. */
    fun onFire(context: Context, kind: String, nowMillis: Long) {
        notifyClock(context, kind, nowMillis)
        clear()
    }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return context.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED
    }

    fun notifyClock(context: Context, kind: String, nowMillis: Long) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "المؤقّت والمنبّه", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "تنبيه المؤقّت العدّ التنازلي والمنبّه العام"
            nm.createNotificationChannel(ch)
        }
        // 2026-12-12: الحارس الموحّد ([NotifyGuard]) — المؤقّت والمنبّه مسارين من السبعة.
        if (!NotifyGuard.allow(context, if (kind == KIND_TIMER) NotifyPaths.TIMER else NotifyPaths.ALARM)) return
        val open = PendingIntent.getActivity(
            context, REQ + 1, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (kind == KIND_TIMER) "المؤقّت خلص" else "المنبّه"
        val n = android.app.Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(if (kind == KIND_TIMER) "الوقت اللي حدّدته خلص" else "الوقت اللي حدّدته وصل")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { nm.notify(REQ, n) } catch (e: Exception) { ErrLog.log("CLOCK", "notify failed: " + e.javaClass.simpleName) }
        ErrLog.log("CLOCK", "fired kind=" + kind + " at=" + nowMillis)
    }
}
