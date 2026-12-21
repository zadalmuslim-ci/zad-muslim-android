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
            NarratorCards.Entry(
                it.num, it.name, it.phrase, it.source,
                byName = it.by != Rijal.BY_EXACT,
                byTahdhib = it.by == Rijal.BY_TAHDHIB,
            )
        }
        // الترجمة نفسها هي اللي بتقول السنة: عنوانها وجسمها، مش استنتاج من اسم الراوي.
        val death = if (hit == null) DeathYears.of("", "") else DeathYears.of(hit.name, hit.entry)
        val index = Narrators.index()
        val count = if (index == null) 0 else index.hadiths(name).size
        return NarratorCards.of(name, entry, death, count, indexAvailable = index != null)
    }

    /**
     * صف حديث في شاشة الراوي: اسم الكتاب ورقمه من الفهرس، و`bookId` = معرّف الكتاب في التطبيق لو
     * التطبيق بيشحن له قارئ، و`row` = موضع الحديث في الكتاب.
     */
    class Row(val label: String, val num: Int, val bookId: String, val row: Int)

    /**
     * معرّف الكتاب اللي التطبيق بيشحن له قارئ ([TakhrijIndex.READABLE] = ٢٧ كتابًا: ١١ بيقيس عليهم
     * التخريج + ١٦ قراءة بس)، أو "" لو الكتاب مش في النسخة. `BOOKS` هنا غلط: دي قايمة محرك التخريج.
     */
    fun bookIdOf(label: String): String = TakhrijIndex.READABLE.firstOrNull { it.label == label }?.id ?: ""

    /** أحاديث الراوي جاهزة للعرض: اسم الكتاب ورقم الحديث من الملف نفسه. */
    /** سبب آخر فشل في بناء صفوف الراوي — للشاشة. null = سليم. */
    @Volatile var lastFailure: String? = null
        internal set

    fun hadithRows(name: String): List<Row> {
        // 2026-12-14: `index() ?: return emptyList()` كانت **شاشة راوٍ فاضية بلا رسالة**: المستخدم
        // يشوف قايمة فاضية ويحسب الراوي مالهوش أحاديث. السبب بقى مسجّل ومتاح للشاشة في `lastFailure`.
        val idx = Narrators.index() ?: run {
            val msg = "فهرس الرواة مش مقروء — القايمة فاضية لسبب، مش لأن الراوي بلا أحاديث"
            lastFailure = msg
            ErrLog.log("NARRATOR", msg)
            return emptyList()
        }
        lastFailure = null
        return rowsFor({ idx.bookLabel(it) }, idx.hadiths(name))
    }

    /**
     * نقطة الحقن للتست: صفوف جاهزة بلا اعتماد على الأصول.
     * `NarratorIndex.hadiths()` بيبني `intArrayOf(bookIds[j], rows[j], nums[j])` — الطول ٣ بالبناء،
     * فالحراسة على الطول كانت كود ميت (2026-12-14).
     */
    internal fun rowsFor(bookLabel: (Int) -> String, refs: List<IntArray>): List<Row> =
        refs.map { ref ->
            val label = bookLabel(ref[0])
            Row(label, ref[2], bookIdOf(label), ref[1])
        }
}
