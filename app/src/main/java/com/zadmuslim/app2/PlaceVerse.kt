/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.Surah

/**
 * **نص الآية لمكان بلا محتوى غني** — من المصحف المشحون، **بالحرف**.
 *
 * ٤٣ مكان من ٥٣ مفيهمش صف في `places_content.js`، و٣٢ منهم ليهم `surah`+`ayah`. بدل صفحة مقطوعة،
 * بنعرض نص الآية اللي المكان مذكور فيها — ده **مصدر مش تأليف**.
 *
 * الدالة نقيّة (بتاخد قايمة السور) عشان تتست على الـJVM من غير أندرويد.
 */
object KPlaceVerse {

    /** نص الآية، أو `null` لو الرقم برّه النطاق — ما بنخترعش آية. */
    fun text(quran: List<Surah>, surah: Int, ayah: Int): String? {
        if (surah !in 1..114 || ayah < 1) return null
        val s = quran.getOrNull(surah - 1) ?: return null
        if (ayah > s.verses.size) return null
        return s.verses[ayah - 1].takeIf { it.isNotBlank() }
    }

    /** «سورة الفتح، آية ٢٤» — وصف مقروء للرقمين. */
    fun where(quran: List<Surah>, surah: Int, ayah: Int): String {
        val name = quran.getOrNull(surah - 1)?.name ?: ""
        return if (name.isNotBlank()) "سورة $name، آية " + ar(ayah) else "آية " + ar(ayah)
    }
}
