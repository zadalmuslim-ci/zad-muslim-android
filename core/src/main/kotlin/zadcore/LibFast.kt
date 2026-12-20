/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/**
 * المسار السريع لبحث المكتبة: فهرس ZSI1 بدل المسح الكامل.
 *
 * الشاشة بتحاول المسار ده الأول، ولو رجّع صفر بتكمّل بالمسح الكامل ([LibSearch.scan]). النتيجة
 * اللي بترجع من هنا **مسار واحد**: إما فهرس، أو مسح — مش خليط. الحقل [Result.source] بيقول
 * الشاشة تعرض إيه، فمفيش قايمة مخلوطة بتتدّعى إنها ترتيب واحد.
 *
 * الفهرس بيحتفظ بالكلمات وإزاحات الأقسام بس، مش بالنص. النص والعنوان بييجوا من [resolve] اللي
 * الشاشة بتوفّره (بتقرأ القسم من الباك)، عشان المقتطف يطلع من النص الأصلي بحروفه زي المسح.
 */
object LibFast {

    /** مسار واحد بس: `index` لو الفهرس رجّع نتايج، `scan` لو الشاشة لازم تكمّل بالمسح. */
    class Result(val source: String, val hits: List<LibSearch.Hit>, val ms: Long)

    /**
     * بحث في [index] وترجمة النتايج لمقتطفات من النص الأصلي.
     *
     * @param resolve بيرجّع عنوان القسم ونصه من المصدر (الباك)، أو null لو القسم مش متاح.
     * @return [Result] بمصدر `index` لو فيه نتايج، و`scan` (بقايمة فاضية) لو مفيش — الشاشة عندها بتكمّل.
     */
    fun search(
        index: SearchIndex,
        query: String?,
        limit: Int = 60,
        resolve: (bookKey: String, ordinal: Int) -> LibSearch.Doc?
    ): Result {
        val t0 = System.nanoTime()
        val plan = LibSearch.plan(query)
        if (plan == null || limit <= 0) return Result("scan", emptyList(), 0)
        val raw = BookSearch.search(index, query ?: "", limit = limit) { _, _ -> null }
        val hits = ArrayList<LibSearch.Hit>(raw.size)
        for (h in raw) {
            val doc = resolve(h.bookKey, h.ordinal) ?: continue
            var at = -1
            var best = -1
            for ((i, para) in doc.paras.withIndex()) {
                val n = SearchNorm.norm(para)
                if (n.isEmpty()) continue
                if (LibSearch.match(n, plan)) {
                    val ph = if (LibSearch.phrase(n, plan)) 1 else 0
                    if (ph > best) { best = ph; at = i }
                    if (ph == 1) break
                }
            }
            val para = if (at >= 0) at else 0
            val text = doc.paras.getOrNull(para) ?: ""
            hits.add(LibSearch.Hit(doc.book, doc.section, para, best == 1, LibSearch.snippet(text, plan)))
        }
        val ms = (System.nanoTime() - t0) / 1_000_000
        return if (hits.isEmpty()) Result("scan", emptyList(), ms) else Result("index", hits, ms)
    }
}
