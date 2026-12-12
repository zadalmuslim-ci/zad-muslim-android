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
 *
 * 2026-12-12: كان `Out.fast` بيتبني فاضي في كل الحالات — يعني حتى لما الفهرس يرجّع نتايج
 * كان اللي بيطلع للشاشة صفر صفوف، والنتايج بتتحسب وتترمي. دلوقتي [Out.rows] هي نفس الصفوف
 * اللي [LibFastRows.rows] رجّعتها، فالمسار اللي بيتقاس هو المسار اللي بيرسم.
 */
object LibFastRoute {

    class Out(
        /** `index` لو النتايج من فهرس ZSI1، `scan` لو من البديل. */
        val source: String,
        /** صفوف العرض من الفهرس (فاضية لو رحنا للبديل). */
        val rows: List<LibFastRows.Row>,
        /** نتيجة البديل (null لو رحنا لـZSI1). */
        val fallback: Any?,
        /** ليه رحنا للبديل — للّوج، مش للمستخدم. */
        val why: String
    )

    /**
     * بحث بالمسار السريع، وبالبديل لو الفهرس مش صالح.
     *
     * @param index فهرس ZSI1 مفتوح، أو null لو الملف مش موجود/فشل فتحه.
     * @param resolve بيجيب القسم من الباك بـ`bookKey` و`ordinal` — نفس الدالة اللي [LibFastRows.section] بتستخدمها.
     * @param fallback المحرك البديل (فهرس الجهاز) — بيتنادى بس لما المسار السريع ما ينفعش.
     */
    fun search(
        index: SearchIndex?,
        query: String?,
        limit: Int = 60,
        resolve: (bookKey: String, ordinal: Int) -> LibSearch.Doc?,
        /** أقل عدد صفوف مقبول من الفهرس قبل ما نضمّ البديل. 0 = الفهرس كفاية لو رجّع صف واحد. */
        thin: Int = 0,
        fallback: () -> Any?
    ): Out {
        if (index == null) return Out("scan", emptyList(), fallback(), "no-index")
        if (query.isNullOrBlank()) return Out("scan", emptyList(), fallback(), "empty-query")
        val rows = try {
            LibFastRows.rows(index, query, limit, resolve)
        } catch (e: Throwable) {
            // فهرس تالف أو قراءة فشلت: البديل بيشتغل، والفشل بيتقال في `why` مش بيتخفى.
            val why = "index-failed:" + e.javaClass.simpleName +
                (if (e.message.isNullOrBlank()) "" else ":" + e.message)
            return Out("scan", emptyList(), fallback(), why)
        }
        if (rows.isEmpty()) return Out("scan", emptyList(), fallback(), "index-empty")
        // فهرس العناوين قوي على أسئلة الأسماء وضعيف على سؤال المتن: لو رجّع أقل من [thin]
        // بنضمّ البديل في نفس الاستعلام بدل ما نعرض قايمة ناقصة. الصفوف بترجع معاه —
        // مش بنرمي اللي الفهرس لاقاه، و`fallback` بيسيب للشاشة تقرر تعرضه إزاي.
        if (thin > 0 && rows.size < thin) return Out("index+scan", rows, fallback(), "thin:" + rows.size)
        return Out("index", rows, null, "")
    }
}
