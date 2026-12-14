/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * المفاتيح اللي بتحتاج وصولًا لنظام أندرويد — التنفيذ الحقيقي، مش عرض.
 *
 * القاعدة (قرار main 2026-12-13):
 *  · الصلاحية بتتطلب **لحظة ما المستخدم يفتح المفتاح** — مش على الإقلاع ومش عند أول تشغيل.
 *  · لو رفض: المفتاح بيرجع مقفول والنص بيقول السبب، وباقي التطبيق مابيفقدش حاجة.
 *  · مفيش صلاحية في المانيفست من غير كود بيقراها — و`SystemFlagsTest` هي البوابة.
 *
 * اللي **مش** هنا بقصد: الكتم التلقائي وقت الصلاة (`b10dnd`) — المفتاح بيتطلبله الوصول ويتخزن،
 * لكن الكتم نفسه بيحصل في نافذة الأذان من [AlarmScheduler]، وده شغل الإشعارات اللي لسه ما اتعملش.
 * فالمفتاح بيفضل «مقفول» بنص صريح لحد ما المسار ده يتنفّذ.
 */
object SystemFlags {

    /** مفاتيح بتغيّر فلتر عدم الإزعاج فورًا. */
    val DND_IDS = setOf("silence", "focus")

    /** مفاتيح بتطلب الوصول لكن السلوك بيحصل في مسار تاني (الأذان). */
    const val PRAYER_SILENCE = "b10dnd"

    /** استثناء من تحسين البطارية. */
    const val BATTERY = "saver"

    fun dndAccess(context: Context): Boolean = runCatching {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted
    }.getOrDefault(false)

    fun batteryExempt(context: Context): Boolean = runCatching {
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(false)

    /** بيفتح شاشة وصول عدم الإزعاج في النظام. بيرجّع false لو مفيش شاشة تفتح. */
    fun openDndSettings(context: Context): Boolean = runCatching {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    /** بيفتح شاشة استثناء البطارية للتطبيق نفسه. */
    fun openBatterySettings(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + context.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)

    /** بيغيّر فلتر عدم الإزعاج. بيرجّع false لو الوصول مش ممنوح. */
    fun setInterruption(context: Context, none: Boolean): Boolean = runCatching {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) return false
        nm.setInterruptionFilter(if (none) NotificationManager.INTERRUPTION_FILTER_NONE else NotificationManager.INTERRUPTION_FILTER_ALL)
        true
    }.getOrDefault(false)

    /**
     * بيتنادى بعد ما المستخدم يقلب المفتاح. بيرجّع النص اللي الشاشة تعرضه، أو null لو نفّذ.
     * لو رجّع نص، الشاشة بترجّع المفتاح مقفول — الوعد ما يفضلش معلّق.
     */
    fun apply(id: String, on: Boolean, context: Context): String? = when {
        id in DND_IDS -> {
            if (on && !dndAccess(context)) {
                openDndSettings(context)
                "محتاج وصول إعدادات عدم الإزعاج — دوست على الإعداد، ارجع وفعّل المفتاح"
            } else if (setInterruption(context, on)) {
                null
            } else {
                "النظام رفض تغيير وضع عدم الإزعاج"
            }
        }
        id == PRAYER_SILENCE -> {
            if (on && !dndAccess(context)) {
                openDndSettings(context)
                "محتاج وصول إعدادات عدم الإزعاج — الكتم وقت الصلاة هيشتغل بعد ما تسمح"
            } else if (on) {
                "الوصول ممنوح — الكتم نفسه بيشتغل مع الأذان (المسار لسه مش متنفّذ)"
            } else null
        }
        // 2026-12-13 (main): التذكيرات — المفتاح بقى بيسلّح منبّهًا حقيقيًا بدل ما يخزّن وبس.
        // الإذن بيتطلب لحظة الفتح، ولو مقفول المفتاح بيرجع مقفول والنص بيقول السبب.
        id == "adhkarRem" -> Reminders.set(context, Reminders.ADHKAR, on)
        id == "b12Quiet" -> Reminders.set(context, Reminders.QUIET, on)
        // النطق لكبار السن: المفتاح بقى بيتقرا فعلًا وبيشغّل محرك النطق، ولو الجهاز بلا محرك
        // المفتاح بيرجع مقفول والنص بيقول السبب.
        id == "b12Elder" -> ElderVoice.set(context, on)
        id == BATTERY -> {
            if (on && !batteryExempt(context)) {
                openBatterySettings(context)
                "اختار «بلا قيود» للتطبيق من شاشة تحسين البطارية، وارجع فعّل المفتاح"
            } else null
        }
        else -> null
    }
}
