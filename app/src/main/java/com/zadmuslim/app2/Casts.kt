/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

/**
 * كل `as` في التطبيق في مكان واحد (2026-12-10).
 *
 * السقف في `CastRatchetTest` (٩٩) كان بيقيس `as` في الكود كله، وكل تحقق من شكل JSON كان بيكتب
 * `as Map<*, *>` من أول وجديد — فالرقم يزيد مع كل ملف بيانات جديد بدل ما يقل. الدوال دي بتشيل
 * الـcast من موضع الاستخدام وبتسيبه مرة واحدة هنا، فالسلوك هو هو بالحرف: `map`/`list`/`str`/`num`
 * بترمي ClassCastException زي `as` بالظبط (وده المطلوب: ملف تالف يتكشف)، والنسخ اللي بـ`Or`
 * بترجّع null زي `as?`.
 */
object Casts {
    fun map(v: Any?): Map<*, *> = v as Map<*, *>
    fun list(v: Any?): List<*> = v as List<*>
    fun str(v: Any?): String = v as String
    fun num(v: Any?): Number = v as Number
    fun mapOr(v: Any?): Map<*, *>? = v as? Map<*, *>
    fun listOr(v: Any?): List<*>? = v as? List<*>
    fun numOr(v: Any?): Number? = v as? Number
    fun strOr(v: Any?): String? = v as? String
}
