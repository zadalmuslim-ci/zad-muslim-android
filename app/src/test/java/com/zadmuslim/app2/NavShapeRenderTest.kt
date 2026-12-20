/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * الأشكال السبعة اللي مكانت بتترسم في أي تست — كل واحد بيتفتح بتاجه الحقيقي وبيتنقر على وجهة،
 * فالتست بيثبت إن الشكل بيرسم وإن الضغطة بتوصل للوجهة الصح.
 *
 * **ليه الملف ده موجود:** `NavShapeTest` بيثبت إن السمة بتعلن الشكل الصح، وده مابيرسمش حاجة.
 * شكل بيترسم في `when` بس هو كود مكمبايل مش تنقّل شغّال، والشكل اللي محدش فتحه محدش عارف هو شكله إيه.
 *
 * الشكل ١ (DOCK_FULL) متغطّي في [ZadDockTest] على نشاط حقيقي، فمش مكرر هنا.
 * Robolectric: JVM بس، مش جهاز.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class NavShapeRenderTest {

    @get:Rule
    val compose = createComposeRule()

    /** وجهات وهمية كفاية للدرج: المعرّفات بس، والمحتوى فاضي لأن التست بيقيس التنقّل مش الشاشة. */
    private val defs = listOf(
        ScreenDef("quran", "المصحف", { "المصحف" }) {},
        ScreenDef("azkar", "الأذكار", { "الأذكار" }) {},
        ScreenDef("library", "المكتبة", { "المكتبة" }) {},
    )

    private var picked: String? = null
    private var homeHits = 0

    @Before
    fun up() {
        val app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app)
        CryptoStore.init(app)
        picked = null
        homeHits = 0
    }

    private fun hostNav(shape: NavShape) {
        compose.setContent {
            ZadNav(
                shape = shape,
                current = "home_root",
                defs = defs,
                onPick = { picked = it },
                onHome = { homeHits++ },
            )
        }
        compose.waitForIdle()
    }

    @Test
    fun shape2DockNamesDrawsAndPicks() {
        hostNav(NavShape.DOCK_NAMES)
        compose.onNodeWithTag("chrome_dock_names").assertIsDisplayed()
        compose.onNodeWithTag("dock_qibla_names").performClick()
        compose.waitForIdle()
        assertEquals("qibla", picked)
    }

    @Test
    fun shape3DockIconsLineDrawsAndPicks() {
        hostNav(NavShape.DOCK_ICONS_LINE)
        compose.onNodeWithTag("chrome_dock_icons").assertIsDisplayed()
        compose.onNodeWithTag("dock_bookmarks_icons").performClick()
        compose.waitForIdle()
        assertEquals("bookmarks", picked)
    }

    @Test
    fun shape4DockCenterDrawsAndTheCenterButtonGoesToTheMushaf() {
        hostNav(NavShape.DOCK_CENTER)
        compose.onNodeWithTag("chrome_dock_center").assertIsDisplayed()
        compose.onNodeWithTag("nav_center_button").performClick()
        compose.waitForIdle()
        assertEquals("quran", picked)
    }

    @Test
    fun shape5DockPillDrawsAndPicks() {
        hostNav(NavShape.DOCK_PILL)
        compose.onNodeWithTag("chrome_dock_pill").assertIsDisplayed()
        compose.onNodeWithTag("dock_settings_pill").performClick()
        compose.waitForIdle()
        assertEquals("settings", picked)
    }

    @Test
    fun shape6RailRightDrawsAndPicks() {
        hostNav(NavShape.RAIL_RIGHT)
        compose.onNodeWithTag("nav_rail").assertIsDisplayed()
        compose.onNodeWithTag("dock_surahSearch_rail").performClick()
        compose.waitForIdle()
        assertEquals("surahSearch", picked)
    }

    @Test
    fun shape7DrawerFabOpensTheDrawerAndPicksAScreen() {
        hostNav(NavShape.DRAWER_FAB)
        compose.onNodeWithTag("nav_fab").assertIsDisplayed()
        compose.onNodeWithTag("nav_fab").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("nav_drawer").assertIsDisplayed()
        compose.onNodeWithTag("nav_drawer_quran").performClick()
        compose.waitForIdle()
        assertEquals("quran", picked)
    }

    @Test
    fun shape8TopTabsDrawAndPick() {
        compose.setContent {
            ZadNavTop(
                shape = NavShape.TOP_TABS,
                current = "home",
                onPick = { picked = it },
                onHome = { homeHits++ },
            )
        }
        compose.waitForIdle()
        compose.onNodeWithTag("nav_tabs").assertIsDisplayed()
        compose.onNodeWithTag("nav_tab_quran").performClick()
        compose.waitForIdle()
        assertEquals("quran", picked)
    }
}
