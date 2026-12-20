/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile

/**
 * فهرس بحث أوفلاين للكوربس، بصيغة قرص مضغوطة وذاكرة محدودة.
 *
 * **ليه مش فهرس جوه الـAPK:** مقيس على ٣٠ كتاب حقيقي (١٢٫٨٧ مليون حرف) إن فهرس BM25 ≈ ٠٫٣ بايت لكل حرف نص
 * (٣٫٩ م.ب مقابل ١٢٫٨٧م حرف). على كوربس ١٤٥–٥٦٠ مليون حرف ده ٤٤–١٧٠ م.ب، والـAPK عنده ٤٨٫٨ م.ب فاضي
 * تحت السقف ١٠٠ م.ب. فالفهرس **بيتبنى على الجهاز مرة واحدة** في `filesDir`، والـAPK ما بيكبرش ولا بايت.
 *
 * **ذاكرة البناء محدودة مهما كبر الكوربس:** كل قسم بيتحلّ لتكرارات (مصطلح → عدد)، وكل تكرار بيتكتب في دلو
 * بالهاش. بعدين كل دلو بيتفرز لوحده، وبعدها دمج هرمي (٣٢ ملف في المرة) بيطلّع المصطلحات مرتّبة مرة واحدة.
 * مفيش لحظة بيتحمّل فيها الكوربس ولا الفهرس كله في الذاكرة.
 *
 * **ذاكرة البحث:** جدول متفرق من القاموس (كل [sparseStep] مصطلح ≈ ١–٢ م.ب) + مصفوفة أطوال الأقسام
 * (٤ بايت للقسم) + بلوك واحد لكل مصطلح مستعلَم. النص نفسه مش في الفهرس — بيتقرأ من الباك عند العرض.
 */

/** قسم واحد قابل للبحث: عنوانه + كتابه + ترتيبه جوه الكتاب + نصه (النص بيتحلّل وقت البناء وبس). */
class DocText(
    val bookKey: String,
    val bookName: String,
    val ordinal: Int,
    val title: String,
    val text: String
) {
    /** طول القسم بالحروف — أساس BM25. */
    val chars: Int get() = title.length + text.length
}

/** أرقام البناء — للقياس والتقرير. */
class BuildStats(
    val docs: Int,
    val terms: Int,
    val pairs: Long,
    val tokens: Long,
    val bytes: Long,
    val buildMs: Long,
    val buckets: Int,
    val mergeRounds: Int,
    val peakBucketRecords: Int
)

private object Vint {
    fun w(out: DataOutputStream, v: Int) {
        var x = v
        while (x and 0x7f.inv() != 0) { out.write((x and 0x7f) or 0x80); x = x ushr 7 }
        out.write(x)
    }

    fun wl(out: DataOutputStream, v: Long) {
        var x = v
        while (x and 0x7fL.inv() != 0L) { out.write(((x and 0x7f) or 0x80).toInt()); x = x ushr 7 }
        out.write(x.toInt())
    }

    fun ws(out: DataOutputStream, s: String) {
        val b = s.toByteArray(Charsets.UTF_8)
        w(out, b.size); out.write(b)
    }
}

/** قارئ تدفّق ثنائي بسيط (فارنت + سلاسل). */
private class BinIn(f: File) {
    private val ins = DataInputStream(BufferedInputStream(FileInputStream(f), 1 shl 16))

    fun int(): Int {
        var shift = 0; var r = 0
        while (true) {
            val b = ins.read()
            if (b < 0) return -1
            r = r or ((b and 0x7f) shl shift)
            if (b and 0x80 == 0) return r
            shift += 7
            if (shift > 28) return r
        }
    }

    fun str(): String? {
        val n = int()
        if (n < 0) return null
        val b = ByteArray(n)
        ins.readFully(b)
        return String(b, Charsets.UTF_8)
    }

    fun close() = ins.close()
}

/** سجل خام: مصطلح + قسم + تكراره في القسم. */
private class Rec(val term: String, val doc: Int, val tf: Int)

