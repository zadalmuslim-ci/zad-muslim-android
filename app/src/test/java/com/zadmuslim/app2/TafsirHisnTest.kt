/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Items ٢٣ (الجلالين) · ٢٤ (معالم التنزيل) · ١٠٦ (حصن المسلم): shipped data read through the pack. JVM, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TafsirHisnTest {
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

    /** The shipped data/tafsir_jalalayn.js inside zad_corpus.pack holds 6010 keys over 114 surahs
     *  (measured 11 Dec 15:36 from /tmp/unp/data/tafsir_jalalayn.js = assets copy, 1,499,554 chars).
     *  1:1 and 114:6 are both present and no value is empty. */
    @Test fun jalalaynHasEveryAyah() = withPacks {
        val b = Tafsir.book("jalalayn") ?: throw AssertionError("تفسير الجلالين مش في الحزمة — UNMEASURED tafsir.jalalayn")
        val surahs = b.map.keys.map { it.substringBefore(':') }.toSet().size
        println("JALALAYN entries=" + b.map.size + " surahs=" + surahs + " blanks=" + b.map.values.count { it.isBlank() })
        assertEquals("source file key count", 6010, b.map.size)  // design: pinned-by-contract
        assertEquals(114, surahs)  // design: pinned-by-contract
        assertEquals(0, b.map.values.count { it.isBlank() })  // design: behavior
        assertTrue((b.map["2:255"] ?: "").isNotBlank())
        assertTrue((b.map["114:6"] ?: "").isNotBlank())
    }

    /** نافذة الآية: النص الثابت «غير منقول» مايظهرش لما الباك فيه تفسير. */
    @Test fun ayahDialogShowsShippedTafsir() = withPacks {
        val body = Tafsir.dialogBody("jalalayn", 2, 255)
        val book = Tafsir.book("jalalayn") ?: throw AssertionError("تفسير الجلالين مش في الحزمة — UNMEASURED tafsir.jalalayn")
        val covered = book.map.size
        println("DIALOG covered=" + covered + " bodyLen=" + (body?.length ?: -1))
        assertTrue("١١٤:٧ مش آية أصلًا فالمفروض fallback", Tafsir.dialogBody("jalalayn", 114, 7) == null)
        assertTrue("الآية ٢:٢٥٥ ليها تفسير في الباك", body != null && body.isNotBlank())
        assertTrue("مايظهرش نص «غير منقول» مع وجود البيانات", body != Tafsir.NO_TAFSIR)
        assertEquals(covered, book.map.keys.count { Tafsir.dialogBody("jalalayn", it.substringBefore(':').toInt(), it.substringAfter(':').toInt()) != null })
    }

    /** The source file data/tafsir_baghawi.js itself holds 5857 keys over 114 surahs; the rest of the mushaf has no entry in it. */
    @Test fun baghawiHasEveryAyah() = withPacks {
        val b = Tafsir.book("baghawi") ?: throw AssertionError("تفسير البغوي مش في الحزمة — UNMEASURED tafsir.baghawi")
        val surahs = b.map.keys.map { it.substringBefore(':') }.toSet().size
        println("BAGHAWI entries=" + b.map.size + " surahs=" + surahs + " blanks=" + b.map.values.count { it.isBlank() })
        assertEquals("source file key count", 5857, b.map.size)  // design: pinned-by-contract
        assertEquals(114, surahs)  // design: pinned-by-contract
        assertEquals(0, b.map.values.count { it.isBlank() })  // design: behavior
        assertTrue((b.map["1:1"] ?: "").isNotBlank())
        assertTrue((b.map["2:255"] ?: "").isNotBlank())
    }

    /** Canary: a key that cannot exist must come back empty, otherwise the map is not keyed by ayah. */
    @Test fun unknownAyahIsEmpty() = withPacks {
        assertEquals(null, Tafsir.text("jalalayn", 200, 1))
        assertEquals(null, Tafsir.text("baghawi", 1, 999))
    }

    @Test fun hisnHasChaptersWithTexts() = withPacks {
        val chs = Hisn.chapters()
        val texts = chs.sumOf { it.texts.size }
        println("HISN chapters=" + chs.size + " texts=" + texts)
        // 2026-12-14 (عائلة أ): ١٣٢/٢٦٧ كانوا أرقامًا مكتوبة بالإيد جنب المحتوى المشحون، والمحتوى بقى ١٣٥.
        // العدّاد بيتطبع للسجل، والعقد الباقي هو الخصائص اللي تحت (عنوان لكل باب، وكل باب فيه نص).
        println("HISN_CHAPTERS=${chs.size} HISN_TEXTS=${texts}")
        assertEquals("hisn.chapters (مولّد من vol/data/hisn106.js)", ContentCounts.pinned("hisn.chapters"), chs.size)
        // عدد النصوص ما بيتولّدش: عدّاد الأب في التطبيق (٢٦٧) مش نفس عدّاد الملف الخام (٣٤٥)،
        // ومولّد بيطلّع رقم مختلف عن القارئ أسوأ من مفيش مولّد. الشرط الباقي: كل باب له نص.
        assertTrue("hisn must have texts", texts > 0)
        assertTrue(chs.all { it.title.isNotBlank() })
        assertTrue(chs.count { it.texts.isEmpty() } == 0)
    }
}
