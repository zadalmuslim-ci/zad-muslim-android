/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * حكم مقاومة العبث، بلا أندرويد (TamperPolicyTest).
 *
 * القاعدة (2026-12-11): فحص ما قدرش يشتغل مش فحص نجح. قبل كده `/proc/self/status` و`/proc/self/maps`
 * كانوا بيرجعوا false / "" لما يقعوا، والتطبيق يستنتج "نضيف" — واللى بيقدر يعمّى الفحص هو نفسه اللى بنفحصه.
 */
object TamperPolicy {
    const val DEBUGGER = "اكتُشف مصحّح أخطاء"
    const val HOOKS = "اكتُشف تدخّل بالتعليق على الدوال"
    const val BLIND = "تعذّر فحص الحماية: /proc غير مقروء"

    /** سطر لكل سبب إن البناء مش نضيف. القايمة الفاضية = نضيف. */
    fun reasons(debugger: Boolean, hooks: Boolean, indeterminate: Boolean, debuggable: Boolean): List<String> {
        val out = ArrayList<String>(3)
        if (debugger && !debuggable) out.add(DEBUGGER)
        if (hooks) out.add(HOOKS)
        if (indeterminate && !debuggable) out.add(BLIND)
        return out
    }
}
