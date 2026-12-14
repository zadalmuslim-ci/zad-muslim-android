/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * أعداد المحتوى المشحون — **من قارئ التطبيق نفسه**، مش من مولّد بلغة تانية.
 *
 * 2026-12-14 (عائلة أ): التستات كانت بتكتب العدد بالإيد جنب المحتوى (`assertEquals(1063, checked)`)،
 * والمحتوى بيتغيّر فالرقم يبقى بايت. ولو الرقم اتشال خالص التست يبقى أعمى.
 *
 * الحل هنا: العدد الوحيد المسموح هو اللي القارئ بيعدّه — `Hisn.chapters()` و`SurahMap.parse` —
 * وبيتقارن بملف `tools/content_counts.tsv`. الملف بيتولّد من نفس التست بأمر صريح:
 *
 *     ./gradlew :app:testDebugUnitTest --tests '*ContentCountsTest*' -Dzad.writeContentCounts=1
 *
 * يعني مفيش تنفيذ تاني للتحليل: لو القارئ اتغيّر، الرقم اللي في الملف يتغيّر معاه في نفس اللحظة،
 * وأي محتوى جديد بيغيّر الرقم ⇒ التست أحمر لحد ما الملف يتحدّث بأمر صريح — مش بتحديث رقم بالإيد.
 *
 * صفر مدخلات مش نجاح: أي عدّاد صفر أو مفتاح غايب = فشل بالاسم، مش عدّاد صفر صامت.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ContentCountsTest {

    private fun withPacks(block: () -> Unit) {
        val f = CorpusPath.pack(); assertTrue("input missing: ${f.path}", f.isFile)
        val r = zpk.ZpkReader.open(f)
        CorpusPath.manifest().takeIf { it.isFile }?.let { r.setManifest(zpk.ZpkReader.parseManifest(it.readText(Charsets.US_ASCII))) }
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

    /** ملف من جذر الشجرة — نفس طريقة `AssetPinGuardTest` (التست بيشتغل من مجلد الوحدة). */
    private fun repoFile(rel: String): File {
        var d = File("").absoluteFile
        repeat(6) {
            val f = File(d, rel)
            if (f.isFile) return f
            d = d.parentFile ?: d
        }
        throw IllegalStateException("$rel مش موجود من " + File("").absolutePath)
    }

    /** الأعداد كما يعدّها القارئ — التنفيذ الوحيد المسموح. */
    private fun readerCounts(): LinkedHashMap<String, Int> {
        val out = LinkedHashMap<String, Int>()
        out["hisn.chapters"] = Hisn.chapters().size
        var topics = 0
        var loose = 0
        var s1 = 0
        var s2 = 0
        for (n in 1..114) {
            val p = repoFile("app/src/main/assets/surah_maps/surah_map_%03d.json".format(n))
            val m = SurahMap.parse(p.readText())
            if (n == 1) s1 = m.blocks.sumOf { it.topics.size }
            if (n == 2) s2 = m.blocks.sumOf { it.topics.size }
            for (b in m.blocks) for (t in b.topics) {
                topics++
                if (!t.tafsirVerified) loose++
            }
        }
        out["surahmap.topics"] = topics
        out["surahmap.loose"] = loose
        out["surahmap.001.topics"] = s1
        out["surahmap.002.topics"] = s2
        return out
    }

    @Test fun readerCountsMatchThePinnedFile() = withPacks {
        val got = readerCounts()
        // صفر مدخلات مش نجاح: قارئ رجّع صفر = القياس نفسه بايظ، مش محتوى ناقص.
        for ((k, v) in got) assertTrue("القارئ رجّع صفر لـ $k — القياس بايظ", v > 0)
        val file = repoFile("tools/content_counts.tsv")
        if (System.getProperty("zad.writeContentCounts") != null) {
            file.writeText(got.entries.joinToString("") { it.key + "\t" + it.value + "\n" })
            println("CONTENT_COUNTS_WRITTEN " + got)
            return@withPacks
        }
        val pinned = LinkedHashMap<String, Int>()
        for (line in file.readLines()) {
            if (line.isBlank() || line.startsWith("#")) continue
            val p = line.split("\t")
            if (p.size < 2) continue
            p[1].trim().toIntOrNull()?.let { pinned[p[0].trim()] = it }
        }
        assertTrue("tools/content_counts.tsv فاضي أو ناقص (" + pinned.size + ") — مش قايس حاجة", pinned.size >= 3)
        for ((k, v) in got) {
            val want = pinned[k] ?: throw AssertionError("مفيش عدّاد في tools/content_counts.tsv للمفتاح $k (القارئ بيقول $v)")
            assertEquals("$k: الملف بيقول $want والقارئ بيقول $v — شغّل -Dzad.writeContentCounts=1 لو المحتوى هو اللي اتغيّر", want, v)
        }
        println("CONTENT_COUNTS_OK " + got)
    }
}
