/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.usage.UsageStatsManager
import android.content.Context

/**
 * وضع التقييد في النظام (App Standby) — قراءة فقط، بلا أي صلاحية (٢٠٢٦-١٢-١١).
 *
 * المستند الرسمي بيقول صريح إن `UsageStatsManager.getAppStandbyBucket()` للحزمة نفسها **مش محتاج**
 * `PACKAGE_USAGE_STATS` (اللي محتاجها هي الدوال اللي بترجّع بيانات تطبيقات تانية)، فمفيش إذن جديد
 * على المستخدم — وده شرط محمد.
 *
 * **ليه التطبيق بيسأل أصلًا:** جدول حدود أندرويد الرسمي (topic/performance/power/power-details) بيحدّ
 * المنبّهات حسب الـbucket: Active بلا حد · Working set ١٠/ساعة · Frequent ٢/ساعة · **Rare ١/ساعة**
 * · Restricted منبّه واحد في اليوم. والتطبيق بيحتاج ١٠ منبّهات في اليوم، منهم **اتنين في نفس الساعة**
 * (أذان الصلاة + إقامتها بعد ٦–٢٠ دقيقة). يعني في Rare النظام بيأجّل واحد من الاتنين، وفي Restricted
 * الأذان نفسه بيبقى منبّه واحد في اليوم. الـRestricted مستبعد لأن `USE_EXACT_ALARM` بتخرّج التطبيق منه
 * (مستند App Standby، قسم Exemptions)، فالـRare هو الخطر الواقعي.
 *
 * **التراجع:** الأذان (الفرض) بيفضل مسلّح دايمًا، وتنبيه الإقامة (تذكير) هو اللي بيتنازل — والسطر
 * بيقول للمستخدم ليه، مش بيسكت.
 */
object AppStandby {
    /** مقروء ومش معروف (الخدمة غايبة أو رمت) — بنتعامل معاه كـ«مفيش تقييد»: تسليح الإقامة مش ضرر. */
    const val UNKNOWN = -1

    fun bucket(context: Context): Int = Guard.safe("standby-bucket", UNKNOWN) {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return@safe UNKNOWN
        usm.appStandbyBucket
    }

    /** الـbucket اللي بحدّ المنبّهات لدرجة تخنق تنبيه الإقامة (١/ساعة أو أقل). */
    fun throttlesIqama(context: Context): Boolean {
        val b = bucket(context)
        return b == UsageStatsManager.STANDBY_BUCKET_RARE || b == UsageStatsManager.STANDBY_BUCKET_RESTRICTED
    }

    /** اسم الـbucket للعرض في السطر. */
    fun label(context: Context): String = when (bucket(context)) {
        UsageStatsManager.STANDBY_BUCKET_ACTIVE -> "نشط"
        UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> "قيد الاستخدام"
        UsageStatsManager.STANDBY_BUCKET_FREQUENT -> "متكرر"
        UsageStatsManager.STANDBY_BUCKET_RARE -> "تقييد (Rare)"
        UsageStatsManager.STANDBY_BUCKET_RESTRICTED -> "تقييد شديد (Restricted)"
        else -> "غير معروف"
    }
}
