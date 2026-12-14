/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * «ورد النهاردة» والشعلة على الشاشة الأولى، والسحب لتحت اللي بيجيب ورد يوم جديد.
 *
 * التست ده بيشتغل على [MainActivity] الحقيقية: نفس الشجرة اللي المستخدم بيشوفها، مش نسخة مصغّرة.
 * اللي بيتقاس:
 *  ١. البطاقة والشعلة موجودين في أول شاشة (الرئيسية).
 *  ٢. السحب لتحت بينادى التحديث فعلًا (رقم إصدار [WardDay] بيزيد) — **ونفس اليوم = نفس الورد**.
 *  ٣. بعد ما اليوم يتغيّر، نفس السحب بيجيب **ورد اليوم الجديد** (عنوان اليوم بيتغيّر).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WardRefreshTest {

    companion object {
        @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false }
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun contentReady() {
        WardDay.forget()
        EdgePanel.open.value = false
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        assertTrue(
            "المحتوى ما اتحمّلش: ready=" + Data.ready.value + " failed=" + Data.loadFailed.value,
            Data.ready.value,
        )
        CorpusImport.skipped = true
        try { rule.waitUntil(UiWait.CAP_MS) { Packs.ready } } catch (e: Throwable) { }
        rule.waitForIdle()
    }

    @After fun cleanup() {
        WardDay.forget()
        EdgePanel.open.value = false
    }

    /** نص عقدة بالتاج — أول نص في الـsemantics. */
    private fun textOf(tag: String): String =
        rule.onNodeWithTag(tag).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)
            ?.joinToString(" ") { it.text } ?: ""

    /** سحب لتحت من أول القائمة — نفس المسافة اللي المستخدم بيعملها. */
    private fun pullDown() {
        rule.onNodeWithTag("home_scroller").performTouchInput {
            down(Offset(centerX, top + 10f))
            moveBy(Offset(0f, 150f))
            moveBy(Offset(0f, 150f))
            moveBy(Offset(0f, 150f))
            moveBy(Offset(0f, 150f))
            up()
        }
        rule.waitForIdle()
    }

    @Test fun theStreakAndTheWardCardAreOnTheFirstScreen() {
        rule.onNodeWithTag("ward_card").assertExists()
        rule.onNodeWithTag("ward_streak").assertExists()
        rule.onNodeWithTag("ward_streak_count").assertExists()
        rule.onNodeWithTag("ward_day").assertExists()
        rule.onNodeWithTag("ward_detail").assertExists()
        // الشعلة بتظهر برقم عربي — مش صفر إنجليزي ولا رقم مخترع.
        val n = textOf("ward_streak_count")
        assertTrue("رقم الشعلة مش عربي: " + n, n.isNotEmpty() && n.all { it in '\u0660'..'\u0669' })
    }

    @Test fun pullToRefreshOnTheSameDayKeepsTheSameWard() {
        val before = textOf("ward_day")
        val v0 = WardDay.version.intValue
        pullDown()
        rule.waitUntil(UiWait.CAP_MS) { WardDay.version.intValue > v0 }
        assertEquals("نفس اليوم: الورد ما اتغيّرش", before, textOf("ward_day"))
    }

    @Test fun pullToRefreshRevealsTheNewDayAfterTheDayChanged() {
        val before = textOf("ward_day")
        WardDay.testDay = WardDay.today() + 1
        val v0 = WardDay.version.intValue
        pullDown()
        rule.waitUntil(UiWait.CAP_MS) { WardDay.version.intValue > v0 }
        rule.waitUntil(UiWait.CAP_MS) { textOf("ward_day") != before }
        assertNotEquals("اليوم اتغيّر والورد فضل زي ما هو", before, textOf("ward_day"))
    }
}
