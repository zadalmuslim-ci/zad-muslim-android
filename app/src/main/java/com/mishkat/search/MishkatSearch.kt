package com.mishkat.search

import java.io.File
import kotlin.math.ln
import kotlin.math.max

/**
 * محرك بحث لفظي داخل الكتاب — BM25 على المتون + تطبيع مصري + قاموس صغير.
 * مفيش موديل، مفيش نت، مفيش صلاحيات.
 *
 * الأرقام المرجعية (٢٧ سؤال حقيقي على ١٧٦٢٧ قسم): باب top-3 = ١٩ · قسم top-1 = ١٢.
 */
object MishkatSearch {

    private val DIAC = Regex("[\\u064B-\\u0652\\u0670\\u0640]")
    private val PUNCT = Regex("[^\\w\\u0621-\\u064A\\s]")

    private val STOP = setOf(
        "في","من","على","الى","إلى","عن","ان","أن","إن","ما","لا","لم","لن","هذا","هذه","ذلك","تلك",
        "هو","هي","هم","كان","كانت","يكون","تكون","قد","وقد","كل","بعض","غير","بين","حتى","اذا","إذا",
        "او","أو","ثم","كما","لكن","بل","ولا","وما","فهو","وهي","التي","الذي","الذين","قال","قالت",
        "قالوا","فقال","وقال","روى","روي","حدثنا","أخبرنا","ايه","إيه","كام","يعني","بتاع","فين",
        "ازاي","إزاي","اعمل","أعمل","ينفع","حاجة","حاجه","واحد","عشان","علشان","مش","دلوقتي","كده",
        "انا","أنا","انت","لو","يا"
    )
    private val STOP2 = setOf(
        "علي","عليه","عليها","الي","اليها","فيه","فيها","به","بها","له","لها","منه","منها","عنه",
        "عنها","وان","فان","انه","انها","انهم","قد","كان","كانت","يكون","تكون","كل","بعض","غير",
        "بين","حتي","ثم","كما","لكن","بل","ولا","وما","فهو","وهي","التي","الذي","الذين","هذا","هذه",
        "ذلك","تلك","هو","هي","هم","ما","لا","لم","لن","من","في","عن","ان","اذا","او","ايضا","كذلك",
        "حين","عند","لدي","سوي","دون","ضمن","خلال"
    )
    private val SUF = listOf("ها","هم","هن","كم","نا","ات","ون","ين","ان")
    private val P1 = listOf("وال","بال","كال","فال")

    /** القاموس المصري. الشاهد جنب كل زوج في assets/fiqh_dict.tsv. */
    var dict: Map<String, String> = emptyMap()
        private set

    fun loadDict(file: File) {
        dict = file.readLines(Charsets.UTF_8)
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { line ->
                val p = line.split('\t')
                if (p.size >= 2) p[0].trim() to p[1].trim() else null
            }.toMap()
    }

    fun norm(t: String): String = DIAC.replace(t, "")
        .replace('أ','ا').replace('إ','ا').replace('آ','ا').replace('ٱ','ا')
        .replace('ى','ي').replace('ئ','ي').replace('ؤ','و').replace('ة','ه')

    fun stem(w0: String): String {
        var w = w0
        var stripped = false
        for (p in P1) if (w.startsWith(p) && w.length > 5) { w = w.substring(3); stripped = true; break }
        if (!stripped && w.startsWith("ال") && w.length > 4) w = w.substring(2)
        for (s in SUF) if (w.endsWith(s) && w.length - s.length >= 4) return w.dropLast(s.length)
        if (w.endsWith("ه") && w.length >= 5) return w.dropLast(1)
        if (w.endsWith("ا") && w.length >= 4) return w.dropLast(1)
        return w
    }

