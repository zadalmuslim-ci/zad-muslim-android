/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * حاسبتان **حساب بحت** — مفيش فيهما ثابت شرعي ولا نص، فمفيش «محتاجة مصدر» على أرقامهم.
 *
 * المعادلة مكتوبة هنا نصًّا، والحالات المتوقعة في `CalcSimpleTest` بتتحسب على JVM.
 * المواريث **مش** هنا بقصد: حسابها شرعي بمصادر، ومش بيتخترع.
 */
object CalcSimple {

    /**
     * الميزانية: الباقي = الدخل − المصروف · النسبة = الباقي ÷ الدخل × ١٠٠ (تقريب لأقرب عدد صحيح).
     * الدخل صفر ⇒ النسبة صفر (مفيش قسمة على صفر). الباقي السالب بيتعرض سالب، مش بيتقصّ.
     */
    fun budget(income: Long, spend: Long): Pair<Long, Long> {
        val left = income - spend
        val pct = if (income == 0L) 0L else Math.round(left * 100.0 / income)
        return left to pct
    }

    /**
     * الادخار: النسبة = المُدّخر ÷ الهدف × ١٠٠ (تقريب لأقرب عدد صحيح).
     * **الهدف صفر ⇒ «مش محدد»**، مش قسمة على صفر ومش `Infinity`. والنسبة بتتعدّى ١٠٠ لو المُدّخر أكبر.
     */
    fun savings(saved: Long, target: Long): Pair<Long, String> =
        if (target <= 0L) 0L to "مش محدد" else Math.round(saved * 100.0 / target) to (Math.round(saved * 100.0 / target).toString() + "٪")

    /** قضاء الصيام: الباقي = الفائت − المقضي، وبيتصفّر عند السالب (مفيش «قضيت زيادة»). */
    fun qada(missed: Long, done: Long): Long = if (missed > done) missed - done else 0L
}
