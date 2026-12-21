/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * خمس أفكار من الـ٦٠٠ كانت ضايعة: كل واحدة ليها تست بيضغط ويقرا الناتج، ومش «فتحت الشاشة».
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IdeasBatchTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        for (id in listOf("streakDays", "ramadanPlan")) UserData.put(id, "")
    }

    @Test fun streakCountsConsecutiveDaysWithoutPunishing() {
        val today = todayEpoch()
        // ثلاث أيام متتالية تنتهي النهاردة، وفجوة قبلها — السلسلة = ٣ مش كل الأيام.
        assertEquals(3, consecutiveDays(listOf(today - 9, today - 2, today - 1, today), today))
        // يوم واحد بس = ١، ومفيش أيام = ٠ (مفيش عقاب، ومفيش رقم مخترع).
        assertEquals(1, consecutiveDays(listOf(today), today))
        assertEquals(0, consecutiveDays(emptyList(), today))
        // آخر يوم مسجّل كان أمس ⇒ السلسلة لسه حيّة (مش بتتصفّر بمجرد ما اليوم يبدأ).
        assertEquals(2, consecutiveDays(listOf(today - 2, today - 1), today))

        rule.setContent { StreakScreen() }
        rule.onNodeWithTag("streak_mark").performClick()
        rule.waitForIdle()
        assertEquals("اليوم مش متسجّل في المخزن", 1, UserData.rows("streakDays").size)
        rule.onNodeWithTag("streak_out").assertTextContains("١ يوم متتالي", substring = true)
    }

    @Test fun tawafCountsSevenRoundsAndResets() {
        rule.setContent { TawafCounterScreen() }
        repeat(3) { rule.onNodeWithTag("tawaf_tap").performClick() }
        rule.waitForIdle()
        rule.onNodeWithTag("tawaf_out").assertTextContains("٤ من ٧", substring = true)  // ٣ ضغطات ⇒ الشوط الرابع
        repeat(5) { rule.onNodeWithTag("tawaf_reset").performClick() }
        rule.waitForIdle()
        rule.onNodeWithTag("tawaf_out").assertTextContains("١ من ٧", substring = true)  // التصفير يرجع للشوط الأول
    }

    @Test fun rakatCountsAndUndoes() {
        rule.setContent { RakatCounterScreen() }
        rule.onNodeWithTag("rakat_tap").performClick()
        rule.onNodeWithTag("rakat_tap").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("rakat_out").assertTextContains("٢ ركعة", substring = true)
        rule.onNodeWithTag("rakat_undo").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("rakat_out").assertTextContains("١ ركعة", substring = true)
    }

    @Test fun breathingShowsItsPhaseAndTheShippedDhikr() {
        rule.setContent { BreathingScreen() }
        rule.onNodeWithTag("breathing_phase").assertTextContains("شهيق", substring = true)
        // النص من المشحون: إما الذكر نفسه أو السطر الصريح إنه مش مقروء — مش نص مؤلَّف.
        val has = runCatching { rule.onNodeWithTag("breathing_dhikr").assertExists() }.isSuccess
        if (has) rule.onNodeWithTag("breathing_license").assertTextContains("حصن المسلم", substring = true)
        else rule.onNodeWithTag("breathing_no_dhikr").assertExists()
    }

    @Test fun ramadanPlanMarksThirtyDays() {
        rule.setContent { RamadanPlanScreen() }
        rule.onNodeWithTag("ramadan_out").assertTextContains("٠ من ٣٠", substring = true)
        rule.onNodeWithTag("ramadan_day_1").performClick()
        rule.waitForIdle()
        assertEquals(1, UserData.rows("ramadanPlan").size)
        rule.onNodeWithTag("ramadan_out").assertTextContains("١ من ٣٠", substring = true)
        assertTrue(UserData.rows("ramadanPlan").isNotEmpty())
    }
}
