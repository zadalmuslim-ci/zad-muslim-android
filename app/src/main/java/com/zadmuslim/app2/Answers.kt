/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.AnswerEngine

/**
 * **الباب الوحيد للجواب** في التطبيق.
 *
 * كل شاشة عايزة جواب بتمر من هنا — مفيش شاشة بتنادي `AnswerEngine` ولا `CorpusSearchIndex.search`
 * مباشرة. السبب مش تنظيم كود: طول ما فيه أكتر من مدخل، فيه أكتر من جواب، والمستخدم بيشوف
 * الاتنين ويفتكر إنهم حقيقة واحدة. البوابة `tools/gate_single_answer_path.py` بتمنع الرجوع.
 *
 * النتايج (قوايم البحث) بتمر من [rows] — نفس المدخل، عشان الفهرس يتفتح مرة واحدة ومحدش يفتحه تاني.
 */
object Answers {

    /** جواب سؤال: مقطع من نص مشحون بمصدره، أو «مفيش نص» + أقرب ٣. */
    fun ask(q: String): AnswerEngine.Answer = AnswerEngine.ask(
        CorpusSearchIndex.shippedIndex(),
        q,
        { key, ordinal -> CorpusSearchIndex.resolveDoc(key, ordinal) },
        { key -> BookCats.of(key) },
    )

    /** قايمة نتايج (مش جواب) للشاشات اللي بتعرض مواضع. */
    fun rows(q: String, limit: Int = 40) = CorpusSearchIndex.search(q, limit)

    /** فتح الفهرس + الكتالوج مرة واحدة. بتتنادى عند الإقلاع مش عند أول بحث. */
    fun ensure(lib: OiLib?, oiIndexJs: String) {
        BookCats.ensure(lib)
        CorpusSearchIndex.ensure(lib, oiIndexJs)
    }
}
