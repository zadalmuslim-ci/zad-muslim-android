/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * سطر ملخّص لشاشات بيانات المستخدم: بيقرا السجل الحقيقي ويعرض رقمًا — مش عنوان ولا `TODO()`.
 *
 * ليه ملف لوحده: بوابة `UserDataReadPathTest` بتدوّر على نداء **حرفي** بالمعرّف
 * (`UserDataDigest.<دالة>("<id>")`)، والقراءة بمتغيّر (`spec.id`) مش بتتحسب. فالتعريف هنا بيانات،
 * والنداء حرفي، والشاشة بتعرض الناتج. الملفات بتتنضاف هنا مع كل شاشة بتتوصل.
 */
object UdSummary {

    /** `null` = الشاشة دي مش على القايمة (سلوكها زي ما هو، صفر تغيير). */
    fun of(id: String): String? = when (id) {
        // ٨ أزرار: بتعرض حالة العلامة المخزّنة فعلًا. السلوك اللي محتاج صلاحية نظام لسه معلّق.
        "adhkarRem" -> flags(UserDataDigest.flagsOn("adhkarRem"), UserDataDigest.flagsAll("adhkarRem"))
        "b10dnd" -> flags(UserDataDigest.flagsOn("b10dnd"), UserDataDigest.flagsAll("b10dnd"))
        "b12Elder" -> flags(UserDataDigest.flagsOn("b12Elder"), UserDataDigest.flagsAll("b12Elder"))
        "b12Quiet" -> flags(UserDataDigest.flagsOn("b12Quiet"), UserDataDigest.flagsAll("b12Quiet"))
        "focus" -> flags(UserDataDigest.flagsOn("focus"), UserDataDigest.flagsAll("focus"))
        "protectionLimits" -> flags(UserDataDigest.flagsOn("protectionLimits"), UserDataDigest.flagsAll("protectionLimits"))
        "saver" -> flags(UserDataDigest.flagsOn("saver"), UserDataDigest.flagsAll("saver"))
        "silence" -> flags(UserDataDigest.flagsOn("silence"), UserDataDigest.flagsAll("silence"))
        // حاسبتان حساب بحت — المعادلة في [CalcSimple] ومختبرة في CalcSimpleTest.
        "budget" -> {
            val (left, pct) = CalcSimple.budget(UserDataDigest.inputs("budget")["الدخل"] ?: 0L, UserDataDigest.inputs("budget")["المصروف"] ?: 0L)
            "الباقي " + ar(left.toInt()) + " · " + ar(pct.toInt()) + "٪ من الدخل"
        }
        "budgetPlan" -> {
            val (pct, label) = CalcSimple.savings(UserDataDigest.inputs("budgetPlan")["المُدّخر"] ?: 0L, UserDataDigest.inputs("budgetPlan")["الهدف"] ?: 0L)
            "أنجزت " + label + " من الهدف"
        }
        "qada" -> {
            val left = CalcSimple.qada(UserDataDigest.inputs("qada")["أيام فائتة"] ?: 0L, UserDataDigest.inputs("qada")["أيام مقضية"] ?: 0L)
            "باقي " + ar(left.toInt()) + " يوم"
        }
        "meds" -> line(UserDataDigest.count("meds"), UserDataDigest.last("meds"))
        "b20Meds" -> line(UserDataDigest.count("b20Meds"), UserDataDigest.last("b20Meds"))
        "myGloss" -> line(UserDataDigest.count("myGloss"), UserDataDigest.last("myGloss"))
        "qr" -> line(UserDataDigest.count("qr"), UserDataDigest.last("qr"))
        else -> null
    }

    private fun flags(on: Int, all: Int): String =
        if (all == 0) "مفيش مفاتيح معروضة" else ar(on) + " مفتوح من " + ar(all)

    private fun line(n: Int, last: UDRow?): String =
        if (n == 0) "مفيش سطور بعد — أول سطر بيتسجّل هنا"
        else ar(n) + " سطر · آخرها: " + ((last?.title ?: "").ifBlank { "—" })
}
