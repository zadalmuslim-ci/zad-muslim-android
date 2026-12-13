/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * قرار «النتيجة دي إجابة ولا قريبة؟» — منطق نقي، بلا أندرويد، عشان يتقاس على الـJVM.
 *
 * **ليه (قياس 2026-12-13):** ٥٤٪ من الأسئلة بيلاقي إجابة في أول ٥ نتايج (مدى ٤٥–٦٣٪). يعني نص
 * الأسئلة تقريبًا **مالهاش** إجابة قوية، والواجهة كانت بتعرض ٥ نتايج ضعيفة كأنها إجابة — أو تقول
 * «مفيش نتايج» وتقفل الباب. الاتنين مش صادقين.
 *
 * القاعدة المعلنة (مش رقم سحري): النتيجة **قوية** لما تطابق **كل** كلمات البحث. اللي طابق بعضها
 * **قريبة**، وبتتسمّى كده في الواجهة. ولما مفيش قوية، الشاشة بتقول السبب وبتقترح ٣ كلمات من
 * **نص النتايج القريبة نفسها** (كلمات من الفهرس، مش تخمين).
 */
object SearchHonesty {

    const val NO_STRONG = "مفيش نتيجة قوية. جرّب كلمة من الحديث نفسه، مش من السؤال"

    /** أقل طول لكلمة مقترحة — أقصر من كده حروف جر ووصل. */
    private const val MIN_SUGGEST_LEN = 3

    data class Verdict(
        val strong: Int,
        val weak: Int,
        /** نص يظهر للمستخدم، أو `null` لو فيه نتائج قوية. */
        val message: String?,
        /** ٣ كلمات على الأكثر، من نص النتايج القريبة، مش موجودة في السؤال. */
        val suggestions: List<String>,
    )

    /**
     * @param query سؤال المستخدم كما كتبه.
     * @param matchedPerHit عدد كلمات البحث المطابقة في كل نتيجة (نفس ترتيب [texts]).
     * @param termCount عدد كلمات البحث بعد التطبيع.
     * @param texts مقتطفات النتايج — منها بس بتتاخد الاقتراحات.
     */
    fun judge(
        query: String,
        matchedPerHit: List<Int>,
        termCount: Int,
        texts: List<String>,
        maxSuggest: Int = 3,
    ): Verdict {
        val strong = matchedPerHit.count { it >= termCount && termCount > 0 }
        val weak = matchedPerHit.size - strong
        if (strong > 0) return Verdict(strong, weak, null, emptyList())
        return Verdict(strong, weak, NO_STRONG, suggest(query, texts, maxSuggest))
    }

    /** كلمات متكررة في نص النتايج القريبة ومش موجودة في السؤال — مصدرها الفهرس مش الخيال. */
    fun suggest(query: String, texts: List<String>, maxSuggest: Int = 3): List<String> {
        val inQuery = words(query).toSet()
        val freq = LinkedHashMap<String, Int>()
        for (t in texts) for (w in words(t)) {
            if (w in inQuery) continue
            freq[w] = (freq[w] ?: 0) + 1
        }
        return freq.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }
            .take(maxSuggest)
    }

    /** تطبيع خفيف: الحركات والتشكيل وأل التعريف، عشان «الحديث» و«حديث» ما يبقوش كلمتين. */
    private fun words(s: String): List<String> = s
        .replace(Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED]"), "")
        .replace(Regex("[^\\p{L}\\s]"), " ")
        .split(Regex("\\s+"))
        .map { it.trim() }
        .filter { it.length >= MIN_SUGGEST_LEN }
        .map { if (it.startsWith("ال") && it.length > 4) it.substring(2) else it }
}
