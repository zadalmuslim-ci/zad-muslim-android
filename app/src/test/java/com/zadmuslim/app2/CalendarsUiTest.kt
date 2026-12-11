/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * الشاشة نفسها: أربعة تقويمات ظاهرة بنصها، والهجري محسوب برقم مش فاضى، والعطلات المعلنة بتترسم صفوفًا.
 * ملاحظة: النصوص المتوقعة هنا مكتوبة بياء مفتوحة (ميلادي/هجري/قبطي/مصري) زي الشاشة بالحرف؛ الكتابة بألف مقصورة كانت غلط في التست مش في الواجهة.
 * Robolectric: JVM فقط، ليس جهازًا — ده قياس للـcomposition مش لصورة الشاشة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class CalendarsUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var app: Context

    @Before fun setUp() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        Assets.hijri = TestPaths.asset("hijri.js").readText()
        Assets.holidays = TestPaths.asset("holidays_declared.js").readText()
        CalSettings.forget()
    }

    @Test fun theFourCalendarTypesAreOnScreenWithRealText() {
        rule.setContent { MaterialTheme { CalendarsScreen() } }
        rule.waitForIdle()
        val types = listOf("calendars_g" to "ميلادي", "calendars_h" to "هجري", "calendars_c" to "قبطي", "calendars_e" to "مصري قديم")
        for ((tag, label) in types) rule.onNodeWithTag(tag).assertTextContains(label)
        val hij = Calendars.hijriLabel(Assets.hijri, LocalDate.now(), CalSettings.get(app))
        assertTrue("الهجري محسوب ومش فاضى: $hij", hij.endsWith("هـ") && hij.any { it.isDigit() })
        rule.onNodeWithTag("calendars_h").assertTextContains(hij)
        rule.onNodeWithTag("calendars_hsrc").assertTextContains("دار الإفتاء", substring = true)
        // القبطي والمصري القديم بيرجعوا نص فيه سنة وأرقام، مش فراغ
        val cop = zadcore.Coptic.fromGregorian(LocalDate.now())
        rule.onNodeWithTag("calendars_c").assertTextContains(zadcore.Coptic.monthName(cop[1]), substring = true)
        val egy = zadcore.Egyptian.fromGregorian(LocalDate.now())
        rule.onNodeWithTag("calendars_e").assertTextContains(zadcore.Egyptian.season(egy[1]), substring = true)
        val upToday = Calendars.upcomingDeclared(Assets.holidays, LocalDate.now(), 5)
        println("CAL_UI types=" + types.size + " hijri=" + hij + " coptic=" + zadcore.Coptic.monthName(cop[1]) +
            " egy=" + zadcore.Egyptian.monthName(egy[1]) + " upcoming_today=" + upToday.size)
    }

    @Test fun declaredHolidaysRenderAsRowsOnTheScreen() {
        val day = LocalDate.of(2026, 1, 1)
        val hol = Calendars.upcomingDeclared(Assets.holidays, day, 5)
        assertEquals("من أول ٢٠٢٦ فيه ٥ عطلات معلنة قادمة", 5, hol.size)
        rule.setContent { MaterialTheme { CalendarsScreen(today = day) } }
        rule.waitForIdle()
        rule.onNodeWithTag("calendars").performScrollToNode(hasTestTag("calendars_holh"))
        rule.onNodeWithTag("calendars_holh").assertTextContains("العطلات الرسمية القادمة")
        for (i in hol.indices) {
            rule.onNodeWithTag("calendars").performScrollToNode(hasTestTag("calendars_hol_$i"))
            rule.onNodeWithTag("calendars_hol_$i").assertTextContains(hol[i].name)
        }
        println("CAL_HOL_UI rows=" + hol.size + " first=" + hol[0].name + " declared2026=" + Calendars.declared(Assets.holidays, 2026).days.size)
    }
}
