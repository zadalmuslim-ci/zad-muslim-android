/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.Hijri

/**
 * سطر التاريخ الهجري من جدول أم القرى — نقطة واحدة بتمنع الانهيار.
 *
 * 2026-12-12 (مسحة): `Data.hij` كان `lateinit` وبيتظبط **بس** لو `hijri.js` اتقرا، و`startLoad` بتحط
 * `ready=true` حتى لما ملف واحد يفشل. فشاشة «التاريخ» كانت بتقرا `Data.hij` مباشرة في شرط التوفر
 * وفي الرسم ⇒ `UninitializedPropertyAccessException` على جهاز فيه `hijri.js` تالف. الدالة دي بتاخد
 * الجدول `nullable` وترجّع سطرًا مفهومًا بدل ما ترمي.
 *
 * الحالتان منفصلتان عن قصد: **الجدول مش موجود** («غير متاح») ≠ **التاريخ بره مدى الجدول**
 * («خارج الجدول») — التانية موجودة من قبل وما اتغيّرتش.
 */
object HijriLabel {
    const val UNAVAILABLE = "التاريخ الهجري غير متاح"
    const val OUT_OF_RANGE = "خارج الجدول"

    private val MONTHS = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخرة", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )

    /** [table] = null معناها الجدول ما اتحمّلش؛ مش معناها إن النهارده مالوش تاريخ. */
    fun of(table: Hijri.Table?, year: Int, month: Int, day: Int): String {
        if (table == null) return UNAVAILABLE
        val r = Hijri.g2h(table, year, month, day) ?: return OUT_OF_RANGE
        return "${r[2]} ${MONTHS.getOrNull(r[1] - 1) ?: "شهر ${r[1]}"} ${r[0]} هـ"
    }
}
