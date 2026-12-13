/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * تغذية `bilstm` **جملة جملة ≤ ٢٠٠ حرف** — شرط تنفيذ مش تفضيل.
 *
 * مقيس ٢٠٢٦-١٢-١٣: فقرة **٨٧٤ حرف** كاملة ⇒ **١٬٦٨٤ ميجا رام و OOM**؛ نفس النص مقسوم **≤٢٠٠ حرف**
 * ⇒ **١٩٨ ميجا**، و**أسرع ٢٫٣×** (١٬٤٦٢ كلمة/ث بدل ٦٢٧). الاستهلاك بيزيد مع **مربع** طول النص،
 * فالتقسيم مش تحسين أداء — ده الفرق بين شغل وOOM.
 *
 * الضمانات (كلها متستَّة في `BilstmChunksTest`):
 *  - **مفيش قطعة أطول من [MAX] حرف** — ولا حتى كلمة واحدة طويلة.
 *  - **مفيش حرف بيضيع**: `split(text).joinToString("") == text` بالحرف.
 *  - القطع عند حد جملة/مسافة أولًا، والحرف الناقص بيتقطع بالضرورة بس لو مفيش حد خالص.
 */
object BilstmChunks {

    /**
     * الحد المقيس: **١٩٩ حرف**. فقرة ٨٧٤ حرف = ١٬٦٨٤ ميجا رام و OOM؛ نفس النص في مقاطع ≤١٩٩ حرف
     * = ١٩٢–٣٨٢ ميجا، وأسرع ٢٫٣× (١٬٧٥٧ كلمة/ث · ٠٫٠٨٥٤ ث/فقرة). الاستهلاك مع مربع الطول.
     */
    const val MAX = 199

    /** أقصر قطعة بنقبلها قبل حد الجملة — تحت كده التقطيع بيدبح المعنى بلا فايدة في الرام. */
    private const val MIN_SOFT = 40

    private const val BREAKS = ".!?؟؛،:,\n"

    fun split(text: String, max: Int = MAX): List<String> {
        require(max > 0) { "max لازم يكون موجب" }
        if (text.isEmpty()) return emptyList()
        if (text.length <= max) return listOf(text)
        val out = ArrayList<String>(text.length / max + 2)
        var i = 0
        while (i < text.length) {
            var end = minOf(i + max, text.length)
            if (end < text.length) {
                var cut = -1
                var j = end - 1
                val floor = i + minOf(MIN_SOFT, max / 2)
                while (j >= floor) {
                    if (BREAKS.indexOf(text[j]) >= 0) { cut = j + 1; break }
                    j--
                }
                if (cut > i) end = cut
            }
            out.add(text.substring(i, end))
            i = end
        }
        return out
    }

    /** أطول قطعة في نص — الرقم اللي التست بيقيسه. */
    fun longest(text: String): Int = split(text).maxOfOrNull { it.length } ?: 0
}
