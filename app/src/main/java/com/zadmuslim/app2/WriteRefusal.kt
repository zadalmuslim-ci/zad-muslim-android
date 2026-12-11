/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * 2026-12-11 (F9): الكتابة لما بتترفض (وضع آمن أو مفتاح غير متاح) كانت بترجع من غير كلمة،
 * والشاشة كانت بتقول «حُفظت العلامة» وهي ما حفظتش. ده أسوأ من الفشل: المستخدم بيثق بحفظ مش موجود.
 *
 * القرار هنا نقي ومفيش فيه أندرويد، فاختبار JVM عادي بيقيسه. النصوص عربية لأنها بتتعرض للمستخدم
 * بالحرف زي ما هي.
 */
object WriteRefusal {
    const val SAFE = "الوضع الآمن: الحفظ متوقف — القراءة شغالة، والملفات ما بتتكتبش"
    const val NO_KEY = "المفتاح غير متاح — الحفظ متوقف على الجهاز ده"

    /** null معناها «اتكتب»؛ غير كده النص اللي بيتعرض للمستخدم. */
    fun reason(safeMode: Boolean, readOnly: Boolean, why: String): String? = when {
        safeMode -> SAFE
        readOnly -> if (why.isNotBlank()) why else NO_KEY
        else -> null
    }

    /** نص الحالة اللي بيتعرض بعد محاولة حفظ: فراغ معناها نجحت. */
    fun line(refusal: String?): String = refusal ?: ""
}
