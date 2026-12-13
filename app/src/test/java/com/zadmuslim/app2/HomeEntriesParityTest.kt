/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * حارس «تناغم المداخل» — لكل سمة من الـ٣٧.
 *
 * المشكلة اللي الحارس ده بيمنعها: التصميم الزخرفي كان بيترسم **بدل** شجرة الرئيسية ومن غير `defs`،
 * فالسمة اللي بتستخدمه («مصحف الليل») كانت بتفقد كل بلاطات الشاشات وكل المداخل الثابتة. المستخدم
 * على السمة دي مكانش قادر يوصل لأي شاشة من الرئيسية — فقد تنقّل كامل، وكل البوابات كانت خضرا.
 *
 * القياس من **الشجرة المبنية** مش من ملف التخطيط: الرئيسية بتعلن عدد مداخلها على عقدة الجذر
 * كخاصية semantics ([HomeEntryCount])، والتست بيبدّل السمة على نشاط حقيقي ويقرا الرقم اللي
 * الشجرة رسمته فعلاً. سمة بتنقص مدخل = أحمر بالاسم.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class HomeEntriesParityTest {

    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @org.junit.Before fun dataReady() {
        rule.waitUntil(15_000) { Data.ready.value || Data.loadFailed.value }
        CorpusImport.skipped = true
    }

    /** عدد المداخل اللي الشجرة الحالية بترسمها — من العقدة نفسها، مش من الحساب. */
    private fun entriesOnScreen(): Int {
        val nodes = rule.onAllNodes(
            SemanticsMatcher("عقدة عدّ المداخل") { it.config.getOrNull(HomeEntryCount) != null }
        ).fetchSemanticsNodes()
        assertEquals("عُقد عدّ المداخل على الرئيسية", 1, nodes.size)
        return nodes[0].config[HomeEntryCount]
    }

    @Test fun everyThemeDrawsTheSameNumberOfHomeEntries() {
        val defs = Registry.homeEntries(Registry.all())
        val expected = HomeEntries.count(defs)
        val got = LinkedHashMap<String, Int>()
        for (t in Themes41.all()) {
            Themes22.Chosen.name = t.name
            rule.waitForIdle()
            got[t.name] = entriesOnScreen()
        }
        val wrong = got.filterValues { it != expected }
        assertEquals("سمات عدد مداخلها مش " + expected + " -> " + wrong, emptyMap<String, Int>(), wrong)
        // العدد من الكتالوج نفسه (`Themes41.all` = SPEC + EXTRA + NEW4)، مش رقم مكتوب هنا.
        assertEquals("عدد السمات المقيسة", Themes41.all().size, got.size)
        println("HOME_ENTRIES_PARITY OK: " + got.size + " سمة · كل واحدة " + expected + " مدخل")
    }

    @Test fun theThreeFixedEntriesAreOnEveryTheme() {
        val missing = ArrayList<String>()
        for (t in Themes41.all()) {
            Themes22.Chosen.name = t.name
            rule.waitForIdle()
            for (tag in listOf("home_daily_hadith", "home_prayer_track", "home_muhasaba")) {
                try {
                    rule.onNode(hasScrollAction()).performScrollToNode(hasTestTag(tag))
                    if (rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) missing.add(t.name + ":" + tag + ":غايب")
                } catch (e: Throwable) {
                    missing.add(t.name + ":" + tag + ":" + (e.message ?: e.javaClass.simpleName).take(70))
                }
            }
        }
        assertEquals("مداخل غايبة", emptyList<String>(), missing)
        println("FIXED_ENTRIES_OK: " + Themes41.all().size + " سمة × 3 مداخل")
    }

    /** قياس مش تقرير: فين محاسبة النفس في كل سمة لو مفيش المدخل الثابت (المجموعة رقم كام). */
    @Test fun reportWhereMuhasabaSitsWithoutTheFixedEntry() {
        val defs = Registry.homeEntries(Registry.all())
        val idx = defs.indexOfFirst { it.id == "muhasaba" }
        val rows = LinkedHashMap<String, String>()
        for (t in Themes41.all()) {
            val layout = HomeLayout.of(t.layout)
            val group = idx / layout.pageSize + 1
            val groups = (defs.size + layout.pageSize - 1) / layout.pageSize
            rows[t.name] = layout.name + " · مجموعة " + group + " من " + groups
        }
        val groups = rows.values.map { it.substringAfter("مجموعة ").substringBefore(" من").toInt() }
        println("MUHASABA_TILE_POSITION: أضعف سمة = مجموعة " + groups.maxOrNull() + " · أقواها = مجموعة " + groups.minOrNull())
        for ((k, v) in rows) println("  " + k + " -> " + v)
        assertEquals("محاسبة النفس مسجّلة", true, idx >= 0)
    }
}
