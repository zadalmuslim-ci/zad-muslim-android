/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «مساجد قريبة»: الشاشة بتقول السبب بدل ما تعرض قايمة مالهاش معنى، وبتعرض أقرب المساجد
 * مرتبة بالمسافة من **مسجد المستخدم المحفوظ** — بلا صلاحية موقع.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MosquesScreenTest {
    @get:Rule val rule = createComposeRule()

    // القاهرة — نقطة ارتكاز حقيقية فوق الفهرس المشحون
    private val anchor = MosquesAnchor("مسجدي", 30.0459, 31.2357)

    @Test fun withoutASavedMasjidTheScreenSaysWhy() {
        rule.setContent { MosquesScreen(anchor = null) }
        rule.waitForIdle()
        rule.onNodeWithTag("mosques_title").assertTextEquals("مساجد قريبة")
        assertTrue(
            "لازم تقول إن مفيش مسجد محفوظ",
            rule.onAllNodesWithText("مفيش مسجد محفوظ", substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test fun savedMasjidWithoutCoordinatesIsExplained() {
        rule.setContent { MosquesScreen(anchor = MosquesAnchor("مسجدي", 0.0, 0.0)) }
        rule.waitForIdle()
        assertTrue(
            "لازم تقول إن المسجد مالوش إحداثيات",
            rule.onAllNodesWithText("مالوش إحداثيات", substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test fun screenListsNearestFromTheAnchor() {
        rule.setContent { MosquesScreen(anchor = anchor) }
        rule.waitForIdle()
        rule.onNodeWithTag("mosques_head").assertExists()
        assertTrue(
            "العنوان لازم يذكر المسجد المرجعي",
            rule.onAllNodesWithText("مسجدي", substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "لازم يظهر صف واحد على الأقل بمسافة",
            rule.onAllNodesWithText("كم", substring = true).fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test fun nearestIsSortedByDistanceAndKeepsTheLimit() {
        val ctx = RuntimeEnvironment.getApplication()
        MosqueIndex.forget()
        val five = MosqueIndex.nearest(ctx, anchor.lat, anchor.lon, 5)
        assertTrue("الفهرس المشحون لازم يرجّع مساجد", five.isNotEmpty())
        assertEquals(5, five.size)
        assertTrue(
            "الترتيب لازم يكون تصاعدي بالمسافة",
            five.zipWithNext().all { it.first.second <= it.second.second },
        )
    }

    @Test fun kmTextUsesArabicDigitsAndOneDecimal() {
        assertEquals("١.٢ كم", mosqueKmText(1.234))
        assertEquals("٠.٠ كم", mosqueKmText(0.0))
    }

    @Test fun unnamedMosqueIsShownNotHidden() {
        assertEquals("مسجد بلا اسم (OSM)", mosqueTitle(""))
        assertEquals("مسجد النور", mosqueTitle(" مسجد النور "))
    }

    @Test fun blockerIsNullOnlyWhenThereIsAnAnchorWithCoordinates() {
        assertNull(mosquesBlocker(hasMasjid = true, hasCoords = true))
        assertTrue(mosquesBlocker(hasMasjid = false, hasCoords = true)!!.contains("مفيش مسجد محفوظ"))
        assertTrue(mosquesBlocker(hasMasjid = true, hasCoords = false)!!.contains("إحداثيات"))
    }
}
