/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing

/**
 * ملف الحركة الوحيد. كل مدة ومنحنى ومسافة حركة في التطبيق بتتقرا من هنا — مفيش رقم أنيميشن
 * مكتوب جوّه شاشة. كان متعرّف جوّه [ZadDesign] مع بقية النظام؛ اتفصل في ملفه عشان أي حد يفتح
 * الحركة يلاقيها كلها في مكان واحد، ومفيش نسخة تانية من نفس المدة في ملف تاني.
 *
 * مفيش مدة تالتة في المواصفة: أسرع (ضغط) وأبطأ (دخول/انتقال). أي رقم غير الاتنين دول عيب.
 */
object ZadMotion {
    /** أسرع مدة في المواصفة — ضغط الزرار. */
    const val DUR_FAST_MS = 120

    /** أبطأ مدة — دخول المحتوى والانتقال بين شاشتين. مفيش مدة تالتة في المواصفة. */
    const val DUR_SLOW_MS = 240

    /** مدة دخول المحتوى (على المواصفة). */
    const val ENTER_MS = DUR_SLOW_MS

    /** تأخير كل عنصر عن اللى قبله (تتابع خفيف، مش موجة). */
    const val STAGGER_MS = 40

    /** أقصى عدد خطوات تتابع، بعدها العناصر بتدخل مع بعض — شاشة فيها ٤٠ سطر مش هتستنى ١٦٠٠ms. */
    const val MAX_STAGGER_STEPS = 6

    /** مسافة الصعود بالـdp قبل ما العنصر يستقر. */
    const val RISE_DP = 12

    /** مدة الانتقال بين شاشتين (cross-fade) — على المواصفة. */
    const val SWITCH_MS = DUR_SLOW_MS

    /** نسبة الحجم اللى المحتوى بيبدأ منها وهو داخل (٩٦٪ → ١٠٠٪). */
    const val SCALE_FROM = 0.96f

    /** نسبة التصغير عند لمس أى سطح قابل للنقر (٢٪) — نفس إحساس الزرار. */
    const val PRESS_SCALE = 0.02f

    /** نزول السطح تحت الصابع بالـdp — نفس غطس الزرار. */
    const val PRESS_RISE_DP = 2

    val EASING: Easing = FastOutSlowInEasing

    fun delayFor(index: Int): Int = index.coerceIn(0, MAX_STAGGER_STEPS) * STAGGER_MS
}
