/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * 2026-12-11 (F7): شكل الحالة اللى بتتكتب على القرص للوضع الآمن.
 *
 * الوضع الآمن كان فى الذاكرة بس، و`App.boot` كان بينادى `SafeMode.reset()` كل إقلاع
 * (PrayerAlarms.kt:352) — يعنى أى إنذار (توقيع مش مطابق، hook، debugger) بيعيش لحد أول إعادة
 * تشغيل وبعدها التطبيق بيرجع يكتب عادى كأن حاجة ما حصلتش.
 *
 * الشكل هنا نص عادى سطر لكل سبب. مش تشفير بقصد: الحالة دى بتتولد لما المفتاح نفسه مش موثوق،
 * فمفيش مفتاح نشفّر بيه — وأى «تشفير» بمفتاح ثابت فى الـAPK كان هيبقى تمويه، وده بالظبط العيب F1.
 *
 * القرار اللى بيمسك الحالة (تفضل ولا تتشال) نقي ومفيش فيه أندرويد، فاختبار JVM بيقيسه.
 */
object SafeState {
    const val MAX = 6
    const val MAX_LEN = 200

    /** سطر واحد لكل سبب: أى فاصل سطر جوه السبب بيتحوّل مسافة، فالملف يفضل سطر-لكل-سبب. */
    fun clean(s: String): String =
        s.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').trim().take(MAX_LEN)

    fun encode(reasons: List<String>): String =
        reasons.map { clean(it) }.filter { it.isNotEmpty() }.distinct().take(MAX).joinToString("\n")

    fun decode(text: String?): List<String> =
        (text ?: "").split('\n').map { clean(it) }.filter { it.isNotEmpty() }.distinct().take(MAX)

    /** الحالة بتفضل بس لو الفحص فى التشغيل ده لسه بيلقط سبب. مفيش سبب جديد = مفيش وضع آمن. */
    fun keeps(fresh: List<String>): Boolean = fresh.any { clean(it).isNotEmpty() }
}
