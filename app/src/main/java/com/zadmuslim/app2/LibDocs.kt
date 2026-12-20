/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.LibSearch

/**
 * تعداد مستندات البحث النصّي على كل كتب المكتبة — منقول من LibTextSearchPane عشان يبقى دالة نقية تتقاس
 * على الـJVM من غير Compose (قبل كده كان جوّه الـcomposable فمفيش تست يقدر يمسكه).
 *
 * السلوك زي ما كان بالحرف: بيمر على الكتب، بيعدّي الكتاب اللي محتاج باك مش مستورد، وبياخد فصول كل جزء
 * من المصدر المناسب (direct فصوله من الملف مباشرةً، وغيره من الفهرس المشحون).
 *
 * cancelled بيتفحص بين الكتب وبين الأجزاء — زي ما كان — عشان البحث القديم يتوقف عند أول حد.
 * volumes وneedsPack وsections ليها قيم افتراضية هي الدوال الحقيقية؛ بتتبدّل في التست بس.
 */
fun libSearchDocs(
    lib: OiLib,
    oiIndexJs: String,
    cancelled: () -> Boolean = { false },
    needsPack: (OiBook) -> Boolean = { b -> Oi.needsPack(b) },
    volumes: (OiBook, String) -> List<BookVolume>? = { b, js -> Oi.volumes(b, js) },
    sections: (OiBook, BookVolume) -> List<BookSection>? = { b, v ->
        if (b.src == "direct") Direct.sections(b, BookVolume(v.id, "", emptyList())) else Oi.sections(b, v.id)
    },
): Sequence<LibSearch.Doc> = sequence {
    for (b in lib.books) {
        if (cancelled()) break
        if (needsPack(b)) continue
        val vols = volumes(b, oiIndexJs) ?: continue
        for (v in vols) {
            if (cancelled()) break
            val secs = sections(b, v) ?: continue
            for (s in secs) yield(LibSearch.Doc(b.name, s.title, s.text.split("\n")))
        }
    }
}
