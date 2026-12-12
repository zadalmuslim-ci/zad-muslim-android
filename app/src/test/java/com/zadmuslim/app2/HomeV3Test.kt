/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.ExperimentalTestApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * الرئيسية الجديدة: **سلوك مش صورة**. كل رقم على الشاشة بيتقارن بمصدره، والحالات الخمسة اللي أمر بيها
 * المالك (قبل الفجر · بين صلاتين · بعد العشاء) بتتثبت بلحظة مثبّتة، مش بساعة الجهاز.
 *
 * Robolectric: JVM، مش جهاز. اللي **مش** مقيس هنا: زمن الإطار على جهاز حقيقي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class HomeV3Test {

    @get:Rule val rule = createComposeRule()
    private val ctx get() = RuntimeEnvironment.getApplication()

    /** قبل الفجر: اللي جاي هو الفجر، والعدّاد موجَب. */
    @Test fun beforeFajrTheNextPrayerIsFajr() {
        val s = buildHomeV3(ctx, nowOverride = 4 * 60)
        assertEquals("next must be fajr", 0, s.nextIdx)
        assertTrue("remaining must be positive", s.remainingMin > 0)
        assertFalse("engine must have produced six times", s.times.all { it == "—" })
        println("HOMEV3_BEFORE_FAJR next=${s.names[s.nextIdx]} remaining=${s.remainingMin}")
    }

    /** بين الظهر والعصر: اللي جاي هو العصر. */
    @Test fun betweenDhuhrAndAsrTheNextPrayerIsAsr() {
        val s = buildHomeV3(ctx, nowOverride = 13 * 60)
        assertEquals("next must be asr", 3, s.nextIdx)
        assertTrue("progress must be inside the bar", s.frac in 0f..1f)
        println("HOMEV3_BETWEEN next=${s.names[s.nextIdx]} frac=${s.frac}")
    }

    /** بعد العشاء: اللي جاي فجر بكرة — مش «غير متاحة». */
    @Test fun afterIshaTheNextPrayerIsTomorrowsFajr() {
        val s = buildHomeV3(ctx, nowOverride = 23 * 60)
        assertEquals("next must be fajr", 0, s.nextIdx)
        assertFalse("must not fall back to unavailable", s.failed)
        println("HOMEV3_AFTER_ISHA next=${s.names[s.nextIdx]} remaining=${s.remainingMin}")
    }

    /** الأرقام المعروضة = أرقام المحرك نفسه، مش حساب تاني ولا نص مكتوب. */
    @Test fun everyDisplayedTimeComesFromTheEngine() {
        val s = buildHomeV3(ctx, nowOverride = 13 * 60)
        val set = PrayerSettings.load(ctx)
        val t = zadcore.PrayerCalc.computeTimes(2026, 12, 12, set.lat, set.lng, 2.0, set.method)
        val keys = listOf("fajr", "shurouq", "dhuhr", "asr", "maghrib", "isha")
        for ((i, k) in keys.withIndex()) {
            val h = t[k] ?: continue
            val mins = ((Math.ceil(h * 60.0 - 1e-9).toInt() % 1440) + 1440) % 1440
            val hh = mins / 60; val h12 = if (hh == 0) 12 else if (hh > 12) hh - 12 else hh
            val mm = mins % 60
            val digits = "٠١٢٣٤٥٦٧٨٩"
            val expect = "$h12:${if (mm < 10) "0$mm" else "$mm"}".map { if (it in '0'..'9') digits[it - '0'] else it }.joinToString("")
            assertEquals("time $k must equal the engine", expect, s.times[i])
        }
        println("HOMEV3_ENGINE times=${s.times}")
    }

    /** الشاشة بترسم الحالة زي ما هي، وكل زرار بينادي شاشته. */
    @Test fun screenRendersTheStateAndEachButtonOpensItsScreen() {
        val s = buildHomeV3(ctx, nowOverride = 13 * 60)
        val opened = ArrayList<String>()
        rule.setContent { HomeV3(s) { opened.add(it) } }
        rule.onNodeWithTag("home_line").assertIsDisplayed()
        rule.onNodeWithTag("home_times").assertIsDisplayed()
        rule.onNodeWithTag("home_remaining").assertIsDisplayed()
        for (id in listOf("hisn", "prayer", "quran")) {
            rule.onNodeWithTag("home_$id").assertIsDisplayed().performClick()
        }
        assertEquals("each button must open its own screen", listOf("hisn", "prayer", "quran"), opened)
        println("HOMEV3_BUTTONS=$opened")
    }

    /** الزراير الفيزيائية: أسهم تنقّل، ENTER يفتح، MENU يفتح الإعدادات. */
    @OptIn(ExperimentalTestApi::class)
    @Test fun hardwareKeysNavigateAndOpen() {
        val s = buildHomeV3(ctx, nowOverride = 13 * 60)
        val opened = ArrayList<String>()
        rule.setContent { HomeV3(s) { opened.add(it) } }
        rule.onNodeWithTag("home_line").performKeyInput { pressKey(androidx.compose.ui.input.key.Key.DirectionRight) }
        rule.onNodeWithTag("home_line").performKeyInput { pressKey(androidx.compose.ui.input.key.Key.Enter) }
        rule.onNodeWithTag("home_line").performKeyInput { pressKey(androidx.compose.ui.input.key.Key.Menu) }
        assertEquals("hardware keys must open quran then settings", listOf("quran", "settings"), opened)
        println("HOMEV3_KEYS=$opened")
    }
}
