/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore.search

/**
 * الفهرس المعكوس: كلمة ← قايمة الفقرات اللي فيها الكلمة (وعدد مراتها في كل فقرة).
 *
 * ثلاث طبقات، وكلها بأعداد صحيحة (مفيش كائن لكل كلمة ولا لكل إشارة):
 *  - [TermTable]: قاموس الكلمات — جدول تجزئة بعنونة مفتوحة، والكلمة نفسها محفوظة UTF-8 في مخزن واحد
 *    ومقارنتها بالبايت (الهاش لوحده ما بيكفيش: تصادم واحد معناه نتيجة غلط).
 *  - [Postings]: لكل كلمة مصفوفة إشارات بتكبر بالضعف. الإشارة الواحدة عدد صحيح: `docId << 8 | tf`.
 *  - جدول الفقرات: ٥ مصفوفات (مكان الفقرة، رقم السطر، البداية، الطول، عدد الكلمات) = ١٦ بايت للفقرة.
 *
 * **مفيش نص محفوظ في الفهرس.** النص بيتقرأ من الحزمة وقت الحاجة (المقتطف)، فالفهرس بيفضل صغير،
 * والذاكرة محدودة بسقف صريح [IndexBuilder.budgetBytes]: الباني بيقف عند السقف وبيعلّم [CorpusIndex.capped]،
 * بدل ما يفرقع في وش المستخدم. الرقم اللي بيهم في التقرير: [CorpusIndex.bytesPer100kWords].
 */
class CorpusIndex internal constructor(
    private val terms: TermTable,
    private val post: Postings,
    private val where: IntArray,
    private val line: IntArray,
    private val start: IntArray,
    private val length: ShortArray,
    private val wordCount: ShortArray,
    val docCount: Int,
    val totalWords: Long,
    /** الفهرس وقف عند السقف: اللي اتقرأ بعده مش مفهرس. الرقم مقيس، والشاشة بتقوله. */
    val capped: Boolean,
    val budgetBytes: Long,
) {
    /** عدد الكلمات المختلفة في الفهرس. */
    fun termCount(): Int = terms.size()

    /** عدد الإشارات (كلمة × فقرة). */
    fun postingCount(): Long = post.count()

    /** حجم الفهرس بالبايت كما هو في الرام (المصفوفات بسعة كل واحدة، مش طولها المنطقي). */
    fun bytes(): Long = dictBytes() + postingBytes() + docTableBytes()

    /** نصيب قاموس الكلمات من الذاكرة. */
    fun dictBytes(): Long = terms.bytes()

    /** نصيب قوايم الإشارات من الذاكرة. */
    fun postingBytes(): Long = post.bytes()

    /** نصيب جدول الفقرات من الذاكرة. */
    fun docTableBytes(): Long = docBytes(where.size)

    /** حجم الفهرس لكل ١٠٠ ألف كلمة — الرقم اللي بيتقاس على الكوربس الحقيقي. */
    fun bytesPer100kWords(): Double = if (totalWords <= 0L) 0.0 else bytes() * 100_000.0 / totalWords

    fun book(doc: Int): Int = where[doc] ushr 22
    fun volume(doc: Int): Int = (where[doc] ushr 15) and 0x7f
    fun section(doc: Int): Int = where[doc] and 0x7fff
    fun line(doc: Int): Int = line[doc]
    fun start(doc: Int): Int = start[doc]
    fun length(doc: Int): Int = length[doc].toInt()
    fun words(doc: Int): Int = wordCount[doc].toInt()

    /** عدد الفقرات اللي فيها الكلمة (df). صفر يعني الكلمة مش في الفهرس. */
    fun df(term: String): Int = post.size(terms.find(term))

    internal fun termId(term: String): Int = terms.find(term)

    internal fun postingsOf(id: Int): IntArray? = post.list(id)

    internal fun postingsSize(id: Int): Int = post.size(id)

    /** متوسط طول الفقرة بالكلمات — مقام تطبيع BM25. */
    val avgWords: Double get() = if (docCount == 0) 0.0 else totalWords.toDouble() / docCount

    companion object {
        /** ثوابت BM25 الموثّقة (المستخدمة في [CorpusSearch]): k1=1.2 و b=0.75. */
        const val K1 = 1.2
        const val B = 0.75

        /** ١٦ بايت للفقرة: مكان(٤) + سطر(٤) + بداية(٤) + طول(٢) + كلمات(٢). */
        fun docBytes(docs: Int): Long = docs.toLong() * 16L
    }
}

