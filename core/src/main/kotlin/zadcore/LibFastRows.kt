/* © زاد المسلم · 2026 */
package zadcore

/**
 * صفوف عرض من فهرس ZSI1 — الطبقة اللي الشاشة بترسمها، بدل ما تتعامل مع `SearchHit` الداخلي.
 *
 * الفرق المهم عن `CorpusSearchIndex`: هنا **مفيش رقم فقرة في فهرس الجهاز**. كل صف بيحمل
 * `bookKey` + `ordinal`، والفتح بيتم بيهم عن طريق [section] — نفس الـ`resolve` اللي بيجيب النص
 * من الحزمة. كده الشاشة تقدر تفتح القسم اللي الفهرس قصده بالظبط، مش رقم مقرّب.
 *
 * أي فشل (فهرس مش موجود · تالف · استعلام فاضي) بيرجّع قايمة فاضية **مش استثناء**: الشاشة
 * بعدها تكمّل بـ`CorpusSearchIndex` (المسار البديل)، ومفيش حالة بتطلع فيها شاشة فاضية.
 */
object LibFastRows {

    /** صف عرض: اللي المستخدم بيشوفه + اللي الفتح محتاجه. */
    class Row(
        val bookKey: String,
        val bookName: String,
        val ordinal: Int,
        val title: String,
        val snippet: String,
        val score: Double
    )

    /**
     * بحث في فهرس ZSI1 وترجمة النتايج لصفوف عرض.
     *
     * @param index فهرس مفتوح، أو null لو الملف مش موجود/فشل فتحه.
     * @param resolve بيجيب القسم من الحزمة بـ`bookKey` و`ordinal` — نفس الدالة اللي [section] بتستخدمها.
     * @return صفوف جاهزة للعرض؛ فاضية لو مفيش فهرس أو مفيش نتايج أو حصل خطأ.
     */
    fun rows(
        index: SearchIndex?,
        query: String?,
        limit: Int = 60,
        resolve: (bookKey: String, ordinal: Int) -> LibSearch.Doc?
    ): List<Row> {
        if (index == null || query.isNullOrBlank() || limit <= 0) return emptyList()
        val hits = try {
            BookSearch.search(index, query, limit = limit) { bk, ord ->
                resolve(bk, ord)?.paras?.joinToString("\n")
            }
        } catch (e: Throwable) {
            return emptyList()
        }
        if (hits.isEmpty()) return emptyList()
        val out = ArrayList<Row>(hits.size)
        for (h in hits) out.add(Row(h.bookKey, h.bookName, h.ordinal, h.title, h.snippet, h.score))
        return out
    }

    /**
     * نص القسم اللي صف بيشاور عليه — للفتح ولعرض الموضع في سياقه.
     * `null` لو القسم مش متاح (حزمة مش مستوردة) — الشاشة بتقول كده، مش بتعرض نص مقطوع.
     */
    fun section(
        bookKey: String,
        ordinal: Int,
        resolve: (bookKey: String, ordinal: Int) -> LibSearch.Doc?
    ): List<String>? = try {
        resolve(bookKey, ordinal)?.paras
    } catch (e: Throwable) {
        null
    }

    /** الفقرة اللي فيها أول كلمة مطابقة — عشان الفتح ينزل على نفس السطر اللي في المقتطف. */
    fun paragraphOf(snippet: String, paras: List<String>): Int {
        if (paras.isEmpty()) return 0
        val probe = snippet.replace("«", "").replace("»", "").replace("…", " ").trim()
        if (probe.isEmpty()) return 0
        val head = probe.split(' ').filter { it.length > 1 }.take(4).joinToString(" ")
        if (head.isEmpty()) return 0
        for ((i, p) in paras.withIndex()) if (p.contains(head)) return i
        val first = probe.split(' ').firstOrNull { it.length > 1 } ?: return 0
        for ((i, p) in paras.withIndex()) if (p.contains(first)) return i
        return 0
    }
}
