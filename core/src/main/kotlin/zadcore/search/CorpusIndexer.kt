/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore.search

import java.io.Reader

/**
 * بناء الفهرس من نص وهو بيتقرأ (Reader)، من غير ما الكتاب كله يتجمّع في الرام.
 *
 * ده **نقطة القياس** اللي المستخدم بيشغّلها على الحزمة الحقيقية: [measure] بتاخد [Reader] وبترجّع
 * [Stats] — عدد الفقرات، عدد الكلمات، عدد الكلمات المختلفة، عدد الإشارات، حجم الفهرس بالبايت،
 * والزمن. ومنها [Stats.bytesPer100kWords]: الرقم اللي بيتقال لكل ١٠٠ ألف كلمة.
 *
 * القراءة سطر سطر: المخزن بيحمل سطر واحد بس (وبيتقطّع لو طويل)، فكتاب ٢٠ ميجا بيتفهرس بمخزن
 * بحجم أطول سطر فيه. السقف [budgetBytes] بيمنع انفجار الذاكرة، والنتيجة بتقول إن الفهرس وقف.
 */
object CorpusIndexer {

    /** إحصاءات بناء الفهرس — كل رقم فيها مقيس من التشغيل نفسه، مش تقدير. */
    class Stats(
        val paragraphs: Int,
        val words: Long,
        val terms: Int,
        val postings: Long,
        val indexBytes: Long,
        val ms: Long,
        val capped: Boolean,
        val chars: Long,
    ) {
        /** حجم الفهرس لكل ١٠٠ ألف كلمة: الرقم اللي بيتقاس بيه توسّع الفهرس على أي كوربس. */
        fun bytesPer100kWords(): Double = if (words <= 0L) 0.0 else indexBytes * 100_000.0 / words

        /** بايت لكل كلمة في النص (تقدير سريع لحجم الفهرس على الكوربس كله). */
        fun bytesPerWord(): Double = if (words <= 0L) 0.0 else indexBytes.toDouble() / words

        fun line(): String = "paragraphs=$paragraphs words=$words terms=$terms postings=$postings " +
            "index_bytes=$indexBytes bytes_per_100k_words=${"%.0f".format(java.util.Locale.US, bytesPer100kWords())} " +
            "ms=$ms capped=$capped chars=$chars"
    }

    /** أقصى حجم للسطر الواحد قبل ما يتقطّع (نفس حد [Paragraphs.MAX_CHUNK]). */
    private const val LINE_CAP = 1 shl 20

    /**
     * بيفهرس نص [reader] كله ويرجّع الإحصاءات. [book] و[volume] أرقام المكان اللي بيتسجل في الفقرات
     * (صفر وواحد لو مش مهمين) — البحث بيرجّعهم مع النتيجة.
     */
    fun measure(
        reader: Reader,
        budgetBytes: Long = IndexBuilder.DEFAULT_BUDGET,
        book: Int = 0,
        volume: Int = 1,
        section: Int = 0,
    ): Stats {
        val t0 = System.nanoTime()
        val builder = IndexBuilder(budgetBytes)
        var chars = 0L
        val line = StringBuilder(256)
        val chunks = ArrayList<Chunk>(16)
        var lineNo = 0
        val buf = CharArray(1 shl 13)
        reader.use { r ->
            while (true) {
                val n = r.read(buf)
                if (n < 0) break
                chars += n
                var i = 0
                while (i < n) {
                    val c = buf[i]
                    if (c == '\n') {
                        indexLine(builder, line, lineNo, book, volume, section, chunks)
                        lineNo++
                        line.setLength(0)
                        i++
                        continue
                    }
                    line.append(c)
                    i++
                    // سطر أطول من الحد بيتفهرس مقطّعًا وهو بيتقرأ، فمفيش سطر بيبلع الرام.
                    if (line.length >= LINE_CAP) {
                        indexLine(builder, line, lineNo, book, volume, section, chunks)
                        line.setLength(0)
                    }
                }
                if (builder.capped) break
            }
            if (!builder.capped && line.isNotEmpty()) {
                indexLine(builder, line, lineNo, book, volume, section, chunks)
            }
        }
        val index = builder.build()
        val ms = (System.nanoTime() - t0) / 1_000_000
        return Stats(
            paragraphs = index.docCount,
            words = index.totalWords,
            terms = index.termCount(),
            postings = index.postingCount(),
            indexBytes = index.bytes(),
            ms = ms,
            capped = index.capped,
            chars = chars,
        )
    }

    /**
     * يبني فهرسًا كاملًا من [reader] (للاختبارات والأدوات). بيرجّع الفهرس والإحصاءات مع بعض،
     * والنص المعروض بيتقرأ من [text] — الفهرس نفسه ما بيحفظش نص.
     */
    fun build(
        reader: Reader,
        budgetBytes: Long = IndexBuilder.DEFAULT_BUDGET,
        book: Int = 0,
        volume: Int = 1,
        section: Int = 0,
    ): CorpusIndex {
        val builder = IndexBuilder(budgetBytes)
        var lineNo = 0
        val line = StringBuilder(256)
        val chunks = ArrayList<Chunk>(16)
        val buf = CharArray(1 shl 13)
        reader.use { r ->
            while (true) {
                val n = r.read(buf)
                if (n < 0) break
                var i = 0
                while (i < n) {
                    val c = buf[i]
                    if (c == '\n') {
                        indexLine(builder, line, lineNo, book, volume, section, chunks)
                        lineNo++; line.setLength(0); i++
                        continue
                    }
                    line.append(c); i++
                    if (line.length >= LINE_CAP) {
                        indexLine(builder, line, lineNo, book, volume, section, chunks)
                        line.setLength(0)
                    }
                }
                if (builder.capped) break
            }
            if (!builder.capped && line.isNotEmpty()) indexLine(builder, line, lineNo, book, volume, section, chunks)
        }
        return builder.build()
    }

    /** بيفهرس سطر واحد: بيقطّعه [Chunk]ات ويضيف كل مقطع مطبَّع. */
    private fun indexLine(
        builder: IndexBuilder,
        line: StringBuilder,
        lineNo: Int,
        book: Int,
        volume: Int,
        section: Int,
        chunks: ArrayList<Chunk>,
    ) {
        chunks.clear()
        Paragraphs.chunksOfLine(line, lineNo, 0, line.length, Paragraphs.MAX_CHUNK, chunks)
        for (c in chunks) {
            val norm = ArabicNorm.normalize(line, c.start, c.end)
            if (norm.isEmpty()) continue
            if (!builder.add(book, volume, section, c.line, c.start, c.end, norm)) return
        }
    }
}
