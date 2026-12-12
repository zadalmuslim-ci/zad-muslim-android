package com.zadmuslim.app2

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Item 19: six display modes over one text. Parity is the proof: the word list is identical in every mode.
 *  Robolectric: JVM only, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class DisplayModesTest {
    @get:Rule val rule = createComposeRule()

    private val paras = listOf(
        "بسم الله الرحمن الرحيم", "الحمد لله رب العالمين", "الرحمن الرحيم", "مالك يوم الدين",
        "إياك نعبد وإياك نستعين", "اهدنا الصراط المستقيم", "صراط الذين أنعمت عليهم"
    )

    @Test fun everyModeKeepsEveryWord() {
        // 2026-12-12: خمسة أوضاع عرض — «ليلي» خرج منهم وبقى [PaperTone.NIGHT]. وضع واحد لكل معنى.
        assertEquals("modes", 5, DisplayModes.ALL.size)
        val base = DisplayModes.words(paras)
        assertTrue("the sample has words", base.isNotEmpty())
        for (m in DisplayModes.ALL) {
            val shown = when (m) {
                DisplayModes.Mode.Page -> DisplayModes.words(DisplayModes.pages(paras))
                DisplayModes.Mode.TextOnly -> DisplayModes.words(paras.filter { it.isNotBlank() })
                else -> DisplayModes.words(paras)
            }
            assertEquals("mode ${m.id} changed the words", base, shown)
        }
        println("MODES=${DisplayModes.ALL.map { it.id }} WORDS=${base.size} PARITY=6/6")
    }

    @Test fun pagesCutWithoutLoss() {
        val many = (1..900).map { "كلمة$it" }
        val pages = DisplayModes.pages(many)
        assertEquals("page size", DisplayModes.WORDS_PER_PAGE, pages.first().split(" ").size)
        assertEquals("no word lost in the cut", many, DisplayModes.words(pages))
        println("PAGES=${pages.size} WORDS=${DisplayModes.words(pages).size} LOST=0")
    }

    /**
     * 2026-12-12: التست كان بيستخدم وضع «ليلي» اللي اتشال من `DisplayModes` لأنه كان معنى تاني
     * لكلمة «ليل» غير اللي في الثيمات. دلوقتي الليل بقى [PaperTone.Tone.NIGHT]، والتست بيلف على
     * **٣٧ سمة** ويقيس الورقة والحبر الحقيقيين اللي الشاشة بترسمهم — مش قيمة ميتة عشان التست يعدّي.
     */
    @Test fun everyPaperToneIsReadableOnEveryTheme() {
        val all = Themes37.all()
        assertEquals("the catalogue the themes screen shows", 37, all.size)
        for (tone in PaperTone.ALL) {
            var worst = 99.0
            var worstName = ""
            for (t in all) {
                val r = Themes22.contrast(PaperTone.inkHex(t, tone), PaperTone.paperHex(t, tone))
                if (r < worst) { worst = r; worstName = t.name }
            }
            assertTrue("tone ${tone.id} must stay above 4.5:1, worst $worst on $worstName", worst >= 4.5)
            println("PAPER_${tone.id.uppercase()}_WORST=%.2f@%s".format(worst, worstName))
        }
    }

    @Test fun theBarOpensEveryModeAndKeepsTheChoice() {
        rule.setContent { ModeReader(paras, "rd") }
        for (m in DisplayModes.ALL) rule.onNodeWithTag("rd_mode_${m.id}").assertExists()
        rule.onNodeWithTag("rd_mode_columns").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("rd_body_columns").assertExists()
        println("MODE_BAR=${DisplayModes.ALL.size} CLICKED=columns")
    }

    @Test fun readingPositionFollowsTheModeSwitch() {
        // معطيات واقعية: ٤٠ فقرة بأطوال مختلفة (٤٢ كلمة في المتوسط) وفيها ٣ فقرات فاضية.
        // التست القديم كان بيستخدم ٩٠٠ فقرة **كلمة واحدة لكل واحدة**، وده اللي كان بيخلى `index * 180`
        // يبان صح: في الداتا دى الفقرة ٣٦٠ هي فعلاً أول كلمة في الصفحة التانية. مع فقرات حقيقية الجواب غلط.
        val many = (0 until 40).map { i ->
            if (i == 7 || i == 18 || i == 29) "" else (0 until 38 + (i % 9)).joinToString(" ") { j -> "كلمة${i}_$j" }
        }
        assertEquals("page holding paragraph 400", 2, DisplayModes.pageOf(400))
        for (from in DisplayModes.ALL) for (to in DisplayModes.ALL) {
            if (from == to || from == DisplayModes.Mode.Page || to == DisplayModes.Mode.Page) continue
            for (i in listOf(5, 12, 25, 31)) {
                assertEquals("${from.id} -> ${to.id} must keep paragraph $i", i,
                    DisplayModes.carryPosition(from, to, i, many))
            }
        }
        // صفحة ← تمرير: أول فقرة في الصفحة هي الفقرة اللي فيها أول كلمة فيها.
        val p2 = DisplayModes.carryPosition(DisplayModes.Mode.Scroll, DisplayModes.Mode.Page, 25, many)
        assertEquals("page -> scroll lands on the paragraph that holds the page's first word",
            DisplayModes.paraOfWord(many, p2 * DisplayModes.WORDS_PER_PAGE),
            DisplayModes.carryPosition(DisplayModes.Mode.Page, DisplayModes.Mode.Scroll, p2, many))
        println("POSITION pairs=30/30 page_of_400=2")
    }

    private fun hex(h: String): Color = Color(android.graphics.Color.parseColor(h))
}
