/* © زاد المسلم · 2026 */
package zadcore

/**
 * مسار المكتبة بواحد من محرّكين، والقرار في مكان واحد مقيس بالتشغيل.
 *
 * القاعدة: **الفهرس (ZSI1) الأول، و`CorpusSearch` بديل مش شاشة فاضية.**
 * الفهرس مش موجود · تلف · رجّع صفر نتايج ⇒ الشاشة تكمّل بالمحرك اللي بيبني فهرسه على الجهاز.
 * واللي بيختار هو الدالة دي، مش الشاشة: عشان المسارين يتستوا على الـJVM بدليل تشغيل،
 * مش بتجربة يد على جهاز.
 *
 * `source` في [Out] هو اللي الشاشة بتعرضه: `index` (ZSI1) أو `scan` (المحرك البديل).
 */
object LibFastRoute {

    class Out(
        /** `index` لو النتايج من فهرس ZSI1، `scan` لو من البديل. */
        val source: String,
        /** نتايج ZSI1 (فاضية لو رحنا للبديل). */
        val fast: List<SearchHit>,
        /** نتيجة البديل (null لو رحنا لـZSI1). */
        val fallback: Any?,
        /** ليه رحنا للبديل — للّوج، مش للمستخدم. */
        val why: String
    )

    /**
     * بحث بالمسار السريع، وبالبديل لو الفهرس مش صالح.
     *
     * @param index فهرس ZSI1 مفتوح، أو null لو الملف مش موجود/فشل فتحه.
     * @param resolve بيجيب عنوان القسم ونصه من الباك (زي `LibFast.search`).
     * @param fallback المحرك البديل (فهرس الجهاز) — بيتنادى بس لما المسار السريع ما ينفعش.
     */
    fun search(
        index: SearchIndex?,
        query: String?,
        limit: Int = 60,
        resolve: (bookKey: String, ordinal: Int) -> LibSearch.Doc?,
        fallback: () -> Any?
    ): Out {
        if (index == null) return Out("scan", emptyList(), fallback(), "no-index")
        if (query.isNullOrBlank()) return Out("scan", emptyList(), fallback(), "empty-query")
        val r = try {
            LibFast.search(index, query, limit, resolve)
        } catch (e: Throwable) {
            // فهرس تالف أو قراءة فشلت: البديل بيشتغل، والفشل بيتقال في `why` مش بيتخفى.
            return Out("scan", emptyList(), fallback(), "index-failed:" + e.javaClass.simpleName)
        }
        if (r.source == "index" && r.hits.isNotEmpty()) return Out("index", emptyList(), null, "")
        return Out("scan", emptyList(), fallback(), "index-empty")
    }
}
