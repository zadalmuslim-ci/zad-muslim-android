/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * جملة واحدة للمستخدم بعد «الفحص الشامل»: أربع أرقام، كلها من [SelfCheck.Result] وقت العرض.
 *
 * **ليه ملف لوحده:** الشاشة بتعرض، والحساب هنا. الحساب دالة نقية على [SelfCheck.Result]، فبتتقاس
 * بتست من غير Compose ولا محاكي، ومستحيل تبقى رقم مكتوب بالإيد.
 *
 * **الأربعة اللي بيطلبهم المستخدم:** كام دورة عدّت · كام واحدة منهم فيها عيب · كام ملف اتصلح ·
 * كام فحص فشل. مفيش «تم» بلا الأربعة.
 *
 * **والوحدات مابتتخلطش:** الدورة وحدة، والملف وحدة، والفحص وحدة. «اتصلح ١ من ٢» كان بيخلط ملفات
 * بدورات، فبقى كل رقم في مكانه بنوعه مكتوب جنبه.
 */
object SelfCheckVerdict {
    /**
     * مثال: «فحص ٣٠ دورة: ٢٨ سليمة · ٢ فيها عيب · إصلاح ١ ملف · فشل ٥ فحوص».
     * ولو الفحص اتوقف: بيتزاد «· اتوقف عند الدورة ١٢».
     */
    fun line(r: SelfCheck.Result): String {
        // اللي عدّى فعلًا، مش المطلوب: فحص اتوقف عند ١٢ ميقولش ٣٠.
        val ran = r.done.coerceIn(0, r.cycles)
        val clean = r.passedCycles.coerceIn(0, ran)
        val bad = ran - clean
        val sb = StringBuilder()
        sb.append("فحص ").append(ar(r.cycles)).append(" دورة: ")
        sb.append(ar(clean)).append(" سليمة · ")
        sb.append(ar(bad)).append(" فيها عيب · ")
        sb.append("إصلاح ").append(ar(r.repaired)).append(" ملف · ")
        sb.append("فشل ").append(ar(r.failed)).append(" فحوص")
        if (r.cancelled) sb.append(" · اتوقف عند الدورة ").append(ar(ran))
        return sb.toString()
    }
}
