package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner

/**
 * 2026-12-14 — تجربة حاسمة لـAppNotIdle. مش إصلاح: بتقيس مين اللي بيهنج.
 *
 * أ) لو `a_bareTextSettles` (نص لوحده، صفر كود تطبيق) هنج كمان ⇒ الـIdling نفسه بايظ في البيئة،
 *    وأي صف AppNotIdle لازم يتأكد قبل ما يتحسب عطل تطبيق.
 * ب) لو عدّى و`c_zadListStateSettles` هنج ⇒ العيب في مسار ZadListState نفسه.
 * ج) `d_calendarsScreenSettles` هو تست الآلية: CalendarsScreen بيكتب Faults.bad من التركيب
 *    (Calendars.kt:251/253 جوّه remember). بيتوقع يهنج على الرأس الحالي، ويسكن بعد پاتش
 *    N1_faultline_reads_outside_composition.
 *
 * الترتيب مقصود (NAME_ASCENDING): الأخف الأول عشان أول فشل يقول أين الحد.
 */
@RunWith(RobolectricTestRunner::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class IdleProbeTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun a_bareTextSettles() {
        rule.setContent { Text("x", Modifier.testTag("bare_text")) }
        rule.onNodeWithTag("bare_text").assertIsDisplayed()
    }

    @Test
    fun b_bareBoxSettles() {
        rule.setContent { Box(Modifier.size(dpx(10f)).testTag("bare_box")) }
        rule.onNodeWithTag("bare_box").assertIsDisplayed()
    }

    @Test
    fun c_zadListStateSettles() {
        rule.setContent {
            ZadListState(count = 0) { Box(Modifier.size(dpx(10f)).testTag("body")) }
        }
        rule.onNodeWithTag(ZadStateTags.EMPTY).assertIsDisplayed()
    }

    @Test
    fun d_calendarsScreenSettles() {
        rule.setContent { CalendarsScreen() }
        rule.onNodeWithTag("calendars_head").assertExists()
    }
}
