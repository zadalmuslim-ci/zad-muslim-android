package com.zadmuslim.app2

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * قياس فتح كتاب **بالحزمة وبدونها** على نفس الجهاز ونفس الملفات.
 *
 * ليه: قرار «نشيل zad_corpus.pack من الـAPK (−١١٨ ميجا)» بيتوقّف على فرق زمن الفتح.
 * `Books.volumeBytes` (Books.kt:189) بيجرّب القارئات الأول (`corpusReader` آخر واحد) وبعدين
 * `assetBytesLoader` = الشجرة. فالفرق المقيس هنا هو بالظبط تكلفة فقدان `corpusReader`.
 *
 * الطريقة: نفس الـAPK (لازم `-Pzad.embedCorpus=YES` عشان الحزمة تبقى موجودة)، ونفس الـ٥ كتب،
 * والفرق الوحيد هو `BookPack.corpusReader` (موجود/`null`). كل قراءة بتتقاس ٥ مرات والوسيط هو الرقم.
 *
 * المخرج: سطر لكل كتاب
 *   CORPUS_TIMING <file> bytes=<n> pack_ms=<n> asset_ms=<n> delta_ms=<n>
 * وسطر ملخّص: CORPUS_TIMING SUMMARY max_delta_ms=<n>
 *
 * القاعدة: تحت ١٠٠ مللي ⇒ الحزمة تتشال. فوقها ⇒ تفضل. (قرار main 2026-12-13.)
 */
@RunWith(AndroidJUnit4::class)
class CorpusOpenTimingTest {

    private fun median(v: LongArray): Long = v.sorted()[v.size / 2]

    @Test
    fun packVsAssetOpenTiming() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch(MainActivity::class.java).use {
            if (BookPack.assetBytesLoader == null) {
                println("CORPUS_TIMING SKIP: assetBytesLoader is null (MainActivity did not initialise it) — nothing measured")
                return
            }
            val opened = Packs.openCorpus(ctx)
            val packReader = BookPack.corpusReader
            if (!opened || packReader == null) {
                println("CORPUS_TIMING SKIP: no corpus pack in this build (openCorpus=$opened) — measure needs -Pzad.embedCorpus=YES")
                return
            }
            val vols = Integrity.VOL_FILES.entries
                .filter { it.key.startsWith("vol/data/oi_lz/") && !it.key.contains("_idx") }
                .sortedBy { it.value.second }
            if (vols.size < 5) {
                println("CORPUS_TIMING SKIP: only ${vols.size} volumes listed in Integrity.VOL_FILES")
                return
            }
            val picks = listOf(0, vols.size / 4, vols.size / 2, (vols.size * 3) / 4, vols.size - 1)
                .distinct().map { vols[it] }
            println("CORPUS_TIMING volumes=${vols.size} picks=${picks.size}")

            var maxDelta = 0L
            for (e in picks) {
                val path = e.key.removePrefix("vol/")
                val size = e.value.second

                BookPack.corpusReader = packReader
                val viaPack = BookPack.volumeBytes(path)
                BookPack.corpusReader = null
                val viaAsset = BookPack.volumeBytes(path)
                assertTrue("pack path returned null for $path", viaPack != null)
                assertTrue("asset path returned null for $path", viaAsset != null)
                assertTrue("pack and asset bytes differ for $path", viaPack!!.contentEquals(viaAsset!!))

                val n = 5
                val tp = LongArray(n)
                val ta = LongArray(n)
                for (i in 0 until n) {
                    BookPack.corpusReader = packReader
                    var t0 = System.nanoTime()
                    BookPack.volumeBytes(path)
                    tp[i] = (System.nanoTime() - t0) / 1_000_000
                    BookPack.corpusReader = null
                    t0 = System.nanoTime()
                    BookPack.volumeBytes(path)
                    ta[i] = (System.nanoTime() - t0) / 1_000_000
                }
                BookPack.corpusReader = packReader
                val mp = median(tp)
                val ma = median(ta)
                if (ma - mp > maxDelta) maxDelta = ma - mp
                println(
                    "CORPUS_TIMING ${e.key.substringAfterLast('/')} bytes=$size " +
                        "pack_ms=$mp asset_ms=$ma delta_ms=${ma - mp}"
                )
            }
            println("CORPUS_TIMING SUMMARY max_delta_ms=$maxDelta threshold_ms=100 " +
                "verdict=" + if (maxDelta < 100) "pack_can_go" else "keep_pack")
        }
    }
}
