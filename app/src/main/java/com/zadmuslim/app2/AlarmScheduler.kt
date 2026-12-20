/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build

/**
 * The ONE place allowed to schedule alarms (final rule 22:31). Exact only behind the user's own
 * device-setting grant (canScheduleExactAlarms); inexact otherwise. One-shot only: no repeats, ever.
 *
 * مسارين مقصودين، والفرق بينهم مقاس في AlarmPlan:
 *  - [scheduleOnce]: أذان الصلاة — محتاج دقة الثانية، فبيدخل في مسار المنبّه الدقيق لما الإذن متاح.
 *  - [scheduleInexact]: تذكير الجمعة — تذكير يوم كامل، دقة الثانية ما بتشتريش حاجة، فمابياخدش حصة المنبّه الدقيق
 *    ولا بيتخطى تجميع النظام في الخمول. ٢٠٢٦-١٢-١١: كان بيدخل مسار الدقيق، فكان بيكلّف إيقاظًا دقيقًا في الأسبوع
 *    من غير داعي (exact/day ٦ → ٥).
 *
 * Doze-safe (user order 2026-12-05 02:13): both paths use the *AndAllowWhileIdle variants, so an alert
 * that lands while the device is idle still fires instead of waiting for the next maintenance window.
 * minSdk is 24, so both methods exist on every supported device and need no version check.
 * The build gate bans setExact / set / setRepeating in every other file.
 */
object AlarmScheduler {
    /** Doze-safe declared for the report. BatteryRulesTest proves the source really calls the *AndAllowWhileIdle
     *  methods, so this constant cannot drift from the code without the gate failing. */
    const val DOZE_SAFE = true

    /** Pure decision, unit-tested: exact below API 31 or when the system reports the user's grant. */
    fun chooseExact(sdkInt: Int, userGranted: Boolean?): Boolean = sdkInt < 31 || userGranted == true

    /** اختبار فقط: يجبر المسار غير الدقيق كأن إذن المنبّه الدقيق مرفوض. Robolectric لا يملك تغيير canScheduleExactAlarms. */
    @Volatile var forceInexactForTest = false

    /** اختبار فقط: يجعل فحص الإذن يرمى استثناء، لقياس أن الفشل يوصل للقارئ. */
    @Volatile var exactCheckForTest: ((AlarmManager) -> Boolean)? = null

    fun canExactNow(context: Context): Boolean {
        if (forceInexactForTest) return false
        if (Build.VERSION.SDK_INT < 31) return true
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        val seam = exactCheckForTest
        return try { if (seam != null) seam(am) else am.canScheduleExactAlarms() } catch (e: Exception) { Faults.bad("alarm.canExactNow", Faults.MSG_ALARM, e); false }
    }

    /** يلغي منبّهًا مجدولًا (تغيير مدينة أو طريقة حساب أو قفل صلاة). لا يرمى استثناء. */
    fun cancel(context: Context, target: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        try { am.cancel(target) } catch (e: Exception) { ErrLog.log("ALARM", "cancel failed: " + e.javaClass.simpleName) }
        try { target.cancel() } catch (e: Exception) { ErrLog.log("ALARM", "cancel intent failed: " + e.javaClass.simpleName) }
    }

    /** منبّه واحد غير دقيق وDoze-safe: لسه بيوصل جوّه الخمول (مش محبوس لحد نافذة الصيانة)، بس من غير حجز
     *  مسار المنبّه الدقيق. للتذكيرات اللي دقة الثانية مش مهمة فيها (تذكير الجمعة). */
    fun scheduleInexact(context: Context, triggerAtMillis: Long, target: PendingIntent): String {
        val am = context.getSystemService(AlarmManager::class.java) ?: return "failed"
        return try {
            // BATTERY-OK: تذكير الجمعة — منبّه واحد لمرة واحدة، غير دقيق، Doze-safe، مفيش تكرار ولا poll
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, target)
            "inexact"
        } catch (e: Exception) {
            ErrLog.log("ALARM", "inexact schedule failed: " + e.javaClass.simpleName + ": " + (e.message ?: "").take(120)); "failed"
        }
    }

    /** One-shot alert, FailClosed. Returns the mode used: "exact", "inexact" or "failed". */
    fun scheduleOnce(context: Context, triggerAtMillis: Long, target: PendingIntent): String {
        val am = context.getSystemService(AlarmManager::class.java) ?: return "failed"
        return try {
            if (chooseExact(Build.VERSION.SDK_INT, canExactNow(context))) {
                // BATTERY-OK: أذان الصلاة — منبّه واحد لمرة واحدة، ورا إذن SCHEDULE_EXACT_ALARM، ولازم يوقّظ الجهاز في وقته
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, target)
                "exact"
            } else {
                // BATTERY-OK: بديل غير دقيق لما الإذن مرفوض — منبّه واحد لمرة واحدة، Doze-safe
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, target)
                "inexact"
            }
        } catch (e: SecurityException) {
            // BATTERY-OK: مسار الاستثناء بعد SecurityException — نفس المنبّه الواحد، مفيش تكرار ولا poll
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, target); "inexact" } catch (e2: Exception) {
                ErrLog.log("ALARM", "schedule failed after SecurityException: " + e2.javaClass.simpleName + ": " + (e2.message ?: "").take(120)); "failed" }
        } catch (e: Exception) {
            // V91: فشل الجدولة كان بيرجع "failed" وبس، فالمستخدم يشوف عدد أقل من المنبّهات ومفيش سطر واحد يقول ليه.
            ErrLog.log("ALARM", "schedule failed: " + e.javaClass.simpleName + ": " + (e.message ?: "").take(120)); "failed" }
    }
}
