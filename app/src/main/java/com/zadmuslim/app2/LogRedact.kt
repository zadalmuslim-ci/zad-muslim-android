/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * 2026-12-11 (F15): سجل الأخطاء كان بيتكتب نص صرى، ومحتواه بيتعرض فى شاشة الفحص الذاتى وبيتنسخ
 * للدعم. السقف الحجمى كان موجود (٢٥٦ ك.ب)، بس نوع المحتوى ما كانش محدود: مسار كامل بيقول
 * اسم الباكدج ومجلدات الجهاز، وأى توكن مشفّر طويل بيدخل السجل زى ما هو.
 *
 * القاعدة: السطر يفضل مفيد للتشخيص (اسم الملف، نوع الاستثناء، العدد، بصمة المحتوى) وبيفقد اللى
 * مالوش لازمة (المسار الكامل، والتوكنات الطويلة المختلطة الحروف — اللى هى شكل المفاتيح والتواقيع
 * بعد الترميز). الهاش السداسى الصغير بيفضل: بصمة مش سر، وفيه تستات بتتأكد إنها موجودة فى السجل.
 *
 * مفيش أندرويد فى الملف، فاختبار JVM بيقيسه.
 */
object LogRedact {
    const val MAX = 300
    private val PATH = Regex("(?:/[A-Za-z0-9._\\-]+){2,}")
    private val LONG = Regex("\\b[A-Za-z0-9+/]{40,}={0,2}\\b")
    // 2026-12-11: HEX قبل كده كان بيعدّي. LONG بيشيل التوكن بس لو فيه حرف كبير، ومفتاح hex كله
    // أرقام وحروف صغيرة (a-f) — يعني `dek=a3f5…` كان بيتكتب في اللوج زي ما هو. المفتاح ٣٢ بايت = ٦٤ حرف hex.
    private val HEX = Regex("\\b[0-9a-fA-F]{64,}\\b")
    private val SPACES = Regex("[ ]{2,}")

    fun clean(msg: String): String {
        var s = msg.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ')
        s = PATH.replace(s) { m -> "<path>/" + m.value.substringAfterLast('/') }
        s = LONG.replace(s) { m -> if (m.value.any { it.isUpperCase() }) "<token>" else m.value }
        s = HEX.replace(s, "<hex64>")
        s = SPACES.replace(s, " ").trim()
        if (s.length > MAX) s = s.take(MAX - 3) + "..."
        return s.ifEmpty { "-" }
    }
}
