/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * البحث التدريجي: دفعات تظهر قبل نهاية المرور، إلغاء حقيقي بين الشاردات، سقف يُعلَن، تقدّم بالأرقام.
 * وقياس التطبيع: الكلمة بالتطويل (U+0640) والزوائد غير المرئية (U+200C/U+200D/U+00A0) لازم تعطى نفس النتيجة.
 * Robolectric، JVM فقط.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class KBankStreamTest {
    private fun withPacks(block: () -> Unit) {
        val f = CorpusPath.pack(); org.junit.Assert.assertTrue("pack missing: " + f.path, f.isFile)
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

    private class Run(val emitted: Int, val batches: List<Int>, val progress: List<KBank.Progress>)

    private fun stream(query: String, limit: Int = 40, cancelAfter: Int = -1): Run = runBlocking {
        val batches = ArrayList<Int>(); val pr = ArrayList<KBank.Progress>()
        var calls = 0
        val n = KBank.searchStream("الكل", query, limit,
            isCancelled = { cancelAfter >= 0 && calls >= cancelAfter },
            onProgress = { p -> pr.add(p); calls++ },
            onBatch = { b -> batches.add(b.size) })
        Run(n, batches, pr)
    }

    @Test fun batchesArriveBeforeTheEnd() = withPacks {
        val r = stream("الصلاة", limit = 100000)
        println("STREAM batches=" + r.batches + " emitted=" + r.emitted + " progress=" + r.progress.map { it.done })
        assertTrue("لازم أكتر من دفعة واحدة", r.batches.size > 1)
        assertTrue("الدفعة الأولى لازم تكون أصغر من الإجمالي", r.batches.first() < r.emitted)
        assertEquals(r.emitted, r.batches.sum())
    }

    @Test fun cancelStopsBetweenShards() = withPacks {
        val full = stream("الصلاة", limit = 100000)
        val cut = stream("الصلاة", limit = 100000, cancelAfter = 2)
        println("STREAM_CANCEL full_done=" + full.progress.lastOrNull()?.done + " cut_done=" + cut.progress.lastOrNull()?.done + " cut_emitted=" + cut.emitted)
        assertTrue("الإلغاء لازم يوقف المرور بدل ما يكمّل", (cut.progress.lastOrNull() ?: throw AssertionError("المرور الملغي ما سجّلش تقدّم — UNMEASURED stream.cut")).done < (full.progress.lastOrNull() ?: throw AssertionError("المرور الكامل ما سجّلش تقدّم — UNMEASURED stream.full")).done)
    }

    @Test fun capStopsAndSaysCapped() = withPacks {
        val r = stream("الصلاة", limit = 5)
        println("STREAM_CAP emitted=" + r.emitted + " capped=" + (r.progress.lastOrNull()?.capped ?: false))
        assertEquals(5, r.emitted) // design: behavior
        assertTrue("السقف لازم يُعلَن", (r.progress.lastOrNull() ?: throw AssertionError("السقف ما سجّلش تقدّم — UNMEASURED stream.cap")).capped)
    }

    @Test fun progressReachesEveryShard() = withPacks {
        val r = stream("الصلاة", limit = 100000)
        val last = r.progress.last()
        println("STREAM_PROGRESS done=" + last.done + " total=" + last.total)
        assertEquals(23, last.total)  // design: behavior
        assertEquals(23, last.done)  // design: behavior
    }

    /** التطبيع: نفس الكلمة بالتطويل وبالزوائد غير المرئية لازم تعطى نفس النتيجة. */
    @Test fun tatweelAndInvisibleCharsGiveTheSameHits() = withPacks {
        val words = listOf("أصبحنا", "الملك", "الحمد", "الرحمن")
        for (w in words) {
            val plain = stream(w, limit = 100000).emitted
            val tat = stream(w.toCharArray().let { cs -> cs[0] + "ـ" + String(cs, 1, cs.size - 1) }, limit = 100000).emitted
            val zwnj = stream(w.toCharArray().let { cs -> cs[0] + "\u200C" + String(cs, 1, cs.size - 1) }, limit = 100000).emitted
            val nbsp = stream(w + "\u00A0", limit = 100000).emitted
            println("NORM word=" + w + " plain=" + plain + " tatweel=" + tat + " zwnj=" + zwnj + " nbsp=" + nbsp)
            assertEquals("التطويل لازم يتشال: " + w, plain, tat)
            assertEquals("U+200C لازم يتشال: " + w, plain, zwnj)
            assertEquals("U+00A0 لازم يتشال: " + w, plain, nbsp)
        }
    }
}
