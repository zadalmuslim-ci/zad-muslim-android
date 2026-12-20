/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader

/**
 * قياس السرعة والحجم على ١٠ آلاف فقرة اصطناعية.
 *
 * النص المزروع **مش حروف عشوائية**: ١٢٠ ألف شكل كلمة عربية بتوزيع زيبت (زي أي كتاب: كلمات قليلة
 * بتتكرر كتير وذيل طويل نادر)، ونسبة الأشكال للكلمات ≈ ٥٪ — قريبة من الكوربس الحقيقي. الرقم اللي
 * بيتطبع هنا (بايت لكل ١٠٠ ألف كلمة) هو اللي بيتقال للمستخدم، وتقسيمه بيوضّح الذاكرة رايحة فين.
 */
class CorpusIndexMeasureTest {

    private companion object {
        const val PARAGRAPHS = 10_000
        const val TYPES = 120_000
    }

    /** أشكال كلمات عربية (٣-٧ حروف من حروف الهجاء) — كل شكل مختلف، عشان الذيل الطويل يبان. */
    private fun types(seed: Long = 20261211L): List<String> {
        val letters = "ابتثجحخدذرزسشصضطظعغفقكلمنهوي".toCharArray()
        val rnd = java.util.Random(seed)
        val out = ArrayList<String>(TYPES)
        val seen = HashSet<String>(TYPES * 2)
        while (out.size < TYPES) {
            val n = 3 + rnd.nextInt(5)
            val sb = StringBuilder(n)
            for (i in 0 until n) sb.append(letters[rnd.nextInt(letters.size)])
            val s = sb.toString()
            if (seen.add(s)) out.add(s)
        }
        return out
    }

    /** نص بفقرات من ٢٤-٦٣ كلمة، كل كلمة مسحوبة بتوزيع زيبت من [vocab]. */
    private fun synthetic(paragraphs: Int, vocab: List<String>, seed: Long = 20261211L): String {
        val cdf = DoubleArray(vocab.size)
        var acc = 0.0
        for (i in vocab.indices) { acc += 1.0 / (i + 1); cdf[i] = acc }
        val total = acc
        val rnd = java.util.Random(seed)
        val sb = StringBuilder(paragraphs * 160)
        for (i in 0 until paragraphs) {
            val n = 24 + rnd.nextInt(40)
            for (j in 0 until n) {
                if (j > 0) sb.append(' ')
                val u = rnd.nextDouble() * total
                var lo = 0
                var hi = vocab.size - 1
                while (lo < hi) {
                    val mid = (lo + hi) / 2
                    if (cdf[mid] < u) lo = mid + 1 else hi = mid
                }
                sb.append(vocab[lo])
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    @Test fun tenThousandParagraphsAreMeasured() {
        val text = synthetic(PARAGRAPHS, types())
        val t0 = System.nanoTime()
        val stats = CorpusIndexer.measure(StringReader(text))
        val wall = (System.nanoTime() - t0) / 1_000_000
        val index = CorpusIndexer.build(StringReader(text))
        println("INDEX_MEASURE " + stats.line() + " wall_ms=$wall")
        println(
            "INDEX_BREAKDOWN dict_bytes=" + index.dictBytes() + " postings_bytes=" + index.postingBytes() +
                " docs_bytes=" + index.docTableBytes() + " docs=" + index.docCount +
                " bytes_per_word=" + "%.2f".format(java.util.Locale.US, index.bytes().toDouble() / index.totalWords)
        )

        assertEquals("كل فقرة لازم تتفهرس", PARAGRAPHS, stats.paragraphs)
        assertTrue("عدد الكلمات معقول", stats.words > 200_000L)
        assertTrue("مفيش سقف اتلمس", !stats.capped)
        assertTrue("الفهرس بيسيب أشكال كلمات كتير", stats.terms > 20_000)
        // حد واسع بيحرس الانفجار، مش الرقم نفسه: الرقم المقيس أقل من ٢٠ بايت للكلمة.
        assertTrue("حجم الفهرس لكل كلمة = " + stats.bytesPerWord(), stats.bytesPerWord() < 20.0)
        assertTrue("البناء بطيء بشكل غير معقول: " + stats.ms + "ms", stats.ms < 60_000)
        assertTrue(stats.bytesPer100kWords() > 0.0)
    }

    @Test fun searchOnTenThousandParagraphsIsFast() {
        val text = synthetic(PARAGRAPHS, types())
        val lines = text.split("\n").toMutableList()
        val target = 4242
        lines[target] = lines[target] + " زرافة"
        val index = IndexBuilder().let { b ->
            lines.forEachIndexed { i, l -> b.add(0, 1, 0, i, 0, l.length, ArabicNorm.normalize(l)) }
            b.build()
        }
        val searcher = CorpusSearch(index)
        var worst = 0L
        var hits = 0
        for (i in 0 until 20) {
            val t = System.nanoTime()
            val r = searcher.search("زرافه", 20) { doc -> lines[doc] }
            val ms = (System.nanoTime() - t) / 1_000_000
            if (ms > worst) worst = ms
            hits = r.hits.size
        }
        println("SEARCH_MEASURE paragraphs=${index.docCount} query=zarafa hits=$hits worst_ms=$worst")
        assertEquals(1, hits)
        assertEquals(target, searcher.search("زرافه", 20) { doc -> lines[doc] }.hits[0].doc)
        assertTrue("البحث بطيء: $worst ms", worst < 500)

        // كلمة شائعة (أعلى الترتيب في زيبت) — أسوأ حالة: قايمة إشارات طويلة
        val common = types().first()
        var worstCommon = 0L
        var total = 0
        for (i in 0 until 5) {
            val t = System.nanoTime()
            val r = searcher.search(common, 20) { doc -> lines[doc] }
            val ms = (System.nanoTime() - t) / 1_000_000
            if (ms > worstCommon) worstCommon = ms
            total = r.total
        }
        println("SEARCH_MEASURE_COMMON word=$common hits=$total worst_ms=$worstCommon")
        assertTrue("الكلمة الشائعة مش في الفهرس", total > 0)
        assertTrue("البحث في كلمة شائعة بطيء: $worstCommon ms", worstCommon < 2_000)
    }

    @Test fun indexSizePerWordIsStableAsTheTextGrows() {
        val vocab = types()
        val small = CorpusIndexer.measure(StringReader(synthetic(1_000, vocab, seed = 3L)))
        val big = CorpusIndexer.measure(StringReader(synthetic(10_000, vocab, seed = 3L)))
        val ratio = big.bytesPer100kWords() / small.bytesPer100kWords()
        println(
            "INDEX_SCALE small_paras=${small.paragraphs} small_per100k=${"%.0f".format(small.bytesPer100kWords())} " +
                "big_paras=${big.paragraphs} big_per100k=${"%.0f".format(big.bytesPer100kWords())} ratio=$ratio"
        )
        // الذيل الطويل بيظهر أكتر في النص الكبير، فالحجم لكل كلمة بيزيد شوية — بس مش أُسّيًا.
        assertTrue("النمو مش خطّي تقريبًا: $ratio", ratio in 0.4..4.0)
    }
}
