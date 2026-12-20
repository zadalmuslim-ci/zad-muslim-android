/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore.search

/** نتيجة واحدة: الفقرة بمكانها في المكتبة، ودرجتها، ومقتطفها، وكام كلمة من الاستعلام فيها. */
class SearchHit(
    val doc: Int,
    val score: Double,
    val book: Int,
    val volume: Int,
    val section: Int,
    val line: Int,
    val start: Int,
    val end: Int,
    val words: Int,
    val matched: Int,
    val snippet: String,
    val ranges: List<IntRange>,
)

/**
 * نتيجة الاستعلام. [partial] معناها مفيش فقرة فيها **كل** الكلمات، واللي راجع أقرب حاجة:
 * أكتر عدد كلمات متطابقة، وبعدها أعلى درجة BM25. [missing] هي الكلمات اللي مش في الفهرس خالص،
 * ودي اللي الشاشة بتقول عليها «مش موجودة».
 *
 * [total] = عدد الفقرات المطابقة (مش عدد اللي راجع): في التطابق الكامل هي كل اللي فيها الكلمات كلها،
 * وفي الجزئي هي اللي فيها **أعلى** عدد كلمات متطابقة — فالرقم اللي الشاشة بتعرضه هو الحقيقة كلها،
 * مش طول القايمة.
 */
class SearchResult(
    val total: Int,
    val hits: List<SearchHit>,
    val partial: Boolean,
    val terms: List<String>,
    val missing: List<String>,
    val ms: Long,
    /** الفهرس نفسه ناقص (وقف عند سقف الذاكرة) — الرقم ده بيتقال للمستخدم مع النتيجة. */
    val indexCapped: Boolean,
) {
    val isEmpty: Boolean get() = hits.isEmpty()
}

/**
 * محرّك البحث: ترتيب BM25 على الفهرس المعكوس، وتطابق متعدد الكلمات.
 *
 * **المعادلة الموثّقة** (k1 = 1.2، b = 0.75 — [CorpusIndex.K1] و[CorpusIndex.B]):
 * ```
 * idf(t) = ln(1 + (N - df + 0.5) / (df + 0.5))
 * score(d) = Σ_t idf(t) · (tf(t,d) · (k1 + 1)) / (tf(t,d) + k1 · (1 - b + b · |d| / avgdl))
 * ```
 * `N` عدد الفقرات في الفهرس، `df` عدد الفقرات اللي فيها الكلمة، `tf` مرات الكلمة في الفقرة،
 * `|d|` كلمات الفقرة، `avgdl` متوسط كلمات الفقرة. الـidf هنا الصيغة اللي ما بترجعش سالب
 * (اللوغاريتم على (1 + …))، فكلمة شائعة جدًا بتضعف وزنها بدل ما تقلب الترتيب.
 *
 * **الاستعلام المتعدد:** AND الأول — الفقرة لازم تحتوي كل كلمات الاستعلام. لو مفيش ولا فقرة كده،
 * بيرجع جزئي: الفقرات اللي فيها أكتر عدد من الكلمات ([SearchResult.partial] = true)، ومعاه اسم
 * الكلمات اللي مش موجودة في الفهرس أصلًا. مفيش «تخمين»: الترتيب دايمًا بالدرجة، والفقرات اللي
 * فيها نفس الدرجة بترتيب ثابت (الأقصر الأول، وبعدها رقم الفقرة) فالنتايج ما بترقصش بين استعلامين.
 *
 * كل المصاحبات (scores/counts/stamp/touched) بتتحجز مرة واحدة بحجم عدد الفقرات وبتتستخدم تاني،
 * فالبحث ما بيحجزش ذاكرة جديدة لكل استعلام.
 */
class CorpusSearch(private val index: CorpusIndex) {

    private var scores = DoubleArray(0)
    private var counts = IntArray(0)
    private var stamp = IntArray(0)
    private var touched = IntArray(0)
    private var termSeen = IntArray(0)
    private var termTf = IntArray(0)
    private var gen = 0