    fun tok(text: String): List<String> {
        val t = PUNCT.replace(norm(text), " ").lowercase()
        val out = ArrayList<String>(t.length / 4)
        for (w in t.split(Regex("\\s+"))) {
            if (w.length < 2 || w in STOP) continue
            val s = stem(w)
            if (s.length >= 2 && s !in STOP2) out.add(s)
        }
        return out
    }

    /** قسم واحد جوه الكتاب. */
    class Section(val ordinal: Int, val title: String, val body: String)

    /** فهرس كتاب واحد — يتبني أول فتح ويتخزن في filesDir. */
    class Index(val book: String, val sections: List<Section>) {
        private val inv: Array<HashMap<String, Int>>
        private val dl: IntArray
        private val avgdl: Double
        private val chapOf: IntArray
        private val cinv: Array<HashMap<String, Int>>
        private val cdl: IntArray
        private val cavgdl: Double
        val chapterCount: Int

        init {
            val n = sections.size
            inv = Array(n) { HashMap() }
            dl = IntArray(n)
            chapOf = IntArray(n)
            var cur = 0
            for (i in 0 until n) {
                val t = sections[i].title.trim()
                if (t.startsWith("باب") || t.startsWith("كتاب") || t.startsWith("فصل")) cur = i
                chapOf[i] = cur
                val d = tok(sections[i].body)
                dl[i] = d.size
                val m = inv[i]
                for (w in d) m[w] = (m[w] ?: 0) + 1
            }
            avgdl = max(1e-9, dl.sum().toDouble() / max(1, n))

            val chs = sortedMapOf<Int, MutableList<Int>>()
            for (i in 0 until n) chs.getOrPut(chapOf[i]) { ArrayList() }.add(i)
            chapterCount = chs.size
            cinv = Array(chapterCount) { HashMap() }
            cdl = IntArray(chapterCount)
            chs.entries.forEachIndexed { j, (_, members) ->
                val sb = StringBuilder()
                for (i in members) sb.append(sections[i].body).append(' ')
                val d = tok(sb.toString())
                cdl[j] = d.size
                val m = cinv[j]
                for (w in d) m[w] = (m[w] ?: 0) + 1
            }
            cavgdl = max(1e-9, cdl.sum().toDouble() / max(1, chapterCount))
        }

        private fun bm25(query: Set<String>, inv: Array<HashMap<String, Int>>, dl: IntArray,
                         avg: Double): DoubleArray {
            val n = inv.size
            val sc = DoubleArray(n)
            for (w in query) {
                var df = 0
                for (i in 0 until n) if (inv[i].containsKey(w)) df++
                if (df == 0) continue
                val idf = ln(1 + (n - df + 0.5) / (df + 0.5))
                for (i in 0 until n) {
                    val tf = inv[i][w] ?: continue
                    sc[i] += idf * (tf * 2.2) / (tf + 1.2 * (0.25 + 0.75 * dl[i] / avg))
                }
            }
            return sc
        }

        /** فهرس الباب اللي فيه قسم معيّن (بالرقم الأصلي). */
        fun chapterOfOrdinal(ordinal: Int): Int? {
            val i = sections.indexOfFirst { it.ordinal == ordinal }
            return if (i >= 0) chapOf[i] else null
        }

        /** عنوان الباب (عنوان أول قسم فيه). */
        fun chapterTitle(chapterIdx: Int): String =
            sections.getOrNull(chapterIdx)?.title ?: ""

        /** بيرجّع (أقسام، أبواب) مرتّبين. */
        fun search(question: String, topK: Int = 3): Pair<List<Section>, List<Int>> {
            val q = HashSet(tok(question))
            for (w in q.toList()) dict[w]?.let { q.add(it) }
            val secSc = bm25(q, inv, dl, avgdl)
            val secs = sections.indices.sortedByDescending { secSc[it] }.take(topK).map { sections[it] }
            val chSc = bm25(q, cinv, cdl, cavgdl)
            val chs = chSc.indices.sortedByDescending { chSc[it] }.take(topK).toList()
            return secs to chs
        }
    }
}