/**
 * باني الفهرس: بياخد الفقرات واحدة واحدة وهو بيقرأ الحزمة، وبيبني الفهرس في الرام.
 *
 * السقف [budgetBytes] بيتقاس على السعة الفعلية للمصفوفات (مش على عدد الفقرات)، والبناء بيقف
 * عند أول فقرة تعدّي السقف: [capped] بيبقى true، واللي بعده ما بيتفهرسش. مفيش استثناء ولا انفجار ذاكرة.
 */
class IndexBuilder(val budgetBytes: Long = DEFAULT_BUDGET) {

    private val terms = TermTable()
    private val post = Postings()

    private var where = IntArray(256)
    private var lineArr = IntArray(256)
    private var startArr = IntArray(256)
    private var lenArr = ShortArray(256)
    private var wordsArr = ShortArray(256)
    private var docs = 0
    private var words = 0L
    private var stopped = false

    private var tfGen = IntArray(1024)
    private var tfCount = IntArray(1024)
    private var gen = 0
    private var distinct = IntArray(256)
    private val keyBuf = StringBuilder(48)

    /** هل الفهرس وقف عند السقف؟ */
    val capped: Boolean get() = stopped

    fun docCount(): Int = docs

    fun bytes(): Long = terms.bytes() + post.bytes() + CorpusIndex.docBytes(where.size)

    /**
     * بيضيف فقرة مطبَّعة ([normalized] = خرج [ArabicNorm.normalize] على نص المقطع).
     * بيرجّع `false` لو السقف اتعدّى (الفهرس كمل لحد هناك ووقف).
     *
     * المكان بيتخزّن في ٣٢ بت: كتاب ١٠ بت (٠-١٠٢٣) · جزء ٧ بت (٠-١٢٧) · فصل ١٥ بت (٠-٣٢٧٦٧). اللي بره
     * المدى ده بيترفض بدل ما يتقص ويشاور على مكان غلط — والشاشة بتعرض «الجزء» من نفس الرقم ده.
     */
    fun add(book: Int, volume: Int, section: Int, line: Int, start: Int, end: Int, normalized: String): Boolean {
        if (stopped) return false
        if (book !in 0..1023 || volume !in 0..127 || section !in 0..32767) return false
        if (normalized.isEmpty()) return false
        if (bytes() > budgetBytes) { stopped = true; return false }

        val n = normalized.length
        if (docs == where.size) grow()
        val doc = docs
        gen++
        var distinctN = 0
        var w = 0
        var i = 0
        while (i < n) {
            var j = normalized.indexOf(' ', i)
            if (j < 0) j = n
            if (j > i) {
                // مفتاح الفهرس = الكلمة من غير سوابقها (ال/و/ب/ل/ك)، فـ«الصلاة» و«صلاة» مفتاح واحد.
                val id = internKey(normalized, i, j)
                if (id >= 0) {
                    if (id >= tfGen.size) growTf(id + 1)
                    if (tfGen[id] != gen) { tfGen[id] = gen; tfCount[id] = 0 }
                    if (tfCount[id] < 255) tfCount[id]++
                    if (tfCount[id] == 1) {
                        if (distinctN == distinct.size) distinct = distinct.copyOf(distinctN * 2)
                        distinct[distinctN++] = id
                    }
                }
                w++
            }
            i = j + 1
        }
        if (distinctN == 0) return false
        for (k in 0 until distinctN) {
            val id = distinct[k]
            post.add(id, (doc shl 8) or tfCount[id])
        }
        where[doc] = (book shl 22) or (volume shl 15) or section
        lineArr[doc] = line
        startArr[doc] = start
        lenArr[doc] = (end - start).coerceIn(0, 32767).toShort()
        wordsArr[doc] = w.coerceIn(0, 32767).toShort()
        docs = doc + 1
        words += w
        return true
    }

