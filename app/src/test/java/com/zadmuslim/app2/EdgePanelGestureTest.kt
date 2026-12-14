/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.LayoutDirection
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * إيماءات الحرف الجانبي — الحاجة اللي المالك خاف منها، مقيسة بالأرقام.
 *
 * اللي بيتقاس هنا:
 *  ١. قرار التفتيح كدالة خالصة: أفقي للداخل، وبعتبة، وبغلبة أفقية.
 *  ٢. سحب من الحرف بيفتح اللوحة.
 *  ٣. سحب **من حرف الشاشة نفسه** (زي إيماءة رجوع النظام) ما بيفتحهاش — الحرف جوّه بـ[EdgePanel.MIN_INSET_DP].
 *  ٤. **في القارئ**: سحب أفقي على الحرف بيقلب صفحة المصحف (الحقيقي، [MushafPageScreen]) واللوحة بتفضل
 *     مقفولة؛ ولمسة واحدة على الحرف بتفتح اللوحة.
 *  ٥. اللوحة المفتوحة: السحب جواها بيسكرول وما بيقفلهاش، والسحب الأفقي ما بيقفلهاش.
 *  ٦. القفل بيرجّع نفس الشاشة (مفيش مسّ بـ[Nav]).
 *
 * التست ده بيركّب [EdgeHandleHost] فوق شاشة مصحف حقيقية بمصدر فاضي (الباكات مش في التستات)،
 * فالإيماءة اللي بتتقاس هي نفس كود `MushafPageScreen` اللي على الجهاز بالحرف.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class EdgePanelGestureTest {

    @get:Rule val rule = createComposeRule()

    @After fun close() {
        EdgePanel.open.value = false
        Tasbih.forget()
        WardDay.forget()
        Nav.target = null
    }

    /** مصدر مصحف بلا صفحات: الشاشة بترسم بديلها النصي، والإيماءة زي ما هي. */
    private class EmptyMushaf : MushafPageSource {
        override val pageCount: Int = 604
        override fun pageBytes(page: Int): ByteArray? = null
    }

    private fun screen(reader: Boolean, pages: MutableList<Int> = mutableListOf()) {
        rule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(Modifier.fillMaxSize()) {
                        if (reader) {
                            MushafPageScreen(
                                source = EmptyMushaf(),
                                savedPage = 1,
                                onPageChanged = { pages.add(it) },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        EdgeHandleHost(reader = reader)
                    }
                }
            }
        }
    }

    private fun dragOnHandle(dxPx: Float) {
        rule.onNodeWithTag("edge_handle").performTouchInput {
            down(Offset(width * 0.5f, height * 0.5f))
            moveBy(Offset(dxPx, 0f))
            moveBy(Offset(dxPx, 0f))
            moveBy(Offset(dxPx, 0f))
            up()
        }
        rule.waitForIdle()
    }

    @Test fun theDecisionIsInwardAndPastTheThresholdAndMostlyHorizontal() {
        assertTrue("سحب داخلي واضح لازم يفتح", EdgePanel.dragOpens(40f, 4f, 28f))
        assertFalse("سحب أقصر من العتبة ما يفتحش", EdgePanel.dragOpens(20f, 2f, 28f))
        assertFalse("سحب مايل ٤٥° ما يفتحش", EdgePanel.dragOpens(40f, 40f, 28f))
        assertFalse("أفقي ٤٠ ورأسي ٣٠: الغلبة الأفقية مش موجودة", EdgePanel.dragOpens(40f, 30f, 28f))
        assertTrue("أفقي ٦٠ ورأسي ٣٠: غلبة أفقية ٢×", EdgePanel.dragOpens(60f, 30f, 28f))
    }

    @Test fun aDragFromTheHandleOpensThePanel() {
        screen(reader = false)
        rule.onNodeWithTag("edge_panel").assertDoesNotExist()
        dragOnHandle(-60f)
        rule.onNodeWithTag("edge_panel").assertExists()
    }

    @Test fun aSystemBackLikeDragFromTheVeryEdgeDoesNotOpenThePanel() {
        screen(reader = false)
        // من حرف الشاشة نفسه (١ بكسل من الحافة) — مكان إيماءة رجوع النظام بالظبط.
        rule.onRoot().performTouchInput {
            down(Offset(width - 1f, height * 0.5f))
            moveBy(Offset(-120f, 0f))
            moveBy(Offset(-120f, 0f))
            up()
        }
        rule.waitForIdle()
        rule.onNodeWithTag("edge_panel").assertDoesNotExist()
    }

    @Test fun inTheReaderADragOnTheHandleTurnsThePageAndThePanelStaysClosed() {
        val pages = mutableListOf<Int>()
        screen(reader = true, pages = pages)
        dragOnHandle(-100f)
        assertTrue("قلب الصفحة ما اشتغلش: " + pages, pages.isNotEmpty() && pages.last() > 1)
        rule.onNodeWithTag("edge_panel").assertDoesNotExist()
    }

    @Test fun inTheReaderATapOnTheHandleOpensThePanel() {
        val pages = mutableListOf<Int>()
        screen(reader = true, pages = pages)
        rule.onNodeWithTag("edge_handle").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("edge_panel").assertExists()
        assertEquals("اللمسة ما قلبتش صفحة", 0, pages.size)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h480dp-xhdpi")
    fun theOpenPanelScrollsVerticallyAndSurvivesAHorizontalDrag() {
        screen(reader = false)
        rule.onNodeWithTag("edge_handle").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("edge_title").assertExists()
        // سحب لفوق جوّه اللوحة: المحتوى بيسكرول، والعنوان بيطلع من الشاشة، واللوحة لسه مفتوحة.
        rule.onNodeWithTag("edge_panel_list").performTouchInput { swipeUp() }
        rule.waitForIdle()
        rule.onNodeWithTag("edge_panel").assertExists()
        rule.onNodeWithTag("edge_title").assertIsNotDisplayed()
        // سحب أفقي جوّه اللوحة: ما بيقفلهاش.
        rule.onNodeWithTag("edge_panel_list").performTouchInput {
            down(Offset(width * 0.8f, height * 0.5f))
            moveBy(Offset(-120f, 0f))
            moveBy(Offset(-120f, 0f))
            up()
        }
        rule.waitForIdle()
        rule.onNodeWithTag("edge_panel").assertExists()
    }

    @Test fun closingThePanelKeepsTheSameScreen() {
        Nav.target = "settings"
        screen(reader = false)
        rule.onNodeWithTag("edge_handle").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("edge_close").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("edge_panel").assertDoesNotExist()
        assertEquals("التنقّل اتغيّر والقفل المفروض ما يلمسوش", "settings", Nav.target)
    }
}
