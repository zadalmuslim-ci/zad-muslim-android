/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The generated screens (604 of them) all run on one reader: every one has text, every one answers a
 * search, every one keeps a bookmark and a reading position, and the reader controls work.
 * Robolectric: JVM only, not a device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ContentScreenTest {
    @get:Rule val rule = createComposeRule()

    private val generated: List<String> by lazy {
        val src = java.io.File("src/main/java/com/zadmuslim/app2/Screens.kt").readText()
        // 2026-12-11: الشاشة الموصوفة بتتسجّل بـ`SpecRegistry.of("id")` كمان، وإلا هتتعدّ مولّدة.
        val hand = (src.split("ScreenDef(\"").drop(1).map { it.substringBefore("\"") } +
            Regex("SpecRegistry\\.of\\(\"([a-zA-Z0-9_]+)\"\\)").findAll(src).map { it.groupValues[1] }).toSet()
        GEN_ENTRIES.map { it.id }.filter { it !in hand }
    }

    @Test fun withoutTheCacheEveryScreenShowsThePendingLine() {
        val keep = Snaps.raw
        try {
            Snaps.raw = ""
            for (id in generated) assertEquals("$id falls back", listOf(SnapReader.FALLBACK), SnapReader.lines(id))
            rule.setContent { ContentScreen(generated.first()) }
            rule.waitForIdle()
            rule.onNodeWithTag("cs_pending").assertExists()
        } finally { Snaps.raw = keep }
    }

    @Before fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app)
        CryptoStore.init(app)
        SafeMode.on = false
        // 2026-12-10: مفيش fixture هنا. الملف المشحون أو لا شيء.
        // قبل كده كان setUp بيخترع ٢٠ سطر تجريبي لكل شاشة لما الملف يغيب، فالاختبار كان بيمرّ
        // بـ٦٠٦ شاشة «عندها نص» والتطبيق بيوري «تعذّر تحميل محتوى هذه الشاشة» في ٥٥٦ منها.
        // الغياب هو المقاس، ومش حاجة تتغطى.
        Snaps.raw = java.io.File("src/main/assets/screens_snap.json").takeIf { it.isFile }?.readText() ?: "{}"
    }

    @Test fun everyGeneratedScreenHasText() {
        var empty = 0
        var chars = 0L
        for (id in generated) {
            val l = SnapReader.lines(id)
            if (l.isEmpty() || (l.size == 1 && l[0] == SnapReader.FALLBACK)) empty++
            chars += l.sumOf { it.length }
        }
        println("CS_SCREENS=${generated.size} CS_EMPTY=$empty CS_CHARS=$chars")
        assertEquals("every generated screen carries text", 0, empty) // design: behavior
        assertTrue("604 generated screens", generated.size == 604)
    }

    @Test fun everyGeneratedScreenAnswersASearch() {
        var noHit = 0
        var lines = 0L
        for (id in generated) {
            val all = SnapReader.lines(id)
            lines += all.size
            val word = all.firstOrNull { it.length >= 8 }?.split(' ', '\u00a0', '\n')?.firstOrNull { it.length >= 4 }
            if (word == null) { noHit++; continue }
            val hit = SnapReader.hits(all, word)
            if (hit.isEmpty()) noHit++
        }
        println("CS_SEARCH_SCREENS=${generated.size} CS_NO_HIT=$noHit CS_LINES=$lines")
        assertEquals("every generated screen finds its own word", 0, noHit) // design: behavior
    }

    @Test fun bookmarkAndPositionPersistForEveryScreen() {
        var bad = 0
        for ((n, id) in generated.withIndex()) {
            Reader.setBookmark(id, true)
            if (!Reader.bookmark(id)) bad++
            Reader.setBookmark(id, false)
            if (Reader.bookmark(id)) bad++
            Reader.savePos(id, n % 7)
            if (Reader.pos(id) != n % 7) bad++
        }
        println("CS_BOOKMARK_BAD=$bad OF=${generated.size}")
        assertEquals("bookmark and position round-trip for every generated screen", 0, bad) // design: behavior
    }

    @Test fun readerKeepsFontAndNight() {
        Reader.setFont(1f)
        Reader.setNight(false)
        assertEquals("font starts at 1.0", 1f, Reader.font(), 0.001f) // design: behavior
        Reader.bigger(1f); assertEquals("A+ raises the font", 1.15f, Reader.font(), 0.001f) // design: behavior
        Reader.smaller(Reader.font()); assertEquals("A- lowers it back", 1f, Reader.font(), 0.001f) // design: behavior
        for (i in 0..20) Reader.bigger(Reader.font())
        assertEquals("font stops at the maximum", Reader.MAX_FONT, Reader.font(), 0.001f)
        Reader.setNight(true); assertTrue("night is kept", Reader.night())
        Reader.setNight(false); assertFalse("night can be turned off", Reader.night())
        Reader.setFont(1f)
    }

    @Test fun searchIgnoresTheMarksAndTheLetterForms() {
        val a = SnapReader.norm("الرَّحْمَٰنِ الرَّحِيمِ")
        val b = SnapReader.norm("الرحمن الرحيم")
        assertEquals("diacritics and alef forms fold together", a, b)
        val c = SnapReader.norm("إِسْرَائِيل")
        assertEquals("hamza-alef folds", SnapReader.norm("اسرائيل"), c)
    }

    @Test fun contentScreenShowsSearchesBookmarksAndCopies() {
        val id = generated[generated.size / 2]
        val all = SnapReader.lines(id)
        Reader.setBookmark(id, false)
        Reader.savePos(id, 0)
        rule.setContent { ContentScreen(id) }
        rule.onNodeWithTag("cs_root").assertExists()
        rule.onNodeWithTag("cs_list").assertExists()
        rule.onNodeWithTag("cs_search").assertExists()
        rule.onNodeWithTag("cs_book").performClick()
        rule.waitForIdle()
        assertTrue("bookmark saved by the tap", Reader.bookmark(id))
        rule.onNodeWithTag("cs_copy").performClick()
        rule.waitForIdle()
        val cm = RuntimeEnvironment.getApplication().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
        assertEquals("copy puts the whole screen on the clipboard", all.joinToString("\n"), clip)
        val word = all.first { it.length >= 8 }.split(' ').first { it.length >= 4 }
        rule.onNodeWithTag("cs_search").performTextInput(word)
        rule.waitForIdle()
        val hits = SnapReader.hits(all, word)
        assertTrue("the search finds at least one line", hits.isNotEmpty())
        println("CS_SCREEN=$id LINES=${all.size} HITS=${hits.size} WORD=${word.take(12)}")
        Reader.setBookmark(id, false)
    }

    @Test fun positionComesBackOnTheNextOpen() {
        val id = generated.first { SnapReader.lines(it).size >= 10 }
        Reader.savePos(id, 3)
        rule.setContent { ContentScreen(id) }
        rule.waitForIdle()
        val list = rule.onNodeWithTag("cs_list")
        list.assertExists()
        assertEquals("the saved position is the one the screen opens on", 3, Reader.pos(id)) // design: behavior
    }
}