    fun search(query: String, limit: Int = 40, text: (Int) -> CharSequence?): SearchResult {
        val t0 = System.nanoTime()
        val terms = ArabicNorm.terms(query)
        if (terms.isEmpty() || limit <= 0 || index.docCount == 0) {
            return SearchResult(0, emptyList(), false, terms, emptyList(), 0, index.capped)
        }
        val n = index.docCount
        if (scores.size < n) {
            scores = DoubleArray(n); counts = IntArray(n); stamp = IntArray(n); touched = IntArray(n)
            termSeen = IntArray(n); termTf = IntArray(n)
        }
        gen++
        if (gen == Int.MAX_VALUE) { java.util.Arrays.fill(stamp, 0); gen = 1 }
        var touchedN = 0

        val missing = ArrayList<String>(2)
        var usable = 0
        var tgen = 0
        val avg = index.avgWords
        for (term in terms) {
            // الكلمة بتتدوّر بشكلين: المجرّد والمعرَّف («مسجد» و«المسجد») — نفس الكلمة في الفهرس.
            val keys = ArabicNorm.keys(term)
            var df = 0
            for (key in keys) df += index.postingsSize(index.termId(key))
            if (df == 0) { missing.add(term); continue }
            usable++
            tgen++
            val idf = Math.log(1.0 + (n - df + 0.5) / (df + 0.5))
            for (key in keys) {
                val id = index.termId(key)
                val size = index.postingsSize(id)
                if (size == 0) continue
                val postings = index.postingsOf(id) ?: continue
                for (k in 0 until size) {
                    val packed = postings[k]
                    val doc = packed ushr 8
                    val tf = packed and 0xff
                    if (stamp[doc] != gen) {
                        stamp[doc] = gen; scores[doc] = 0.0; counts[doc] = 0
                        termSeen[doc] = 0; termTf[doc] = 0
                        touched[touchedN++] = doc
                    }
                    if (termSeen[doc] != tgen) { termSeen[doc] = tgen; counts[doc]++ }
                    val dl = index.words(doc)
                    val oldTf = termTf[doc]
                    val newTf = (oldTf + tf).coerceAtMost(255)
                    if (newTf == oldTf) continue
                    val norm = CorpusIndex.K1 * (1.0 - CorpusIndex.B + CorpusIndex.B * dl / avg)
                    val before = if (oldTf == 0) 0.0 else oldTf * (CorpusIndex.K1 + 1.0) / (oldTf + norm)
                    val after = newTf * (CorpusIndex.K1 + 1.0) / (newTf + norm)
                    scores[doc] += idf * (after - before)
                    termTf[doc] = newTf
                }
            }
        }

        // التطابق الكامل: الفقرة فيها كل الكلمات اللي في الفهرس فعلًا، ومفيش ولا كلمة ضايعة.
        var full = 0
        var best = 0
        for (k in 0 until touchedN) {
            val c = counts[touched[k]]
            if (c == usable) full++
            if (c > best) best = c
        }
        val partial = missing.isNotEmpty() || full == 0
        val need = if (partial) best else usable
        val cands = IntArray(if (partial) touchedN else full)
        var m = 0
        for (k in 0 until touchedN) {
            val doc = touched[k]
            if (counts[doc] == need && need > 0) cands[m++] = doc
        }
        val picked = topK(cands, m, limit)
        val hits = ArrayList<SearchHit>(picked.size)
        for (doc in picked) {
            val raw = text(doc) ?: continue
            val sn = Snippet.of(raw, terms)
            hits.add(
                SearchHit(
                    doc, scores[doc], index.book(doc), index.volume(doc), index.section(doc),
                    index.line(doc), index.start(doc), index.start(doc) + index.length(doc),
                    index.words(doc), counts[doc], sn.text, sn.ranges,
                )
            )
        }
        val ms = (System.nanoTime() - t0) / 1_000_000
        return SearchResult(m, hits, partial, terms, missing, ms, index.capped)
    }

    /**
     * أعلى [k] فقرة بالدرجة، بترتيب ثابت عند التساوي: الدرجة، وبعدها الفقرة الأقصر (أدق)، وبعدها رقم الفقرة.
     * كومة صغيرة بحجم [k] بدل ترتيب كل المرشّحين (المرشّحين ممكن يكونوا مئات الآلاف لكلمة شائعة).
     */
    private fun topK(cands: IntArray, n: Int, k: Int): IntArray {
        if (n == 0) return IntArray(0)
        val heapDoc = IntArray(k)
        var size = 0
        for (i in 0 until n) {
            val doc = cands[i]
            if (size < k) {
                heapDoc[size++] = doc
                if (size == k) for (p in (size / 2 - 1) downTo 0) siftDown(heapDoc, p, size)
            } else if (better(doc, heapDoc[0])) {
                heapDoc[0] = doc
                siftDown(heapDoc, 0, size)
            }
        }
        val out = IntArray(size)
        for (i in 0 until size) out[i] = heapDoc[i]
        // ترتيب إدراج: k صغيرة (سقف النتايج المعروضة)، ومقارنة واحدة بتحدّد الترتيب كله.
        for (i in 1 until size) {
            val v = out[i]
            var j = i - 1
            while (j >= 0 && compare(v, out[j]) < 0) { out[j + 1] = out[j]; j-- }
            out[j + 1] = v
        }
        return out
    }

    /** `true` لو a أحسن من b في الترتيب. */
    private fun better(a: Int, b: Int): Boolean = compare(a, b) < 0

    private fun compare(a: Int, b: Int): Int {
        val sa = scores[a]; val sb = scores[b]
        if (sa > sb) return -1
        if (sa < sb) return 1
        val wa = index.words(a); val wb = index.words(b)
        if (wa != wb) return wa - wb
        return a - b
    }

    /** كومة صغيرة: الجذر هو الأسوأ في المجموعة. */
    private fun siftDown(heap: IntArray, from: Int, size: Int) {
        var i = from
        while (true) {
            val l = i * 2 + 1
            if (l >= size) return
            var worst = l
            val r = l + 1
            if (r < size && compare(heap[r], heap[l]) > 0) worst = r
            if (compare(heap[worst], heap[i]) <= 0) return
            val t = heap[i]; heap[i] = heap[worst]; heap[worst] = t
            i = worst
        }
    }
}
