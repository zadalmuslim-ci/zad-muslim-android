/* © زاد المسلم · 2026 */
package zadcore

/**
 * بطاقة الراوي اللي الشاشة بتعرضها: الاسم، وسنة الوفاة، ومصدرها، وعدد أحاديثه.
 *
 * الملف ده هو **المصدر الوحيد لكلام الشاشة**، عشان الجُمل ما تتكتبش في مكانين وتختلف. والقواعد:
 *  - الاسم دايمًا من نص الحديث زي ما المصنف كتبه.
 *  - مفيش ترجمة في المصدر ⇒ «مش في المصدر»، وبلا تاريخ. مش بنسيب الخانة فاضية ومش بنخمّن.
 *  - الترجمة موجودة والمصدر ما كتبش سنة ⇒ «السنة مش في المصدر».
 *  - المصدر كتب سنة تقريبية («بضع وسبعين») ⇒ «السنة تقريبية في المصدر»، وبلا رقم.
 *  - المطابقة بالاسم بتتقال صريحة، والترجمة بترقمها.
 */
class NarratorCard(
    val name: String,
    /** في الفهرس المشحون ترجمة للراوي (تقريب التهذيب أو تهذيب التهذيب) — مش شرط يكون لها حال. */
    val inIndex: Boolean,
    val entryNum: Int?,
    val matchedByName: Boolean,
    /** «ت 73هـ» أو «السنة مش في المصدر» أو «السنة تقريبية في المصدر» أو «مش في المصدر». */
    val dateLabel: String,
    /** عبارة المصدر كما هي (فيها «مات سنة …») أو null. */
    val datePhrase: String?,
    /** سطر الحال: نصّ المصدر بملفه ورقم ترجمته، أو السطر الصريح لما مفيش. */
    val sourceLine: String,
    /** كام حديثًا في المكتبة فيه الراوي ده (٠ لو مش في الفهرس). */
    val hadiths: Int,
    /** سطر عدد الأحاديث كما بتعرضه الشاشة — الكلام هنا مش في الكومپوزابل. */
    val hadithsLabel: String,
)

object NarratorCards {

    /**
     * ترجمة كما جابها مصدرها — الشكل اللي [com.zadmuslim.app2.Rijal] بيرجّعه.
     * [byTahdhib] = الترجمة من تهذيب التهذيب: الاسم متطابق، والحال مش في المصدر.
     */
    class Entry(
        val num: Int,
        val name: String,
        val phrase: String?,
        val source: String,
        val byName: Boolean,
        val byTahdhib: Boolean = false,
    )

    /** السطر اللي بيتعرض لما مفيش راوٍ مفتوح — نفس النص في الشاشة وفي البروب، من مكان واحد. */
    const val NO_NAME = "اختار راويًا"

    const val NOTICE = "حال هذا الراوي غير متاح في المصادر المشحونة"

    /** الترجمة موجودة، والحال مش في المصدر: بنقول الترجمة ورقمها، وما بنخترعش حالًا. */
    fun tahdhibLine(source: String, num: Int): String =
        "الترجمة في " + source + " رقم " + num + " (مطابقة بالاسم) — الحال مش في المصدر"
    const val NOT_IN_SOURCE = "مش في المصدر"

    /** سطر صف حديث لكتاب مش مشحون مع التطبيق — عرض بلا وعد بفتح. */
    const val NOT_SHIPPED = "غير متوفر في النسخة"
    const val NO_YEAR = "السنة مش في المصدر"
    const val HEDGED_YEAR = "السنة تقريبية في المصدر"

    /** «صحيح البخاري · حديث ٤٢» — سطر واحد في قائمة أحاديث الراوي. */
    fun hadithLabel(book: String, num: Int): String = book + " · حديث " + num

    /** سطر عدد الأحاديث، أو نص صريح لما الرقم مش متاح. */
    fun hadithsLabel(hadiths: Int, indexAvailable: Boolean): String = when {
        !indexAvailable -> "فهرس الرواة غير متاح"
        hadiths <= 0 -> "مفيش حديث مسجَّل له في الفهرس"
        else -> "عدد أحاديثه في المكتبة: " + hadiths
    }

    fun of(name: String, entry: Entry?, death: DeathYear, hadiths: Int, indexAvailable: Boolean = true): NarratorCard {
        val count = hadithsLabel(hadiths, indexAvailable)
        if (entry == null) {
            return NarratorCard(name, false, null, false, NOT_IN_SOURCE, null, NOTICE, hadiths, count)
        }
        val label = when (death.status) {
            DeathYears.EXACT -> "ت " + death.year + "هـ"
            DeathYears.APPROX -> HEDGED_YEAR
            else -> NO_YEAR
        }
        val how = if (entry.byName && !entry.byTahdhib) " (مطابقة بالاسم: الترجمة رقم " + entry.num + ")" else ""
        val phrase = entry.phrase
        val line = when {
            // تهذيب التهذيب: الترجمة موجودة، والحال مش فيه — ما بنقولش «غير متاح» كأن الاسم غايب.
            entry.byTahdhib -> tahdhibLine(entry.source, entry.num)
            phrase == null -> NOTICE
            else -> "من نصّ " + entry.source + how + ": «" + phrase + "»"
        }
        return NarratorCard(name, true, entry.num, entry.byName, label, death.phrase, line, hadiths, count)
    }
}
