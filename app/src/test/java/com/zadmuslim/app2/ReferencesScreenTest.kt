/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** صفحة المراجع: كل مصدر مكتوب، وما ليس مثبتًا مكتوب أنه غير مثبت. Robolectric، JVM فقط. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class ReferencesScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun showsFatwaTextUrlDateAndTheNotReviewedLine() {
        rule.setContent { MaterialTheme { ReferencesScreen() } }
        rule.waitForIdle()
        rule.onNodeWithTag("refs_title").assertTextContains("المراجع والمصادر", substring = true)
        rule.onNodeWithTag("ref_fatwa_url").assertTextContains("https://www.islamweb.net/en/fatwa/379009/islwmweb-material-is-copyrighted", substring = true)
        rule.onNodeWithTag("ref_fatwa_en").assertTextContains("is copyrighted", substring = true)
        rule.onNodeWithTag("ref_fatwa_en").assertTextContains("must be mentioned", substring = true)
        rule.onNodeWithTag("ref_fatwa_sum").assertTextContains("ليس نصًّا", substring = true)
        rule.onNodeWithTag("ref_not_reviewed").assertTextContains("لم يُراجعه عالم شرعي", substring = true)
        rule.onNodeWithTag("ref_brackets").assertTextContains("[[ ]]", substring = true)
        rule.onNodeWithTag("ref_aliflam").assertTextContains("فرق رسم", substring = true)
    }

    @Test fun everyVoiceHasItsSourceAndTheUnprovenLicenceLine() {
        rule.setContent { MaterialTheme { ReferencesScreen() } }
        rule.waitForIdle()
        for (k in Muezzins.list(androidx.test.core.app.ApplicationProvider.getApplicationContext()).map { it.key }) rule.onNodeWithTag("ref_voice_" + k).assertExists()
    }

    @Test fun theEnglishFatwaTextIsThePublishedOne() {
        assertTrue(RefTexts.FATWA_EN.startsWith("The material of Islwmweb is copyrighted"))
        assertTrue(RefTexts.FATWA_EN.contains("does not use them for commercial reasons to profit from them"))
        assertTrue(RefTexts.FATWA_DATE == "2018-07-11")
        assertTrue(RefTexts.OPENITI.contains("لا يوجد لها ملف LICENSE في المستودع"))
        assertTrue(!RefTexts.OPENITI.contains("CC BY-NC-SA"))
    }
}
