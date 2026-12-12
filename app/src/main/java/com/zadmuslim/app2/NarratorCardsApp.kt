/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.DeathYears
import zadcore.NarratorCard
import zadcore.NarratorCards

/**
 * ربط بطاقة الراوي بمصادرها: تقريب التهذيب ([Rijal]) وسنة الوفاة ([DeathYears]) وفهرس أحاديثه ([Narrators]).
 *
 * الملف ده مفيش فيه ولا كلمة عربية للعرض — الكلام كله في [NarratorCards]. الشاشة بتاخد البطاقة جاهزة،
 * فمفيش جملة بتتكتب في الكومپوزابل ومفيش خانة بتتسيب فاضية.
 */
object NarratorCardsApp {

    fun of(name: String): NarratorCard {
        val hit = Rijal.lookup(name)
        val entry = hit?.let {
            NarratorCards.Entry(it.num, it.name, it.phrase, it.source, it.by == Rijal.BY_NAME)
        }
        // الترجمة نفسها هي اللي بتقول السنة: عنوانها وجسمها، مش استنتاج من اسم الراوي.
        val death = if (hit == null) DeathYears.of("", "") else DeathYears.of(hit.name, hit.entry)
        val index = Narrators.index()
        val count = if (index == null) 0 else index.hadiths(name).size
        return NarratorCards.of(name, entry, death, count, indexAvailable = index != null)
    }

    /** أحاديث الراوي جاهزة للعرض: اسم الكتاب ورقم الحديث من الملف نفسه. */
    fun hadithRows(name: String): List<Pair<String, IntArray>> {
        val idx = Narrators.index() ?: return emptyList()
        return idx.hadiths(name).map { Pair(idx.bookLabel(it[0]), it) }
    }
}
