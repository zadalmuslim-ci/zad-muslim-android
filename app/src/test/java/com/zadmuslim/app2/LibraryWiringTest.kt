/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Items 20/24: every book that ships in the pack must be reachable from the catalogue, and the
 *  third tafsir (السعدي) must open. Robolectric: JVM only, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class LibraryWiringTest {
    companion object {
        // 2026-12-13: كان بيحل من testdata بس (مجلد مش في الـCI) ⇒ "reference missing under testdata".
        // المسار الوحيد CorpusPath.named: ZAD_CORPUS → final_pack → testdata، وبعدها الحزمة المشحونة نفسها.
        val CORPUS_SRC: String? get() = (TestPaths.packOrNull("zad_corpus_2m_v2.pack")
            ?: CorpusPath.named("zad_corpus.pack"))?.path
        @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false }
    }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @org.junit.Before fun ready() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }; assertTrue("content load failed: " + ErrLog.snapshot().takeLast(3), Data.ready.value); CorpusImport.skipped = true
        // قرار 2026-12-06: مهلة ٩٠ ثانية كانت بتخفي السبب وتخلّي الكلاس يتعدى أي ميزانية وقت.
        // بنستنى ١٠ ثوانى، ولو الحزمة مش موجودة التست بيكمّل وبيفشل بسبب مقروء (كتالوج/تفسير) بدل مهلة عمياء.
        // مفيش skip: الشجرة بترفضه (app/build.gradle.kts:200)، ومفيش تخفيف للتست.
        try { rule.waitUntil(UiWait.CAP_MS) { Packs.ready } } catch (e: Throwable) { }
        ensureCorpus()
    }

    /** The OpenITI corpus ships as a file the user imports; these tests put it in place once per JVM. */
    private fun ensureCorpus() {
        if (Packs.corpusReady) return
        val dst = Packs.corpusFile(rule.activity)
        val src = CORPUS_SRC?.let { java.io.File(it) }
            ?: throw AssertionError("no corpus pack: ZAD_CORPUS / final_pack / testdata (UNMEASURED pack:zad_corpus_2m_v2.pack)")
        org.junit.Assert.assertTrue("corpus pack not present at $CORPUS_SRC", src.isFile)
        if (dst.length() != src.length()) { dst.delete(); src.copyTo(dst, overwrite = true) }
        val manSrc = java.io.File(src.path.removeSuffix(".pack") + ".manifest")
        val manDst = java.io.File(dst.parentFile, dst.name.replace(".pack", ".manifest"))
        if (manSrc.isFile && (!manDst.isFile || manDst.length() != manSrc.length())) manSrc.copyTo(manDst, overwrite = true)
        org.junit.Assert.assertTrue("corpus did not open", Packs.openCorpus(rule.activity))
    }

    private fun lib() = Oi.load(Assets.oi) ?: error("catalogue did not parse")

    /** The books that used to sit in the pack with no catalogue entry. Each must now resolve an index
     *  (cheap: the index file only — the big volumes are opened in the sample test below). */
    @Test fun previouslyUnconnectedBooksHaveAWorkingIndex() {
        val keys = listOf("umdat", "fb166", "th201", "ikmal", "mufhim", "nw137", "ry12014", "bk110", "bk1681",
            "ms109", "ms1727", "tm140", "arbasharh", "oid",
            "oir_antara", "oir_baybars", "oir_dhat", "oir_hamza", "oir_hilal", "oir_sayf", "oir_zaybaq")
        val l = lib()
        var ok = 0; var secs = 0; val bad = ArrayList<String>()
        for (k in keys) {
            val b = l.books.firstOrNull { it.key == k }
            if (b == null) { bad.add("$k: not in catalogue"); continue }
            val vols = Oi.volumes(b, Assets.oiIndex)
            if (vols == null || vols.isEmpty()) { bad.add("$k: no volumes"); continue }
            secs += vols.sumOf { it.secs.size }
            ok++
        }
        println("NEW_BOOKS_INDEXED=$ok OF=${keys.size} INDEX_TITLES=$secs FAILED=$bad")
        assertEquals(emptyList<String>(), bad)
    }

    /** One batch of books, given with -Pbooks=a,b,c: opens each to text and prints a row per book. */
    @Test fun openBooksBatch() {
        val spec = Unmeasured.manual("LibraryWiringTest.openBooksBatch", "books") ?: return
        val keys = spec.split(",").filter { it.isNotBlank() }
        val l = lib()
        var ok = 0; val rows = ArrayList<String>()
        for (k in keys) {
            val b = l.books.firstOrNull { it.key == k }
            if (b == null) { rows.add("BOOK $k FAIL not-in-catalogue"); continue }
            val vols = Oi.volumes(b, Assets.oiIndex)
            var secs = 0; var chars = 0; var failedVol = 0
            if (vols != null) for (v in vols) {
                val s = Oi.sections(b, v.id)
                if (s == null) { failedVol++; continue }
                secs += s.size
                chars += s.sumOf { it.text.length }
            }
            val good = vols != null && failedVol == 0 && secs > 0
            if (good) ok++
            rows.add("BOOK $k " + (if (good) "OK" else "FAIL") + " vols=${vols?.size ?: 0} secs=$secs chars=$chars failedVol=$failedVol")
        }
        rows.forEach { println(it) }
        println("BATCH_OK=$ok OF=${keys.size}")
        assertEquals("books failed: " + rows.filter { it.contains(" FAIL ") }, emptyList<String>(), rows.filter { it.contains(" FAIL ") })
    }

    /** A small sample of the new books must open down to real text, not just an index. */
    @Test fun sampleOfNewBooksOpensToText() {
        val keys = listOf("oir_antara", "oir_hilal", "arbasharh", "oid", "tm140")
        val l = lib()
        var ok = 0; val bad = ArrayList<String>()
        for (k in keys) {
            val b = l.books.first { it.key == k }
            val secs = Oi.sections(b, 1)
            if (secs == null || secs.isEmpty()) { bad.add("$k: no sections"); continue }
            if (secs.count { it.text.isNotBlank() } == 0) { bad.add("$k: all blank"); continue }
            ok++
        }
        println("NEW_BOOKS_OPENED=$ok OF=${keys.size} FAILED=$bad")
        assertEquals(emptyList<String>(), bad)
    }

    /** oih used to show the oid group's titles over its own text. It must now carry its own first title. */
    @Test fun oihTakesItsOwnSectionTitles() {
        val b = lib().books.first { it.key == "oih" }
        val vols = Oi.volumes(b, Assets.oiIndex) ?: error("no volumes")
        assertEquals(6, vols.size)
        val secs = Oi.sections(b, 1) ?: error("no sections")
        assertEquals("first volume title must be the file's own first section title", secs.first().title, vols.first().secs.first())
        assertTrue("title is not from the book itself: ${vols.first().secs.first()}",
            vols.first().secs.first().contains("السيرة النبوية"))
        println("OIH_VOLS=${vols.size} TITLES_MATCH_FILE=${secs.size}")
    }

    /** The third tafsir: تيسير الكريم الرحمن للسعدي, 6,226 ayahs, all 114 surahs. */
    @Test fun sadiTafsirLoads() {
        val b = Tafsir.book("sadi_qenc") ?: error("السعدي did not load")
        assertEquals(6226, b.map.size)
        val surahs = b.map.keys.map { it.substringBefore(':').toInt() }.toSet()
        assertEquals(114, surahs.size)
        val t = Tafsir.text("sadi_qenc", 1, 1)
        assertNotNull("1:1 missing", t)
        println("SADI_AYAHS=${b.map.size} SURAHS=${surahs.size} FIRST=${t!!.take(40)}")
    }

    /** 2026-12-13: the app ships no index text, so no catalogue book may point at an index group.
     *  This used to assert every `idx` group was present in `oi_index.js`; the file left the APK
     *  (61.6 MB, about 124 MB of heap, zero readers), so the invariant is the stronger one: nothing points. */
    @Test fun noBookPointsAtIndexGroup() {
        assertEquals("the app no longer carries an index string", "", Assets.oiIndex)
        val withGroup = lib().books.filter { it.idxGroup != null }.map { it.key to it.idxGroup }
        println("BOOKS_WITH_IDX_GROUP=${withGroup.size} ${withGroup.take(5)}")
        assertEquals(emptyList<Pair<String, String?>>(), withGroup)
    }
}
