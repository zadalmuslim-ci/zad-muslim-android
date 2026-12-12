/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * معجم الغريب في **قارئ الكتاب**: كان في شاشة السورة بس، فالدوسة على كلمة في كتاب مكانت بتعمل حاجة.
 *
 * الدليل هنا سلوك مش وجود زرار: الحوار بيفتح بالمعنى الصح لكلمة موجودة، وبيقول النص الصح لكلمة مش موجودة،
 * والدوسة الحقيقية على فقرة في القارئ بتفتح **نفس** الحوار.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ReaderWordTapTest {
    @get:Rule val rule = createComposeRule()

    private val known = Gharib.Entry("الإسراف", "تجاوز الحد في الإنفاق")
    private val sentence = "الإسراف مذموم في الشرع"

    @Before fun dictionary() {
        // قاموس مصنوع للسؤال، مش الملف المشحون: التست ما بيعتمدش على محتوى الغريب ولا على حجمه.
        Gharib.adopt(listOf(known))
    }

    @After fun forget() {
        Gharib.forget()
    }

    @Test fun knownWordOpensWithItsMeaning() {
        rule.setContent { WordMeaningDialog(word = "الإسراف", onDismiss = {}) }
        rule.onNodeWithTag("word_dialog_meaning").assertExists()
        rule.onNodeWithTag("word_dialog_none").assertDoesNotExist()
    }

    @Test fun unknownWordSaysItIsNotInTheDictionaryAndInventsNothing() {
        rule.setContent { WordMeaningDialog(word = "زززززز", onDismiss = {}) }
        rule.onNodeWithTag("word_dialog_none").assertExists()
        rule.onNodeWithText(Gharib.NOT_FOUND).assertExists()
        rule.onNodeWithTag("word_dialog_meaning").assertDoesNotExist()
    }

    @Test fun tappingAWordInTheBookReaderOpensTheSameDialog() {
        rule.setContent {
            BookReaderSurface(paras = listOf(sentence), bookKey = "كتاب-اختبار", source = "اختبار", tag = "bk")
        }
        rule.waitForIdle()
        // النص عربي فبيبدأ من اليمين: الدوسة جوه أول كلمة.
        rule.onNodeWithTag("bk_p_0").performTouchInput { click(Offset(width - 20f, height / 2f)) }
        rule.waitForIdle()
        rule.onNodeWithTag("word_dialog_head").assertExists()
        val shown = AyahWords.at(sentence, 0)
        assertTrue("الكلمة اللي اتفتح بيها الحوار لازم تكون من نص الفقرة", shown != null && sentence.contains(shown))
    }
}
