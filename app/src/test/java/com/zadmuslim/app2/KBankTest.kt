/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** بحث متزامن للاختبار فقط: runBlocking ممنوع في كود التطبيق (DesignRulesTest)، فمكانه هنا. */
internal fun kbSearch(group: String, query: String, limit: Int = 40): List<KBank.Hit> = kotlinx.coroutines.runBlocking {
    val out = ArrayList<KBank.Hit>()
    KBank.searchStream(group, query, limit, onBatch = { out.addAll(it) })
    out
}

/** بنك المعرفة: index + local search over the shipped index (Robolectric, JVM only, not a device). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class KBankTest {
    private fun withPacks(block: () -> Unit) {
        val f = CorpusPath.pack(); org.junit.Assert.assertTrue("input missing: ${f.path}", f.isFile)
        val r = zpk.ZpkReader.open(f)
        val m = CorpusPath.manifest(); if (m.also { org.junit.Assert.assertTrue("input missing: ${it.path}", it.isFile) }.isFile) r.setManifest(zpk.ZpkReader.parseManifest(m.readText(Charsets.US_ASCII)))
        // 2026-12-13: gap252.pack مش بيتشحن في الـAPK. التست بيقيس اللي بيتشحن: موجود → بيتقرا، مش موجود → null
        // وبيتسجّل سطر unmeasured بسبب مكتوب، بدل فشل بيقول «input missing» على حزمة عمرها ما وصلت المنتج.
        val gr = TestPaths.optionalAsset("gap252.pack")?.let { g ->
            zpk.ZpkReader.open(g).also { x ->
                TestPaths.refOrNull("gap252.manifest")?.takeIf { it.isFile }?.let {
                    x.setManifest(zpk.ZpkReader.parseManifest(it.readText(Charsets.US_ASCII)))
                }
            }
        }
        BookPack.reader = r; BookPack.gapReader = gr
        try { block() } finally { BookPack.reader = null; BookPack.gapReader = null; r.close(); gr?.close() }
    }

    @Test fun indexComesFromTheShippedManifest() = withPacks {
        val man = KBank.manifest() ?: throw AssertionError("مانيفست المعرفة مش في الحزمة — UNMEASURED kbank.manifest")
        val counted = man.order.sumOf { man.counts[it] ?: 0 }
        println("KBANK_INDEX shards=${man.order.size} texts=$counted groups=${KBank.groups.size}")
        assertEquals(23, man.order.size)
        assertTrue("every shard has a count", man.order.all { (man.counts[it] ?: 0) > 0 })
        assertTrue(counted > 50000)
    }

    @Test fun searchReturnsLocalPassages() = withPacks {
        val hits = kbSearch("القرآن والتفسير", "الصلاة", 10)
        println("KBANK_HITS=${hits.size} first=${hits.firstOrNull()?.label} snippet=${hits.firstOrNull()?.text?.take(40)}")
        assertTrue(hits.isNotEmpty())
        assertTrue(hits.all { it.text.isNotBlank() && it.label.isNotBlank() })
    }

    /** Canary: a query that cannot be in the corpus must return nothing, otherwise the search is not filtering. */
    @Test fun nonsenseQueryReturnsNothing() = withPacks {
        assertEquals(emptyList<KBank.Hit>(), kbSearch("القرآن والتفسير", "زققزققزقق", 10))
    }
}
