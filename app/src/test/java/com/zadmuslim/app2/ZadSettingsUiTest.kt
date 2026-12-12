/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * شاشة الإعدادات — بتتقاس على الشجرة الحقيقية في الاتجاهات التلاتة، وكل رقم هنا من حدود العقد
 * المرسومة مش من ثوابت مكتوبة.
 *
 * اللي بيتقاس:
 *  - ارتفاع الصف: عنوان + سطر شرح ٦٠–٦٤dp، وصف بعنوان بس ٤٤–٤٨dp (بيتقاس على مكوّن الصف نفسه).
 *  - كارت واحد لكل مجموعة: الصفوف جوّه المجموعة ملزوقة (شعرة ١dp بس بينهم)، وبين المجموعات
 *    ٢٤–٢٨dp من آخر صف لحد عنوان المجموعة اللي بعدها.
 *  - ٨ صفوف على الأقل بيبانوا في شاشة ٨٩١dp.
 *  - آخر صف بيعلى فوق الدوك.
 *
 * ملاحظة على الهارنس: `setContent` بيتنادى مرة واحدة لكل تست، فالاتجاه بيتغيّر بحالة (state) مش
 * بإعادة التركيب — وإلا التست بيفشل بـ«Cannot call setContent twice».
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ZadSettingsUiTest {

    @get:Rule val rule = createComposeRule()

    /**
     * المجموعات والصفوف **من الشجرة نفسها** (SettingsV2.kt: ZAD_SETTINGS_GROUPS و ZAD_SETTINGS).
     * 2026-12-12: القايمة القديمة كانت بتدوّر على «qibla» (مش صف في الإعدادات — القبلة في الدوك،
     * ZadChrome.kt) وعلى مجموعة `settings_group_themes22` (اسمها بقى من أول صف فيها)،
     * وكانت ناقصة clockdate وmushafPack وautostart — يعني التست كان أحمر أو بيمشي على شجرة مش دي.
     * علامة المجموعة = `settings_group_` + معرّف أول صف فيها (SettingsV2.kt:165).
     */
    private val groups = listOf(
        "settings_group_muezzin" to listOf("muezzin", "prayer", "clockdate", "calendars", "hijri"),
        // 2026-12-12 (قرار الأب): صف «معاينات التصميم» اتشال من الإعدادات، فأول صف في المجموعة بقى
        // `themes22` وتاج المجموعة بقى `settings_group_themes22`. الشاشة نفسها لسه في الكود.
        "settings_group_themes22" to
            listOf("themes22", "appIcons", "mushaf", "mushafPack", "quran", "bookmarks", "ayahNow"),
        "settings_group_library" to listOf("library", "tafsirSadi", "kbank", "azkar", "duaJami", "bukhari"),
        "settings_group_selfcheck" to listOf("selfcheck", "repair", "autostart", "corpusImport", "changelog", "sources"),
        "settings_group_about" to listOf("about", "guide", "licenses", "dedication", "emergency"),
    )
    private val rows = groups.flatMap { it.second }
    private val dirRows = listOf("A", "B", "C")

    private lateinit var dir: MutableState<ZadIdentity.Direction>
    private lateinit var dock: MutableState<Boolean>

    /** تركيب واحد للشاشة، والاتجاه والدوك بيتغيّروا من غير إعادة setContent. */
    private fun mount() {
        dir = mutableStateOf(ZadIdentity.A)
        dock = mutableStateOf(false)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                    Box(Modifier.fillMaxSize()) {
                        ZadSettingsScreen(dir.value)
                        if (dock.value) {
                            // شريط بارتفاع الدوك بالتوكن، عشان يتقاس إن آخر صف بيعلى فوقه.
                            Box(
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(dpx(DesignTokens.DOCK_HEIGHT_DP))
                                    .background(Color.Gray)
                                    .testTag("test_dock")
                            )
                        }
                    }
                }
            }
        }
    }

    private fun use(d: ZadIdentity.Direction, withDock: Boolean = false) {
        dir.value = d
        dock.value = withDock
        rule.waitForIdle()
        rule.onNodeWithTag("settings_hub").performScrollToNode(hasTestTag("settings_title"))
        rule.waitForIdle()
    }

    private fun scrollTo(tag: String) {
        rule.onNodeWithTag("settings_hub").performScrollToNode(hasTestTag(tag))
        rule.waitForIdle()
    }

    private fun bounds(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
    private fun heightDp(tag: String) = bounds(tag).height / rule.density.density
    private fun topDp(tag: String) = bounds(tag).top / rule.density.density
    private fun bottomDp(tag: String) = bounds(tag).bottom / rule.density.density

    @Test fun rowHeightIsIosHeightNotBlocks() {
        mount()
        for (d in ZadIdentity.ALL) {
            use(d)
            for (id in rows) {
                val tag = "settings_" + id
                scrollTo(tag)
                rule.onNode(hasTestTag(tag) and hasClickAction()).assertExists()
                val h = heightDp(tag)
                assertTrue("ارتفاع صف " + id + " في " + d.id + " = " + h, h in 60f..64f)
                for (part in listOf("_icon", "_label", "_sub", "_chevron")) {
                    rule.onNodeWithTag(tag + part).assertExists()
                }
            }
            println("SETTINGS_ROWS dir=" + d.id + " n=" + rows.size + " h=" + heightDp("settings_muezzin"))
        }
    }

    @Test fun oneCardPerGroupSoRowsTouchInsideAndGapBetweenGroups() {
        mount()
        for (d in ZadIdentity.ALL) {
            use(d)
            // صفين متجاورين في نفس الكارت، وآخر صف في مجموعة ٢ مع عنوان مجموعة ٣.
            val inGroup = topDp("settings_prayer") - bottomDp("settings_muezzin")
            assertTrue("المسافة بين صفين في نفس المجموعة في " + d.id + " = " + inGroup, inGroup <= 2f)
            val gap = topDp("settings_group_library_title") - bottomDp("settings_ayahNow")
            assertTrue("المسافة بين مجموعتين في " + d.id + " = " + gap, gap in 24f..28f)
            println("SETTINGS_GAP dir=" + d.id + " in=" + inGroup + " between=" + gap)
        }
    }

    @Test fun dividersInsideGroupsOnlyAndTheyStartAtTheText() {
        mount()
        for (d in ZadIdentity.ALL) {
            use(d)
            scrollTo("settings_muezzin")
            assertEquals("فاصل ناقص بين صفين في " + d.id, 1,
                rule.onAllNodesWithTag("settings_muezzin_divider").fetchSemanticsNodes().size)
            // آخر صف في المجموعة الأولى (hijri): مفيش فاصل تحته.
            assertEquals("فاصل بعد آخر صف في " + d.id, 0,
                rule.onAllNodesWithTag("settings_hijri_divider").fetchSemanticsNodes().size)
            // آخر صف في المجموعة الخامسة (emergency): مفيش فاصل تحته.
            assertEquals("فاصل بعد آخر صف في " + d.id, 0,
                rule.onAllNodesWithTag("settings_emergency_divider").fetchSemanticsNodes().size)
            // الفاصل بيبدأ من أول النص: عرضه أقل من عرض الصف بالهامش + الأيقونة + المسافة.
            val rowW = bounds("settings_muezzin").width / rule.density.density
            val divW = bounds("settings_muezzin_divider").width / rule.density.density
            assertTrue("الفاصل مش بادئ من أول النص في " + d.id + ": صف " + rowW + " فاصل " + divW,
                rowW - divW >= 40f)
            println("SETTINGS_DIV dir=" + d.id + " row=" + rowW + " div=" + divW)
        }
    }

    @Test @Config(qualifiers = "w411dp-h891dp") fun eightRowsFitOnAn891Screen() {
        mount()
        for (d in ZadIdentity.ALL) {
            use(d)
            val matcher = (rows.map { hasTestTag("settings_" + it) } + dirRows.map { hasTestTag("settings_dir_" + it) })
                .reduce { a, b -> a or b }
            val screenH = 891f * rule.density.density
            val visible = rule.onAllNodes(matcher).fetchSemanticsNodes()
                .count { it.boundsInRoot.top >= 0f && it.boundsInRoot.bottom <= screenH }
            assertTrue("صفوف باينة على ٨٩١dp في " + d.id + " = " + visible, visible >= 8)
            println("SETTINGS_VISIBLE dir=" + d.id + " visible=" + visible)
        }
    }

    @Test @Config(qualifiers = "w411dp-h891dp") fun lastRowClearsTheDock() {
        mount()
        for (d in ZadIdentity.ALL) {
            use(d, withDock = true)
            scrollTo("settings_dir_C")
            val dockTop = topDp("test_dock")
            val lastBottom = bottomDp("settings_dir_C")
            assertTrue("آخر صف تحت الدوك في " + d.id + ": صف " + lastBottom + " دوك " + dockTop,
                lastBottom <= dockTop + 0.5f)
            println("SETTINGS_DOCK dir=" + d.id + " last=" + lastBottom + " dock=" + dockTop)
        }
    }

    @Test fun fiveGroupsWithTheirTitlesAndTheDirectionSwitch() {
        mount()
        for (d in ZadIdentity.ALL) {
            use(d)
            for ((g, _) in groups) {
                scrollTo(g)
                rule.onNodeWithTag(g).assertExists()
                rule.onNodeWithTag(g + "_title").assertExists()
            }
            scrollTo("settings_group_direction")
            for (id in dirRows) rule.onNodeWithTag("settings_dir_" + id).assertExists()
            rule.onNodeWithTag("settings_hub").assertIsDisplayed()
            println("SETTINGS_GROUPS dir=" + d.id + " groups=" + groups.size)
        }
    }

    /** صف بعنوان بس = ٤٨dp، وصف بعنوان وسطر شرح = ٦٠dp — مقاسين من الشجرة على مكوّن الصف نفسه. */
    @Test fun titleOnlyRowIs48AndTwoLineRowIs60() {
        val d = ZadIdentity.A
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                    val p = zadPalette(d)
                    Box(Modifier.fillMaxSize()) {
                        ZadGroup(d, p, tag = "metrics_group") {
                            ZadRow(
                                d = d, p = p, icon = ZadIcons.BOOK, title = "بعنوان بس",
                                sub = null, tag = "row_one", onClick = {},
                            )
                            ZadRow(
                                d = d, p = p, icon = ZadIcons.BOOK, title = "بعنوان وشرح",
                                sub = "سطر شرح قصير", tag = "row_two", onClick = {},
                            )
                        }
                    }
                }
            }
        }
        assertEquals("ارتفاع صف بعنوان بس", 48f, heightDp("row_one"), 0.6f)
        assertEquals("ارتفاع صف بعنوان وشرح", 60f, heightDp("row_two"), 0.6f)
        println("ROW_METRICS one=" + heightDp("row_one") + " two=" + heightDp("row_two"))
    }
}
