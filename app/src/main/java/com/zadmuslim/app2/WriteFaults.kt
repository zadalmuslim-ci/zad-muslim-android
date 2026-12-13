/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * عدّاد الكتابات الفاشلة.
 *
 * العيب (جرد 2026-12-13): `CryptoStore.writeWait` بترجّع `false` لما الكتابة تفشل، والنداء اللي
 * فوقها بيرمي القيمة ويمشي — فالبيانات بتضيع والمستخدم شايف «تم». العدّاد ده بيحوّل الفشل من
 * سطر لوج مدفون لـ**رقم في تقرير الفحص**.
 */
object WriteFaults {
    @Volatile var count: Int = 0; private set
    @Volatile var last: String? = null; private set

    fun fail(name: String) { count++; last = name }

    fun reset() { count = 0; last = null }

    /** السطر اللي بيتحط في تقرير الفحص. */
    fun line(): String = "  كتابات فاشلة: " + count + (last?.let { " (آخرها: $it)" } ?: "")
}