    fun build(): CorpusIndex = CorpusIndex(
        terms, post, where, lineArr, startArr, lenArr, wordsArr,
        docs, words, stopped, budgetBytes,
    )

    /**
     * بيدخل مفتاح الكلمة في القاموس. لو الكلمة من غير سوابق (الحالة الشائعة) بتتقرأ من النص مباشرة
     * بلا String جديد؛ ولو فيها سابق بيتكتب المفتاح («#» + الباقي) في مخزن مؤقت واحد بيتعاد استخدامه.
     */
    private fun internKey(cs: CharSequence, from: Int, to: Int): Int {
        val skip = ArabicNorm.prefixSkip(cs, from, to)
        if (skip == 0) return terms.intern(cs, from, to)
        keyBuf.setLength(0)
        keyBuf.append('#')
        keyBuf.append(cs, from + skip, to)
        return terms.intern(keyBuf, 0, keyBuf.length)
    }

    private fun grow() {
        val cap = where.size * 2
        where = where.copyOf(cap)
        lineArr = lineArr.copyOf(cap)
        startArr = startArr.copyOf(cap)
        lenArr = lenArr.copyOf(cap)
        wordsArr = wordsArr.copyOf(cap)
    }

    private fun growTf(need: Int) {
        var cap = tfGen.size
        while (cap < need) cap *= 2
        tfGen = tfGen.copyOf(cap)
        tfCount = tfCount.copyOf(cap)
    }

    companion object {
        /** السقف الافتراضي: ٦٤ ميجا. الرقم بيتغيّر من الشاشة/التست، والسقف مش قاعدة دينية. */
        const val DEFAULT_BUDGET: Long = 64L shl 20
    }
}

/**
 * قاموس الكلمات: جدول تجزئة بعنونة مفتوحة على ٦٤ بت هاش، والكلمة محفوظة UTF-8 في مخزن بايت واحد.
 * الحجم ≈ ٣٦ بايت للكلمة المختلفة (١٧ للخانة + ٨ للموضع/الطول + البايتات نفسها).
 */
internal class TermTable {
    private var hashes = LongArray(1 shl 10)
    private var slots = IntArray(1 shl 10)
    private var mask = (1 shl 10) - 1
    private var count = 0
    private var pool = ByteArray(1 shl 12)
    private var poolLen = 0
    private var off = IntArray(1 shl 9)
    private var len = IntArray(1 shl 9)
    private val buf = ByteArray(512)

    fun size(): Int = count

    fun bytes(): Long = hashes.size * 8L + slots.size * 4L + pool.size.toLong() + off.size * 4L + len.size * 4L

    /** البحث بلا إضافة: `-1` لو الكلمة مش في الفهرس. */
    fun find(term: String): Int {
        val n = encode(term, 0, term.length)
        if (n <= 0) return -1
        val h = hash(n)
        var i = slotOf(h)
        while (true) {
            val s = slots[i]
            if (s == 0) return -1
            val id = s - 1
            if (hashes[i] == h && same(id, n)) return id
            i = (i + 1) and mask
        }
    }

    /** البحث أو الإضافة: بيرجّع معرّف الكلمة، و`-1` لو الكلمة أطول من المخزن المؤقت. */
    fun intern(cs: CharSequence, from: Int, to: Int): Int {
        val n = encode(cs, from, to)
        if (n <= 0) return -1
        val h = hash(n)
        var i = slotOf(h)
        while (true) {
            val s = slots[i]
            if (s == 0) {
                val id = count
                hashes[i] = h
                slots[i] = id + 1
                store(id, n)
                count++
                if (count * 10 >= (mask + 1) * 7) rehash()
                return id
            }
            val id = s - 1
            if (hashes[i] == h && same(id, n)) return id
            i = (i + 1) and mask
        }
    }

    private fun slotOf(h: Long): Int = ((h xor (h ushr 32)) * -0x61c8864680b583ebL).toInt() and mask

    private fun hash(n: Int): Long {
        var h = -0x340d631b7bdddcdbL // FNV-1a 64 offset basis
        for (i in 0 until n) {
            h = h xor (buf[i].toLong() and 0xffL)
            h *= 0x100000001b3L
        }
        return h
    }

    private fun same(id: Int, n: Int): Boolean {
        if (len[id] != n) return false
        val o = off[id]
        for (i in 0 until n) if (pool[o + i] != buf[i]) return false
        return true
    }

