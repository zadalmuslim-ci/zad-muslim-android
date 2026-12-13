/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Items ١١٧ (ويكي بيانات · CC0-1.0) and ١١٨ (ويكيبيديا · CC BY-SA 4.0): the shipped files read through the pack. JVM, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SourcesTest {
    private fun withPacks(block: () -> Unit) {
        val f = CorpusPath.pack(); org.junit.Assert.assertTrue("input missing: ${f.path}", f.isFile)
        val r = zpk.ZpkReader.open(f)
        CorpusPath.manifest().takeIf { it.isFile }?.let { r.setManifest(zpk.ZpkReader.parseManifest(it.readText(Charsets.US_ASCII))) }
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

    /** data/wd117.js declares "n":139 (82 أعلام · 46 أماكن · 11 تصنيفات). */
    @Test fun wd117HasAllEntries() = withPacks {
        val es = Wd117.entries()
        val groups = es.map { it.group }.filter { it.isNotBlank() }.toSet()
        println("WD117 entries=" + es.size + " groups=" + groups.size + " blanks=" + es.count { it.name.isBlank() })
        assertEquals(139, es.size)
        assertEquals(0, es.count { it.name.isBlank() })
        assertTrue(es.count { it.desc.isNotBlank() } >= 130)
    }

    /** data/wiki118.js holds 67 articles. */
    @Test fun wiki118HasAllArticles() = withPacks {
        val asr = Wiki118.articles()
        println("WIKI118 articles=" + asr.size + " bodies=" + asr.count { it.body.isNotBlank() } + " firstLen=" + (asr.firstOrNull()?.body?.length ?: 0))
        assertEquals(67, asr.size)
        assertEquals(67, asr.count { it.body.isNotBlank() })
        assertTrue(asr.count { it.source.startsWith("https://ar.wikipedia.org") } >= 60)
    }

    /** data/wikt120.js declares meta.kept=136 and meta.defs=396. */
    @Test fun wikt120HasAllWordsAndDefinitions() = withPacks {
        val ws = Wikt120.words()
        val defs = ws.sumOf { it.defs.size }
        println("WIKT120 words=" + ws.size + " defs=" + defs + " emptyWords=" + ws.count { it.defs.isEmpty() })
        assertEquals(136, ws.size)
        assertEquals(396, defs)
        assertEquals(0, ws.count { it.word.isBlank() })
    }

    /** Canary: an unknown entry must not come back, otherwise the lists are not keyed by their data. */
    @Test fun unknownLookupsAreEmpty() = withPacks {
        assertEquals(0, Wd117.entries().count { it.name == "زققزققزقق" })
        assertEquals(0, Wiki118.articles().count { it.title == "زققزققزقق" })
    }
}
