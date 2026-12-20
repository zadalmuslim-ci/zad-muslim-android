/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Intent
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * الأزرار التلاتة اللي كانت في شاشة الأرشيف بس — حجم الخط، وعلامة الفصل، والمشاركة —
 * بقت في القارئ الأساسي (`BookReaderSurface`) عن طريق `ReaderToolbar` المشترك.
 *
 * كل تست هنا **بيدوس** ويقيس أثر الدوسة: القيمة المخزّنة اتغيّرت، أو اللي على الشاشة اتغيّر،
 * أو Intent طلع. وجود الزرار لوحده مش دليل.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ReaderToolbarSharedControlsTest {
    @get:Rule val rule = createComposeRule()

    private val bookKey = "اختبار:1:1:باب"
    private val bookId = "bk" + keyId(bookKey)
    private val paras = listOf("الفقرة الأولى في الفصل", "الفقرة الثانية في الفصل", "الفقرة الثالثة في الفصل")

    @Before fun reset() {
        Reader.setFont(1f)
        Reader.setBookmark(bookId, false)
    }

    private fun open() {
        rule.setContent { BookReaderSurface(paras = paras, bookKey = bookKey, source = "اختبار", tag = "bk") }
        rule.waitForIdle()
    }

    @Test fun fontUpClickRaisesTheStoredSizeAndTheShownNumber() {
        open()
        rule.onNodeWithText(ar(100) + "%").assertExists()
        rule.onNodeWithTag("bk_font_up").performClick()
        rule.waitForIdle()
        assertEquals("دوسة A+ لازم ترفع الحجم المخزّن", 1.15f, Reader.font(), 0.001f)
        rule.onNodeWithText(ar(115) + "%").assertExists()
    }

    @Test fun fontDownClickLowersItAndStopsAtTheFloor() {
        open()
        rule.onNodeWithTag("bk_font_dn").performClick()
        rule.waitForIdle()
        assertEquals(0.85f, Reader.font(), 0.001f)
        repeat(3) { rule.onNodeWithTag("bk_font_dn").performClick(); rule.waitForIdle() }
        assertEquals("الحد الأدنى ٠٫٨٥ ومش بينزل تحته", 0.85f, Reader.font(), 0.001f)
    }

    @Test fun bookmarkClickWritesTheStarForThisBookOnly() {
        open()
        assertFalse(Reader.bookmark(bookId))
        rule.onNodeWithTag("bk_book").performClick()
        rule.waitForIdle()
        assertTrue("النجمة لازم تتكتب في مخزن الكتاب ده", Reader.bookmark(bookId))
        rule.onNodeWithTag("bk_book").performClick()
        rule.waitForIdle()
        assertFalse("الدوسة التانية بتشيلها", Reader.bookmark(bookId))
        assertFalse("مفيش كتاب تاني اتأثر", Reader.bookmark("bk" + keyId("كتاب تاني")))
    }

    @Test fun shareClickSendsTheVisibleTextOfThisChapter() {
        open()
        rule.onNodeWithTag("bk_share").performClick()
        rule.waitForIdle()
        val started = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertNotNull("زرار المشاركة لازم يفتح قائمة مشاركة", started)
        val send = started.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        assertNotNull(send)
        assertEquals(Intent.ACTION_SEND, send!!.action)
        val text = send.getStringExtra(Intent.EXTRA_TEXT) ?: ""
        assertTrue("نص الفصل لازم يكون جوه المشاركة", text.contains("الفقرة الأولى في الفصل"))
        assertTrue(text.contains("الفقرة الثالثة في الفصل"))
    }

    @Test fun archiveScreenKeepsTheSameTagsAsBefore() {
        // شاشة الأرشيف بتستخدم نفس التولبار، فبتحافظ على تاجاتها القديمة بالحرف ("cs").
        rule.setContent { ContentScreen("tawhid") }
        rule.waitForIdle()
        rule.onNodeWithTag("cs_font_up").assertExists()
        rule.onNodeWithTag("cs_font_dn").assertExists()
        rule.onNodeWithTag("cs_book").assertExists()
        rule.onNodeWithTag("cs_share").assertExists()
    }

    // الزرار الواحد لازم يتّرسم مرة واحدة. الصف القديم بتاع شاشة الأرشيف كان بيتشال
    // لما الصف المشترك دخل التولبار — لو حد رجّعه، أو لو القارئ عرض التولبار مرتين،
    // المستخدم هيشوف زرارين تحت بعض. التست بيمسك الحالتين.
    private val sharedControls = listOf(
        "quote", "map", "note", "dual", "ruler", "listen",
        "paper", "ink", "tone", "lock",
        "font_up", "font_dn", "font_value", "book", "share",
    )

    private fun assertEachDrawnOnce(prefix: String, where: String) {
        sharedControls.forEach { n ->
            val tag = prefix + "_" + n
            val drawn = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().size
            assertEquals("الزرار $tag في $where مرسوم $drawn مرة بدل مرة واحدة", 1, drawn)
        }
    }

    @Test fun readerDrawsEachControlExactlyOnce() {
        open()
        assertEachDrawnOnce("bk", "قارئ الكتاب")
    }

    @Test fun archiveScreenDoesNotKeepASecondCopyOfTheSameRow() {
        rule.setContent { ContentScreen("tawhid") }
        rule.waitForIdle()
        assertEachDrawnOnce("cs", "شاشة الأرشيف")
    }
}