    private fun store(id: Int, n: Int) {
        if (id == off.size) {
            val cap = off.size * 2
            off = off.copyOf(cap); len = len.copyOf(cap)
        }
        if (poolLen + n > pool.size) {
            var cap = pool.size
            while (poolLen + n > cap) cap *= 2
            pool = pool.copyOf(cap)
        }
        System.arraycopy(buf, 0, pool, poolLen, n)
        off[id] = poolLen; len[id] = n; poolLen += n
    }

    private fun rehash() {
        val cap = (mask + 1) * 2
        val nh = LongArray(cap); val ns = IntArray(cap)
        val nm = cap - 1
        for (i in hashes.indices) {
            val s = slots[i]
            if (s == 0) continue
            var j = ((hashes[i] xor (hashes[i] ushr 32)) * -0x61c8864680b583ebL).toInt() and nm
            while (ns[j] != 0) j = (j + 1) and nm
            nh[j] = hashes[i]; ns[j] = s
        }
        hashes = nh; slots = ns; mask = nm
    }

    /** ترميز UTF-8 لكلمة من [cs] بين [from] و[to] في [buf]. بيرجّع عدد البايتات، أو `-1` لو أطول من المخزن. */
    private fun encode(cs: CharSequence, from: Int, to: Int): Int {
        var n = 0
        var i = from
        while (i < to) {
            val c = cs[i]
            var cp = c.code
            i++
            if (cp in 0xD800..0xDBFF && i < to) {
                val lo = cs[i].code
                if (lo in 0xDC00..0xDFFF) { cp = 0x10000 + ((cp - 0xD800) shl 10) + (lo - 0xDC00); i++ }
            }
            when {
                cp < 0x80 -> { if (n + 1 > buf.size) return -1; buf[n++] = cp.toByte() }
                cp < 0x800 -> {
                    if (n + 2 > buf.size) return -1
                    buf[n++] = (0xC0 or (cp shr 6)).toByte(); buf[n++] = (0x80 or (cp and 0x3F)).toByte()
                }
                cp < 0x10000 -> {
                    if (n + 3 > buf.size) return -1
                    buf[n++] = (0xE0 or (cp shr 12)).toByte()
                    buf[n++] = (0x80 or ((cp shr 6) and 0x3F)).toByte()
                    buf[n++] = (0x80 or (cp and 0x3F)).toByte()
                }
                else -> {
                    if (n + 4 > buf.size) return -1
                    buf[n++] = (0xF0 or (cp shr 18)).toByte()
                    buf[n++] = (0x80 or ((cp shr 12) and 0x3F)).toByte()
                    buf[n++] = (0x80 or ((cp shr 6) and 0x3F)).toByte()
                    buf[n++] = (0x80 or (cp and 0x3F)).toByte()
                }
            }
        }
        return n
    }
}

/** إشارات الكلمة: مصفوفة واحدة لكل كلمة بتكبر بالضعف، والإشارة `docId << 8 | tf` (٤ بايت للفقرة). */
internal class Postings {
    private var lists = arrayOfNulls<IntArray>(1 shl 12)
    private var sizes = IntArray(1 shl 12)
    private var total = 0L

    fun count(): Long = total

    fun size(term: Int): Int = if (term < 0 || term >= sizes.size) 0 else sizes[term]

    fun list(term: Int): IntArray? = if (term < 0 || term >= lists.size) null else lists[term]

    fun add(term: Int, packed: Int) {
        if (term >= lists.size) {
            var cap = lists.size
            while (term >= cap) cap *= 2
            lists = lists.copyOf(cap); sizes = sizes.copyOf(cap)
        }
        var a = lists[term]
        val s = sizes[term]
        if (a == null) { a = IntArray(2); lists[term] = a } else if (s == a.size) { a = a.copyOf(s * 2); lists[term] = a }
        a[s] = packed
        sizes[term] = s + 1
        total++
    }

    fun bytes(): Long {
        var b = lists.size * 4L + sizes.size * 4L
        for (i in lists.indices) {
            val a = lists[i] ?: continue
            b += 16L + a.size * 4L
        }
        return b
    }
}
