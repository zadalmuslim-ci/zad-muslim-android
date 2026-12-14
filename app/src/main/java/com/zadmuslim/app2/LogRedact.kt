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
    /**
     * 2026-12-14 (عيب مقيس: LogRedactTest.aLongMixedCaseTokenIsReplaced — `sig=FAKE_AbCd…` عدّى للسجل):
     * الصنف القديم `[A-Za-z0-9+/]` مش فيه `_` ولا `-`، وهما في أبجدية base64url وJWT وأغلب مفاتيح
     * الـAPI (`sk_live_…`). فأي توكن فيه شرطة سفلية كان بيتقطّع عندها: البادئة بتقف عند `_`، والباقي
     * بيبقى أقصر من ٤٠ حرف ⇒ **صفر تنقيح** والتوكن بيتكتب في `errors.log` زي ما هو. الشرطة السفلية
     * والشرطة داخل الصنف بتخلّي المطابقة على التوكن كامل.
     */
    private val LONG = Regex("\\b[A-Za-z0-9+/_\\-]{40,}={0,2}\\b")
    // 2026-12-11 (بعد ما قِست التستات القائمة، مش بس الجديدة): الطريقة الغلط كانت «اشيل أي ٦٤ hex» —
    // وده بيمسح بصمة المحتوى اللي التشخيص محتاجها، وتست `aContentHashStaysForDiagnosis` بيثبّت إنها تفضل.
    // الصح: نشيل hex **ملزوق باسم سر** بس. `dek=a3f5…` سر؛ `removed abab…` بصمة تشخيص مالهاش لازمة تتشال.
    private val SECRET = Regex("(?i)\\b(dek|kek|key|keys|secret|token|pin|hmac|iv|nonce|salt)\\s*[=:]\\s*[0-9a-f]{32,}")
    private val SPACES = Regex("[ ]{2,}")

    fun clean(msg: String): String {
        var s = msg.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ')
        s = PATH.replace(s) { m -> "<path>/" + m.value.substringAfterLast('/') }
        s = LONG.replace(s) { m -> if (m.value.any { it.isUpperCase() }) "<token>" else m.value }
        s = SECRET.replace(s) { m -> m.value.substringBefore("=").substringBefore(":").trim() + "=<secret>" }
        s = SPACES.replace(s, " ").trim()
        if (s.length > MAX) s = s.take(MAX - 3) + "..."
        return s.ifEmpty { "-" }
    }
}
