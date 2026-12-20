/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * عيبان من اللقطات الحقيقية مش بيتقاسوا بالحساب، فبيتقاسوا على شجرة الواجهة نفسها:
 *  ١. الدوك السفلى مش موجود فى الرئيسية أصلًا (كان فى فرع الشاشات بس).
 *  ٢. القوائم مش بتسيب مساحة تحت آخر سطر بقدر ارتفاع الدوك.
 *
 * القياس بحدود العُقد (getUnclippedBoundsInRoot) مش بالعين: ارتفاع الدوك المقيس لازم يكون أصغر من
 * المساحة اللي [dockReserve] بتحجزها، وإلا آخر سطر هيتقطع عند حد الدوك.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ZadDockTest {
    companion object {
        @org.junit.BeforeClass
        @JvmStatic
        fun noBackground() { Startup.auto = false }
    }

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitForHome() {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        compose.waitUntil(20000) {
            compose.onAllNodesWithTag("home_tasbih").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun theDockIsOnTheHomeScreenToo() {
        waitForHome()
        compose.onNodeWithTag("chrome_dock_home_root").assertExists()
        compose.onNodeWithTag("dock_settings_home_root").assertExists()
        compose.onNodeWithTag("dock_surahSearch_home_root").assertExists()
        println("ZAD_DOCK_HOME ok")
    }

    @Test
    fun theDockFitsInsideTheSpaceListsReserve() {
        waitForHome()
        val b = compose.onNodeWithTag("chrome_dock_home_root").getUnclippedBoundsInRoot()
        val height = b.bottom - b.top
        // نفس معادلة dockReserve عند مقياس خط ١٫٠: الثابت + سطر النص + الهامش.
        val reserve = (DesignTokens.DOCK_FIXED_DP + DesignTokens.TEXT_LABEL + DesignTokens.DOCK_GAP_DP).dp
        println("ZAD_DOCK_HEIGHT measured=" + height + " reserve=" + reserve)
        assertTrue("الدوك أطول من المساحة اللي القوائم بتسيبها: " + height + " > " + reserve, height <= reserve)
    }
}
