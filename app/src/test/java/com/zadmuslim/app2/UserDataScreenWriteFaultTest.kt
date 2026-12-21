/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextEquals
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
 * الشاشة نفسها: «الحفظ اللي فشل بيتقال للمستخدم، والعنصر مش بيتعرض كأنه اتحفظ».
 *
 * ده الاختبار اللي كان مستحيل يعدّي قبل الإصلاح: `UserData.add` مكانتش بترجّع حاجة، فالشاشة كانت
 * بتفضّي الخانة وتعمل tick وتستنى — والمخزن رافض. دلوقتي: رسالة + زرار «أعد المحاولة» + الصف مش
 * في القايمة (لأن القايمة بتتقري من المخزن بعد كل كتابة).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UserDataScreenWriteFaultTest {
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

    @Test fun theScreenSaysTheSaveFailedAndOffersRetry() {
        CryptoStore.failWritesForTest = true
        screen()
        rule.onNodeWithTag("ud_input_$id").performTextInput("ورد الصباح")
        rule.onNodeWithTag("ud_add_$id").performClick()
        rule.waitForIdle()
        // المستخدم شاف رسالة
        rule.onNodeWithTag("ud_note_$id").assertTextEquals(SaveNote.FAILED)
        // ومعاه زرار يعيد المحاولة
        rule.onNodeWithTag("ud_retry_$id").assertExists()
        // والعنصر مش في المخزن ولا في القايمة
        assertTrue("العنصر ما اتحفظش", UserData.rows(id).isEmpty())
        rule.onNodeWithTag("ud_list_$id").assertDoesNotExist()
    }

    @Test fun retryAfterTheStoreComesBackSavesTheSameItem() {
        CryptoStore.failWritesForTest = true
        screen()
        rule.onNodeWithTag("ud_input_$id").performTextInput("ورد المساء")
        rule.onNodeWithTag("ud_add_$id").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ud_note_$id").assertExists()

        CryptoStore.failWritesForTest = false
        rule.onNodeWithTag("ud_retry_$id").performClick()
        rule.waitForIdle()
        // اتخزن فعلًا
        assertEquals(1, UserData.rows(id).size)
        assertEquals("ورد المساء", UserData.rows(id)[0].title)
        // والرسالة اختفت، والقايمة ظهرت
        rule.onNodeWithTag("ud_note_$id").assertDoesNotExist()
        rule.onNodeWithTag("ud_list_$id").assertExists()
    }

    @Test fun aSuccessfulSaveClearsTheFieldAndShowsTheRow() {
        screen()
        rule.onNodeWithTag("ud_input_$id").performTextInput("ذكر الصباح")
        rule.onNodeWithTag("ud_add_$id").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("ud_note_$id").assertDoesNotExist()
        rule.onNodeWithTag("ud_retry_$id").assertDoesNotExist()
        assertEquals(1, UserData.rows(id).size)
        assertEquals(0, WriteFaults.count)
    }
}
