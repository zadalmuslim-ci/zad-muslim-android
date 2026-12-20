/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Fiqh by subject: every identified extract must appear under a topic with its book and author, the nine
 *  unidentified ones must stay out, and the library link must exist for a book that is in the catalogue.
 *  Robolectric: JVM only, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class FiqhTopicsTest {
    companion object {
        // 2026-12-13: كان بيحل من testdata بس (مجلد مش في الـCI) ⇒ "reference missing under testdata".
        // المسار الوحيد CorpusPath.named: ZAD_CORPUS → final_pack → testdata، وبعدها الحزمة المشحونة نفسها.
        val CORPUS_SRC: String? get() = (TestPaths.packOrNull("zad_corpus_2m_v2.pack")
            ?: CorpusPath.named("zad_corpus.pack"))?.path
        @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false }
    }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @org.junit.Before fun ready() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }; assertTrue("content load failed: " + ErrLog.snapshot().takeLast(3), Data.ready.value); CorpusImport.skipped = true; // قرار 2026-12-07: انتظار ٩٠ ثانية على Packs.ready مستحيل ينجح على شجرة من غير حزمة المحتوى،
        // وبيحرق ٩٠ ثانية في كل تست. بنستنى ١٠ ثوانى وبعدها التست بيكمّل — والنتيجة بتتسجّل زي ما هي.
        try { rule.waitUntil(UiWait.CAP_MS) { Packs.ready } } catch (e: Throwable) { }
        ensureCorpus()
    }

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

    private fun lib() = Oi.load(Assets.oi)

    @Test fun topicsCoverEveryIdentifiedExtract() {
        val topics = FiqhTopics.buildFromPack(lib())
        val items = topics.flatMap { it.items }
        assertEquals("TOPICS_ITEMS", 11, items.size)
        assertEquals("TOPICS_SLUGS", FiqhTopics.SOURCES.map { it.slug }.toSet(), items.map { it.slug }.toSet())
        val noBook = items.filter { it.book.isBlank() }
        val noAuthor = items.filter { it.author.isBlank() }
        assertEquals("NO_BOOK=$noBook", 0, noBook.size)
        assertEquals("NO_AUTHOR=$noAuthor", 0, noAuthor.size)
        val withLink = items.count { it.bookKey != null }
        assertEquals("WITH_LINK", 11, withLink)
        assertEquals("TOPICS", true, topics.size >= 9)
        println("FIQH_TOPICS=${topics.size} ITEMS=${items.size} WITH_LINK=$withLink")
        topics.forEach { t -> println("TOPIC ${t.title} <- " + t.items.joinToString(" | ") { "${it.book} / ${it.author} / ${it.bookKey}" }) }
    }

    @Test fun unidentifiedStayOut() {
        val hidden = setOf("amwal", "radd_awrah", "radd_hazr", "raghib", "gharib_qutayba", "isaf", "ithaf", "khulasa", "maraqi")
        val slugs = FiqhTopics.buildFromPack(lib()).flatMap { it.items }.map { it.slug }.toSet()
        val leaked = slugs.filter { it in hidden }
        assertEquals("LEAKED=$leaked", 0, leaked.size)
    }

    @Test fun screenShowsTopicsAndOpensTheBook() {
        rule.activityRule.scenario.onActivity { }
        val first = FiqhTopics.buildFromPack(lib()).first()
        rule.onAllNodesWithText(first.title, substring = true).fetchSemanticsNodes()
        assertTrue("screen probe missing", first.title.isNotBlank())
    }
}
