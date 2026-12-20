/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.After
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
 * «أضف» والخانة فاضية: الزر **معطّل** وفيه سطر بيقول المطلوب — مش دوسة صامتة.
 *
 * العيب (مقيس 2026-12-13): الفاحص صنّف عشر شاشات بيانات مستخدم `NO_RESPONSE`، والسبب إنه بيدوس
 * بلا ما يكتب نص، والزر كان بيقفل على `if (text.isNotBlank() && save(...))` — يعني بينضغط وما بيحصلش
 * حاجة وبلا أي كلمة للمستخدم. المسار نفسه سليم (الكتابة محمية بـ`UserData.add` Boolean)؛ العيب في
 * إن الصمت مكانش مفهوم.
 *
 * الحالتين في نفس الملف: فاضي ⇒ معطّل + سطر · مكتوب ⇒ شغّال وبيكتب.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class UserDataAddEmptyTest {
    @get:Rule val rule = createComposeRule()
    private val id = "notes"

    @Before fun setUp() {
        App.forget(); App.boot(RuntimeEnvironment.getApplication())
        CryptoStore.failWritesForTest = false
        UserData.put(id, "")
        WriteFaults.reset()
    }

    @After fun tearDown() { CryptoStore.failWritesForTest = false; WriteFaults.reset() }

    private fun screen() {
        val spec = UserDataSpecs.BY_ID[id] ?: error("المعرّف $id مش في السجل")
        rule.setContent { UserDataScreen(spec) }
        rule.waitForIdle()
    }

    @Test fun anEmptyFieldDisablesAddAndSaysWhatIsMissing() {
        screen()
        rule.onNodeWithTag("ud_add_$id").assertIsNotEnabled()
        rule.onNodeWithTag("ud_hint_$id").assertExists()
        // ولو داس على المعطّل، مفيش كتابة ولا صف
        rule.onNodeWithTag("ud_add_$id").performClick()
        rule.waitForIdle()
        assertEquals("الصف اتكتب والخانة فاضية", 0, UserData.rows(id).size)
    }

    @Test fun typingEnablesAddAndTheRowLands() {
        screen()
        rule.onNodeWithTag("ud_input_$id").performTextInput("ملاحظة")
        rule.waitForIdle()
        rule.onNodeWithTag("ud_add_$id").assertIsEnabled()
        rule.onNodeWithTag("ud_hint_$id").assertDoesNotExist()
        rule.onNodeWithTag("ud_add_$id").performClick()
        rule.waitForIdle()
        assertEquals("الصف ما اتكتبش", 1, UserData.rows(id).size)
        assertTrue("اللي اتكتب مش اللي اتكتب في الخانة", UserData.rows(id).first().title == "ملاحظة")
    }
}
