/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * إذن الإشعارات: قرار واحد نقي + تنفيذ واحد.
 *
 * الحالة من أندرويد ١٣: `POST_NOTIFICATIONS` إذن وقت تشغيل. التطبيق بيقرا الحالة ويعرضها (شاشة الأذان)،
 * وبيطلبها في مكانين: أول فتح للتطبيق (MainActivity)، واللحظة الطبيعية اللي المستخدم بيفعّل فيها صلاة
 * (شاشة الأذان) — 2026-12-11.
 *
 * **ليه مفيش `shouldShowRequestPermissionRationale` هنا:** الدالة دي بترجع `false` في حالتين مختلفتين —
 * قبل أول طلب وبعد الرفض الدائم — فاستخدامها لاختيار المسار بيخلّي أول طلب يتخطّى ويودّي المستخدم على
 * الإعدادات على طول. القرار هنا بيبعت الطلب والنظام نفسه هو اللي بيقرر يعرض الحوار أو لأ، وبعد أي رفض
 * الزرار بيودّي على إعدادات النظام مباشرة.
 */
object NotificationGate {
    const val PERMISSION = "android.permission.POST_NOTIFICATIONS"

    /** إيه اللي المفروض يحصل دلوقتي. */
    enum class Step { NONE, REQUEST, SETTINGS }

    /**
     * قرار نقي يُختبر على الـJVM بلا أندرويد:
     *  · الإذن ممنوح ⇒ مفيش حاجة.
     *  · أندرويد ١٣+ ومش ممنوح ⇒ اطلب من النظام (هو اللي بيقرر يعرض الحوار).
     *  · أقدم من ١٣ ⇒ مفيش حوار أصلاً؛ الطريق الوحيد إعدادات النظام.
     */
    fun step(sdkInt: Int, canNotify: Boolean): Step = when {
        canNotify -> Step.NONE
        sdkInt >= 33 -> Step.REQUEST
        else -> Step.SETTINGS
    }

    /** خطّاف تست: يتسجل كل طلب إذن **قبل** ما يوصل للنظام، عشان يتقاس إن الطلب اتبعت فعلًا. */
    @Volatile var onRequestForTest: ((String) -> Unit)? = null

    /** شاشة إشعارات التطبيق نفسها — المسار المباشر لما الحوار مابقاش متاح. */
    fun settingsIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** يفتح إعدادات النظام. بيرجّع false لو مفيش شاشة تفتح (والنداء بيحصل في Guard). */
    fun openSettings(ctx: Context): Boolean = try {
        ctx.startActivity(settingsIntent(ctx)); true
    } catch (e: Exception) {
        ErrLog.log("ADHAN", "notification settings intent failed: " + e.javaClass.simpleName); false
    }

    /**
     * شاشة معلومات التطبيق نفسها — `ACTION_APPLICATION_DETAILS_SETTINGS` بالحرف (طلب المالك 2026-12-12).
     * مسار تاني غير [settingsIntent]: التاني بيروح لصفحة إشعارات التطبيق، وده بيروح لصفحة التطبيق اللي
     * فيها مفتاح الإشعارات وكل الصلاحيات — أوضح للمستخدم اللي مش عارف فين المفتاح.
     */
    fun appDetailsIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** يفتح شاشة معلومات التطبيق. بيرجّع false لو الجهاز رفض الفتح (والنداء بيحصل في Guard). */
    fun openAppDetails(ctx: Context): Boolean = try {
        ctx.startActivity(appDetailsIntent(ctx)); true
    } catch (e: Exception) {
        ErrLog.log("ADHAN", "app details intent failed: " + e.javaClass.simpleName); false
    }
}