private val REC_CMP = Comparator<Rec> { a, b ->
    val c = a.term.compareTo(b.term)
    if (c != 0) c else a.doc.compareTo(b.doc)
}

/** قارئ سجل واحد من ملف مرتّب — بيتستخدم في الدمج. */
private class RecReader(f: File) {
    private val bin = BinIn(f)
    var term: String? = null
    var doc = 0
    var tf = 0

    init { advance() }

    fun advance(): Boolean {
        val t = bin.str()
        if (t == null) { term = null; return false }
        term = t; doc = bin.int(); tf = bin.int()
        return true
    }

    fun close() = bin.close()
}

private fun writeRec(out: DataOutputStream, term: String, doc: Int, tf: Int) {
    Vint.ws(out, term); Vint.w(out, doc); Vint.w(out, tf)
}

/**
 * فهرس مفتوح للقراءة.
 */
class SearchIndex private constructor(
    private val raf: RandomAccessFile,
    val docCount: Int,
    val termCount: Int,
    val avgDocChars: Double,
    private val postOff: Long,
    private val dictOff: Long,
    private val dictEnd: Long,
    private val sparseStep: Int,
    private val sparseTerms: Array<String>,
    private val sparseOffsets: LongArray,
    private val docSparseOff: Long,
    private val docSparseCount: Int,
    private val bookKeys: Array<String>,
    private val bookNames: Array<String>,
    private val docLens: IntArray,
    private val titles: Array<String>,
    /** عدد أقسام كل كتاب بترتيب [bookKeys] — بيتعدّ وقت الفتح من نفس جدول المستندات. */
    private val bookDocs: IntArray,
    /** رقم كتاب كل مستند — بيتقرا من نفس جدول المستندات وقت الفتح (١٫٢٥ ميجا لـ٣١٣ ألف قسم). */
    private val docBook: IntArray
) {

    /** بيانات قسم: كتابه وترتيبه وعنوانه. */
    class DocMeta(val bookKey: String, val bookName: String, val ordinal: Int, val title: String, val chars: Int)

    /** طول القسم بالحروف — لـBM25. مقروء من مصفوفة في الذاكرة. */
    /** عدد الكتب (مفاتيح الحزم) في الفهرس — للعرض والتقرير. */
    fun bookCount(): Int = bookKeys.size

    /** مفتاح الحزمة لكتاب برقمه في الفهرس — بيستخدمه فحص «كل مفتاح في الفهرس موجود في الحزمة». */
    fun bookKeyAt(i: Int): String = if (i in bookKeys.indices) bookKeys[i] else ""

    fun docChars(docId: Int) = if (docId in 0 until docCount) docLens[docId] else 0

    private val bookIdx: Map<String, Int> by lazy {
        val m = HashMap<String, Int>(bookKeys.size * 2)
        for (i in bookKeys.indices) m[bookKeys[i]] = i
        m
    }

    /**
     * عدد أقسام الكتاب — أساس تطبيع الترتيب بحجم الكتاب.
     *
     * السبب مقيس: على ٤٥ سؤالًا، الكتب العملاقة (`bagh1` ١٧٬٨٥٣ قسمًا · `dalayl1` ١٦٬٥٤٢ · `bidaya1`
     * ٨٬٩٥٥ · `bk16811` ١٢٬٦٧٥) كانت بتاخد مراكز التوب-١٠ لمجرد إن عندها أقسامًا أكتر تطابق كلمة من
     * السؤال. القسمة على ln(الأقسام + 2) رفعت التوب-٣ من ٢٩/٤٥ لـ٣٢/٤٥ والتوب-١٠ من ٣٣ لـ٣٤،
     * والتوب-١ نزل ٢٣←٢٢. الحساب هنا مجاني: العدّاد بيتعبّى وقت الفتح من نفس قراءة جدول المستندات.
     */
    /** اسم الكتاب المخزّن في الفهرس (فاضي لو الفهرس اتبنى بلا أسماء). */
    fun bookName(bookKey: String): String {
        val i = bookIdx[bookKey] ?: return ""
        return if (i in bookNames.indices) bookNames[i] else ""
    }

    /** اسم كتاب المستند برقمه — من مصفوفة في الذاكرة، بلا قراءة ملف. */
    fun bookOfDoc(docId: Int): String {
        if (docId !in 0 until docCount) return ""
        val b = docBook[docId]
        return if (b in bookNames.indices) bookNames[b] else ""
    }

    fun bookSections(bookKey: String): Int {
        val i = bookIdx[bookKey] ?: return 0
        return if (i in bookDocs.indices) bookDocs[i] else 0
    }

    /**
     * عنوان كل قسم، مبني **وقت الفتح** من نفس البايتات اللي `open` بيقراها أصلًا لجدول الأقسام —
     * يعني صفر قراءة زيادة، مجرد ٣٫٥ ميجا ذاكرة.
     *
     * السبب مقيس: حلقة «أقسام عنوانها فيه كل كلمات السؤال» في `BookSearch` بتمرّ على ٨٬٥١٤ قسمًا
     * لسؤال عادي، وكانت بتقرا `docMeta` قراءة عشوائية متزامنة لكل واحد: ١٬٥٨٢ مللي من ٢٬٠٢٨ مللي
     * (٧٨٪ من زمن الاستعلام) مقابل ٩ مرشحين. بعد ما العناوين بقت في الذاكرة: p50 ٧٩ مللي بدل ٢٣٩،
     * وأسوأ سؤال ٤٧٩ بدل ٢٬٥٣٤ — بنفس النتايج بالحرف.
     * عنوان القسم (فاضي لو الفهرس اتبنى بلا عناوين).
     */
    fun titleOf(docId: Int): String = if (docId in titles.indices) titles[docId] else ""

    /** بيانات قسم واحد — من القرص، بمسح ≤٦٤ سجل من أقرب نقطة تحقق. */
    fun docMeta(docId: Int): DocMeta? {
        if (docId < 0 || docId >= docCount) return null
        synchronized(raf) {
            val chunk = docId / DOC_CHECKPOINT
            raf.seek(docSparseOff + chunk * 8L)
            var at = raf.readLong()
            var i = chunk * DOC_CHECKPOINT
            while (i < docId) {
                raf.seek(at)
                raf.readInt(); raf.readInt(); raf.readInt()
                val tl = raf.readInt()
                at = raf.filePointer + tl
                i++
            }
            raf.seek(at)
            val bookId = raf.readInt()
            val ord = raf.readInt()
            val chars = raf.readInt()
            val tl = raf.readInt()
            val tb = ByteArray(tl); raf.readFully(tb)
            val key = bookKeys.getOrElse(bookId) { "" }
            val name = bookNames.getOrElse(bookId) { "" }
            return DocMeta(key, name, ord, String(tb, Charsets.UTF_8), chars)
        }
    }

    private class Entry(val df: Int, val off: Long)

    /** بوستنجز مصطلح: [docId, tf, docId, tf …] أو null لو المصطلح مش في القاموس. */
    fun postings(term: String): IntArray? {
        val e = findTerm(term) ?: return null
        val df = e.df
        if (df <= 0 || df > docCount) return null
        synchronized(raf) {
            raf.seek(postOff + e.off)
            val out = IntArray(df * 2)
            var doc = 0
            for (i in 0 until df) {
                doc += readIntAt()
                out[i * 2] = doc
                out[i * 2 + 1] = readIntAt()
            }
            return out
        }
    }

    /** عدد الأقسام اللي فيها المصطلح (df) — بلا قراءة البوستنجز. */
    fun docFreq(term: String): Int = findTerm(term)?.df ?: 0

    private fun findTerm(term: String): Entry? {
        if (sparseTerms.isEmpty()) return null
        var lo = 0
        var hi = sparseTerms.size - 1
        var best = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (sparseTerms[mid] <= term) { best = mid; lo = mid + 1 } else hi = mid - 1
        }
        if (best < 0) return null
        synchronized(raf) {
            raf.seek(dictOff + sparseOffsets[best])
            var seen = 0
            val end = dictOff + (dictEnd - dictOff)
            while (seen < sparseStep && raf.filePointer < end) {
                val n = rvInt()
                if (n <= 0 || n > 4096) return null
                val b = ByteArray(n); raf.readFully(b)
                val t = String(b, Charsets.UTF_8)
                val df = rvInt()
                val off = rvLong()
                if (t == term) return Entry(df, off)
                if (t > term) return null
                if (df < 0) return null
                seen++
            }
            return null
        }
    }

    private fun rvInt(): Int {
        var shift = 0; var r = 0
        while (true) {
            val b = raf.read()
            if (b < 0) return r
            r = r or ((b and 0x7f) shl shift)
            if (b and 0x80 == 0) return r
            shift += 7
            if (shift > 28) return r
        }
    }

    private fun rvLong(): Long {
        var shift = 0; var r = 0L
        while (true) {
            val b = raf.read()
            if (b < 0) return r
            r = r or ((b and 0x7f).toLong() shl shift)
            if (b and 0x80 == 0) return r
            shift += 7
            if (shift > 63) return r
        }
    }

    private fun readIntAt(): Int {
        var shift = 0; var r = 0
        while (true) {
            val b = raf.read()
            if (b < 0) return r
            r = r or ((b and 0x7f) shl shift)
            if (b and 0x80 == 0) return r
            shift += 7
            if (shift > 28) return r
        }
    }

    fun close() {
        // إغلاق الملف مفيش منه ضرر لو فشل: القارئ بيقفل، والذاكرة بتتحرر مع الـGC.
        try { raf.close() } catch (e: Throwable) { closedError = e.message }
    }

    /** آخر خطأ إغلاق — للتشخيص، مش بيوقف أي حاجة. */
    var closedError: String? = null
        private set

    companion object {
        private const val MAGIC = 0x5A534931 // "ZSI1"
        private const val DOC_CHECKPOINT = 64

        /**
         * يبني الفهرس من أقسام الكوربس ويكتبه في [out].
         *
         * @param buckets عدد الدلاء؛ الذاكرة القصوى ≈ (عدد التكرارات ÷ buckets) سجل. الافتراضي ١٢٨.
         */
        fun build(docs: Iterator<DocText>, out: File, tmp: File, buckets: Int = 128, sparseStep: Int = 32, minDf: Int = 1, storeTitle: Boolean = true): BuildStats {
            val t0 = System.currentTimeMillis()
            val nb = maxOf(2, buckets)
            tmp.mkdirs()
            for (i in 0 until nb) File(tmp, "b$i.bin").delete()

            val outs = ArrayList<DataOutputStream>(nb)
            for (i in 0 until nb) outs.add(DataOutputStream(BufferedOutputStream(FileOutputStream(File(tmp, "b$i.bin")), 1 shl 15)))

            val books = LinkedHashMap<String, Int>()
            val names = ArrayList<String>()
            val docsList = ArrayList<DocText>()
            var pairs = 0L
            var tokens = 0L
            val tf = HashMap<String, Int>(128)
            val perBucket = IntArray(nb)

            try {
                for (d in docs) {
                    val docId = docsList.size
                    docsList.add(d)
                    val bid = books.getOrPut(d.bookKey) { names.size.also { names.add(d.bookName) } }
                    if (bid < 0) continue
                    val raw = d.title + " " + d.title + " " + d.text
                    val norm = SearchNorm.norm(raw)
                    tf.clear()
                    var i = 0
                    val n = norm.length
                    while (i < n) {
                        while (i < n && norm[i] == ' ') i++
                        var j = i
                        while (j < n && norm[j] != ' ') j++
                        if (j > i) {
                            val w = norm.substring(i, j)
                            tf[w] = (tf[w] ?: 0) + 1
                            tokens++
                        }
                        i = j
                    }
                    // الشكل التاني لكلمات الألف الخنجرية — مرة واحدة لكل كلمة في القسم
                    for (rw in raw.split(' ', '\t', '\n', '\r')) {
                        for (v in SearchNorm.daggerForms(rw)) if (!tf.containsKey(v)) { tf[v] = 1; tokens++ }
                    }
                    for ((w, c) in tf) {
                        val b = (w.hashCode() and 0x7fffffff) % nb
                        perBucket[b]++
                        writeRec(outs[b], w, docId, c)
                        pairs++
                    }
                }
            } finally {
                for (o in outs) o.close()
            }

            // ٢) فرز كل دلو على حدة
            var peak = 0
            var round = 0
            val sorted = ArrayList<File>(nb)
            for (i in 0 until nb) {
                val f = File(tmp, "b$i.bin")
                if (f.length() == 0L) { f.delete(); continue }
                val recs = ArrayList<Rec>(perBucket[i])
                val bin = BinIn(f)
                try {
                    while (true) {
                        val t = bin.str() ?: break
                        recs.add(Rec(t, bin.int(), bin.int()))
                    }
                } finally {
                    bin.close()
                }
                peak = maxOf(peak, recs.size)
                recs.sortWith(REC_CMP)
                val sf = File(tmp, "s$i.bin")
                val o = DataOutputStream(BufferedOutputStream(FileOutputStream(sf), 1 shl 16))
                try {
                    for (r in recs) writeRec(o, r.term, r.doc, r.tf)
                } finally {
                    o.close()
                }
                f.delete()
                sorted.add(sf)
            }

            // ٣) دمج هرمي: ٣٢ ملف في المرة
            var cur = sorted
            while (cur.size > 1) {
                round++
                val next = ArrayList<File>()
                var i = 0
                while (i < cur.size) {
                    val group = cur.subList(i, minOf(i + 32, cur.size))
                    if (group.size == 1) { next.add(group[0]) } else next.add(mergeGroup(group, File(tmp, "m${round}_$i.bin")))
                    i += 32
                }
                cur = next
            }

            // ٤) كتابة البوستنجز والقاموس
            val postTmp = File(tmp, "post.bin")
            val dictTmp = File(tmp, "dict.bin")
            val po = DataOutputStream(BufferedOutputStream(FileOutputStream(postTmp), 1 shl 16))
            val dobj = DataOutputStream(BufferedOutputStream(FileOutputStream(dictTmp), 1 shl 16))
            var termCount = 0
            val spTerms = ArrayList<String>(4096)
            val spOffs = ArrayList<Long>(4096)
            try {
                if (cur.isNotEmpty()) {
                    val rr = RecReader(cur[0])
                    try {
                        var curTerm: String? = null
                        var df = 0
                        var last = 0
                        val buf = java.io.ByteArrayOutputStream()
                        val bo = DataOutputStream(buf)
                        while (true) {
                            val t = rr.term
                            if (t == null) break
                            if (curTerm == null) { curTerm = t; df = 0; last = 0; buf.reset() }
                            if (t != curTerm) {
                                bo.flush()
                                val ct = curTerm
                                if (ct != null && df >= minDf) {
                                    if (termCount % sparseStep == 0) { spTerms.add(ct); spOffs.add(dobj.size().toLong()) }
                                    Vint.ws(dobj, ct)
                                    Vint.w(dobj, df)
                                    Vint.wl(dobj, po.size().toLong())
                                    po.write(buf.toByteArray())
                                    termCount++
                                }
                                curTerm = t; df = 0; last = 0; buf.reset()
                            }
                            Vint.w(bo, rr.doc - last)
                            Vint.w(bo, rr.tf)
                            last = rr.doc
                            df++
                            if (!rr.advance()) break
                        }
                        if (curTerm != null) {
                            bo.flush()
                            val ctEnd = curTerm
                            if (ctEnd != null && df >= minDf) {
                                if (termCount % sparseStep == 0) { spTerms.add(ctEnd); spOffs.add(dobj.size().toLong()) }
                                Vint.ws(dobj, ctEnd)
                                Vint.w(dobj, df)
                                Vint.wl(dobj, po.size().toLong())
                                po.write(buf.toByteArray())
                                termCount++
                            }
                        }
                    } finally {
                        rr.close()
                    }
                }
            } finally {
                po.close(); dobj.close()
            }
            for (f in cur) f.delete()

            // ٥) تركيب الملف: رأس + جدول كتب + جدول أقسام + بوستنجز + قاموس + جدول متفرق
            out.parentFile?.mkdirs()
            val fo = RandomAccessFile(out, "rw")
            try {
                fo.setLength(0)
                fo.writeInt(MAGIC)
                fo.writeInt(1)
                fo.writeInt(docsList.size)
                fo.writeInt(termCount)
                fo.writeInt(sparseStep)
                // مواضع مؤقتة، بتتكتب في الآخر
                val headPos = fo.filePointer
                repeat(7) { fo.writeLong(0) }
                var chars = 0L
                for (d in docsList) chars += d.chars
                fo.writeDouble(if (docsList.isEmpty()) 1.0 else chars.toDouble() / docsList.size)

                // جدول الكتب
                val bookOff = fo.filePointer
                val bookKeysArr = arrayOfNulls<String>(names.size)
                for ((k, v) in books) bookKeysArr[v] = k
                fo.writeInt(names.size)
                for (i in names.indices) {
                    val kb = (bookKeysArr[i] ?: "").toByteArray(Charsets.UTF_8)
                    val nb2 = names[i].toByteArray(Charsets.UTF_8)
                    fo.writeInt(kb.size); fo.write(kb)
                    fo.writeInt(nb2.size); fo.write(nb2)
                }

                // جدول الأقسام + نقاط تحقق كل ٦٤ قسم
                val docOff = fo.filePointer
                val cps = ArrayList<Long>()
                fo.writeInt(docsList.size)
                for ((i, d) in docsList.withIndex()) {
                    if (i % DOC_CHECKPOINT == 0) cps.add(fo.filePointer)
                    fo.writeInt(books[d.bookKey] ?: 0)
                    fo.writeInt(d.ordinal)
                    fo.writeInt(d.chars)
                    // storeTitle=false: العنوان بيتقرأ من الباك وقت العرض، مش متخزّن في الفهرس.
                    val tb = if (storeTitle) d.title.toByteArray(Charsets.UTF_8) else ByteArray(0)
                    fo.writeInt(tb.size); fo.write(tb)
                }
                val postOff = fo.filePointer
                fo.write(postTmp.readBytes())
                val dictOff = fo.filePointer
                fo.write(dictTmp.readBytes())

                // جدول متفرق: كل sparseStep مصطلح — (مصطلح، موضع سجله في القاموس)
                val sparseOff = fo.filePointer
                for (i in spTerms.indices) {
                    val tb = spTerms[i].toByteArray(Charsets.UTF_8)
                    fo.writeInt(tb.size); fo.write(tb); fo.writeLong(spOffs[i])
                }
                val docSparseOff = fo.filePointer
                for (cp in cps) fo.writeLong(cp)

                fo.seek(headPos)
                fo.writeLong(bookOff)
                fo.writeLong(docOff)
                fo.writeLong(dictOff)
                fo.writeLong(postOff)
                fo.writeLong(sparseOff)
                fo.writeLong(docSparseOff)
                fo.writeLong(cps.size.toLong())
            } finally {
                fo.close()
            }

            postTmp.delete(); dictTmp.delete()
            return BuildStats(docsList.size, termCount, pairs, tokens, out.length(), System.currentTimeMillis() - t0, nb, round, peak)
        }

        private fun mergeGroup(group: List<File>, out: File): File {
            val readers = ArrayList<RecReader>(group.size)
            for (g in group) readers.add(RecReader(g))
            val o = DataOutputStream(BufferedOutputStream(FileOutputStream(out), 1 shl 16))
            try {
                val heap = java.util.PriorityQueue<RecReader>(group.size) { a, b ->
                    val c = (a.term ?: "").compareTo(b.term ?: "")
                    if (c != 0) c else a.doc.compareTo(b.doc)
                }
                for (r in readers) if (r.term != null) heap.add(r)
                while (heap.isNotEmpty()) {
                    val r = heap.poll()
                    val term = r.term
                    if (term != null) writeRec(o, term, r.doc, r.tf)
                    if (r.advance()) heap.add(r)
                }
            } finally {
                o.close()
                for (r in readers) { r.close(); r.let { } }
            }
            for (g in group) g.delete()
            return out
        }

        fun open(f: File, sparseStep: Int = 32): SearchIndex {
            val raf = RandomAccessFile(f, "r")
            try {
                val magic = raf.readInt()
                require(magic == MAGIC) { "مش فهرس زاد: $magic" }
                val version = raf.readInt()
                require(version == 1) { "نسخة فهرس مش معروفة: $version" }
                val docCount = raf.readInt()
                val termCount = raf.readInt()
                raf.readInt() // sparseStep المخزّن
                val bookOff = raf.readLong()
                val docOff = raf.readLong()
                val dictOff = raf.readLong()
                val postOff = raf.readLong()
                val sparseOff = raf.readLong()
                val docSparseOff = raf.readLong()
                val docSparseCount = raf.readLong().toInt()
                val avg = raf.readDouble()

                raf.seek(bookOff)
                val bookCount = raf.readInt()
                val names = Array(bookCount) { "" }
                val keys = Array(bookCount) { "" }
                for (i in 0 until bookCount) {
                    val kl = raf.readInt(); val kb = ByteArray(kl); raf.readFully(kb)
                    val nl = raf.readInt(); val nb = ByteArray(nl); raf.readFully(nb)
                    keys[i] = String(kb, Charsets.UTF_8)
                    names[i] = String(nb, Charsets.UTF_8)
                }
                // جدول المستندات بيتقرا دفعة واحدة في الذاكرة بدل ٤ قراءات لكل مستند:
                // ٣٠٤٬٥٩٩ مستند × ٤ عمليات على RandomAccessFile كانت بتخلي فتح الفهرس ~١.٥ ثانية.
                val docLen = (dictOff - docOff).toInt()
                val docBuf = ByteArray(docLen)
                raf.seek(docOff)
                raf.readFully(docBuf)
                val bb = java.nio.ByteBuffer.wrap(docBuf)
                bb.int // docCount مرة تانية
                val lens = IntArray(docCount)
                val ttl = arrayOfNulls<String>(docCount)
                val perBook = IntArray(bookCount)
                val docBookArr = IntArray(docCount)
                for (i in 0 until docCount) {
                    val bid = bb.int; bb.int
                    if (bid in 0 until bookCount) perBook[bid]++
                    docBookArr[i] = bid
                    lens[i] = bb.int
                    val tl = bb.int
                    if (tl > 0) {
                        val tb = ByteArray(tl); bb.get(tb)
                        ttl[i] = String(tb, Charsets.UTF_8)
                    } else ttl[i] = ""
                }
                @Suppress("UNCHECKED_CAST")
                val titlesArr = ttl as Array<String>

                raf.seek(sparseOff)
                val st = ArrayList<String>(1024)
                val so = ArrayList<Long>(1024)
                while (raf.filePointer < docSparseOff) {
                    val n = raf.readInt()
                    if (n < 0) break
                    val b = ByteArray(n); raf.readFully(b)
                    st.add(String(b, Charsets.UTF_8))
                    so.add(raf.readLong())
                }
                return SearchIndex(
                    raf, docCount, termCount, avg, postOff, dictOff, sparseOff, sparseStep,
                    st.toTypedArray(), so.toLongArray(), docSparseOff, docSparseCount, keys, names, lens, titlesArr, perBook, docBookArr
                )
            } catch (e: Throwable) {
                runCatching { raf.close() }
                throw e
            }
        }
    }
}
