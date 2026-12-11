/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
 * أزرار إزاحة الهجري على الشاشة نفسها: الضغط بيغيّر القيمة المحفوظة **وبيعيد رسم الرقم** (مش بس يتخزن).
 * الافتراضي صفر (الجدول مطابق لإعلان دار الإفتاء — شوف HijriOffsetTest)، والأزرار بتتحرك ±١ لحد ±٢.
 * Robolectric: JVM فقط، ليس جهازًا.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class HijriOffsetUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var app: Context

    @Before fun setUp() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        PrayerSettings.forget(); PrayerSettings.save(app, PrayerSettings.DEFAULT)
        CalSettings.forget()
    }

    @Test fun theOffsetButtonsChangeTheStoredValueAndTheNumberOnScreen() {
        rule.setContent { MaterialTheme { MuezzinScreen() } }
        rule.waitForIdle()
        assertEquals("الافتراضى صفر", 0, CalSettings.get(app))
        rule.onNodeWithTag("hijri_value").assertTextContains("0 يوم")
        rule.onNodeWithTag("hijri_plus").performClick(); rule.waitForIdle()
        assertEquals("+١ بعد +", 1, CalSettings.get(app))
        rule.onNodeWithTag("hijri_value").assertTextContains("1 يوم")
        rule.onNodeWithTag("hijri_minus").performClick(); rule.waitForIdle()
        assertEquals("رجع لصفر", 0, CalSettings.get(app))
        rule.onNodeWithTag("hijri_minus").performClick(); rule.waitForIdle()
        assertEquals("−١ تحت الصفر", -1, CalSettings.get(app))
        rule.onNodeWithTag("hijri_value").assertTextContains("-1 يوم")
        repeat(6) { rule.onNodeWithTag("hijri_plus").performClick(); rule.waitForIdle() }
        assertEquals("بيقصّ عند +٢", 2, CalSettings.get(app))
        rule.onNodeWithTag("hijri_value").assertTextContains("2 يوم")
        rule.onNodeWithTag("hijri_reset").performClick(); rule.waitForIdle()
        assertEquals("الافتراضى", 0, CalSettings.get(app))
        println("HIJRI_BUTTONS_OK stored=" + CalSettings.get(app))
    }
}
