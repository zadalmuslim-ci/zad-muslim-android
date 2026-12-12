/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * **مصادر تاريخية لمواضع السيرة** — من `places_hist.js` المشحون، منقول من `places_hist_11.tsv`.
 *
 * ١١ موضع سيرة كان ليهم **أساس بس** ومفيش نص. المصادر جت:
 * **٨ بمصدر كلاسيكي بصفحة** (`status = مصدر متحقّق`) · **٣ حالة فاضية صادقة** (أور · أوروك · البتراء)
 * بتقول ليه مفيش مصدر — **بدل ما تتشال من القايمة أو يتألّف لها نص**.
 *
 * **قاعدة النقل:** النص **بالحرف** من المصدر. اللي في المصدر غلط مطبعي بيتساب زي ما هو، والصفحة
 * واسم الكتاب **معروضين للمستخدم** مش مخفيين.
 */
class PlaceHist(
    val id: String,
    val name: String,
    val text: String,
    val source: String,
    val page: String,
    val free: String,
    val url: String,
    val status: String,
) {
    /** مصدر كلاسيكي متحقّق بنص وصفحة. */
    val verified: Boolean get() = status == STATUS_VERIFIED && text.isNotBlank()

    companion object {
        const val STATUS_VERIFIED = "مصدر متحقّق"
    }
}

object KPlaceHist {

    @Volatile private var cache: Map<String, PlaceHist>? = null

    fun byId(): Map<String, PlaceHist> {
        cache?.let { return it }
        val m = LinkedHashMap<String, PlaceHist>()
        for (h in parse(Assets.placeHist)) if (!m.containsKey(h.id)) m[h.id] = h
        cache = m
        return m
    }

    fun of(key: String): PlaceHist? = byId()[key]

    fun resetForTest() { cache = null }

    fun parse(text: String): List<PlaceHist> {
        if (text.isBlank()) return emptyList()
        val at = text.indexOf("\"places\"")
        if (at < 0) return emptyList()
        val arr = text.indexOf('[', at)
        if (arr < 0) return emptyList()
        val out = ArrayList<PlaceHist>(16)
        var depth = 0
        var start = -1
        var i = arr
        while (i < text.length) {
            when (text[i]) {
                '{' -> { if (depth == 0) start = i; depth++ }
                '}' -> {
                    depth--
                    if (depth == 0 && start >= 0) {
                        val obj = text.substring(start, i + 1)
                        val id = str(obj, "id")
                        if (id != null) {
                            out.add(
                                PlaceHist(
                                    id = id,
                                    name = str(obj, "name_ar") ?: id,
                                    text = str(obj, "text") ?: "",
                                    source = str(obj, "source") ?: "",
                                    page = str(obj, "page") ?: "",
                                    free = str(obj, "free") ?: "",
                                    url = str(obj, "url") ?: "",
                                    status = str(obj, "status") ?: "",
                                )
                            )
                        }
                        start = -1
                    }
                }
                ']' -> if (depth == 0) return out
            }
            i++
        }
        return out
    }

    private fun str(obj: String, key: String): String? {
        val m = rx("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(obj) ?: return null
        return m.groupValues[1]
            .replace("\\\\n", "\n")
            .replace("\\\\\"", "\"")
            .replace("\\\\\\\\", "\\")
    }
}
