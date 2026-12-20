/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.time.LocalDate
import zadcore.Hijri

/**
 * المناسبات الهجرية **محسوبة** من جدول أم القرى المشحون (`assets/hijri.js` → `Data.hij`)،
 * مش تواريخ مكتوبة بإيد ومش محتوى مؤلَّف: كل بند هو (شهر، يوم) والجدول بيحوّله لميلادي.
 *
 * قرار المالك 2026-12-20: القايمة دي هي المسموح بها، و**ليلة القدر ممنوعة كيوم محدّد** —
 * بتتعرض ك«العشر الأواخر من رمضان» (تبدأ ٢١ رمضان)، ومفيش يوم بيدّعي إنه ليلة القدر.
 */
object HijriOccasions {

    class Occ(val name: String, val month: Int, val day: Int)

    /** (هجري) — الشهر واليوم بس. مفيش سنة ولا تاريخ ميلادي ثابت. */
    val LIST: List<Occ> = listOf(
        Occ("رأس السنة الهجرية", 1, 1),
        Occ("عاشوراء", 1, 10),
        Occ("رمضان", 9, 1),
        Occ("العشر الأواخر من رمضان", 9, 21),
        Occ("عيد الفطر", 10, 1),
        Occ("العشر الأوائل من ذي الحجة", 12, 1),
        Occ("عرفة", 12, 9),
        Occ("عيد الأضحى", 12, 10),
    )

    /**
     * أقرب [count] مناسبة من [today] — الأقرب الأول. السنة الهجرية الحالية من `g2h` على الجدول نفسه،
     * ولو المناسبة عدّت السنه دي بنجرّب اللي بعدها. الجدول لو مش مغطّي السنة ⇒ البند بيتشال (مفيش تاريخ مخترع).
     */
    fun next(t: Hijri.Table, today: LocalDate, count: Int = 6): List<Pair<String, LocalDate>> {
        val h = Hijri.g2h(t, today.year, today.monthValue, today.dayOfMonth) ?: return emptyList()
        val hy = h[0]
        val out = ArrayList<Pair<String, LocalDate>>()
        for (o in LIST) {
            var d = Calendars.h2g(t, hy, o.month, o.day)
            if (d == null || d.isBefore(today)) d = Calendars.h2g(t, hy + 1, o.month, o.day)
            if (d != null) out.add(o.name to d)
        }
        return out.sortedBy { it.second }.take(count)
    }
}
