/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * كان `fun main()` مش تست — G119 مسكته: ملف باسم Test ومش بيتشغّل في البناء، فكان بيعدّي
 * من غير ما يقيس حاجة. الحالات نفسها اللي كانت في الدريفر، بس كل واحدة بترمي BJsonError
 * أو تفشل التست.
 */
class BJsonContractTest {

    /** مدخل مقطوع أو تالف: لازم BJsonError بس، مش أي استثناء تاني. */
    private val broken = listOf(
        "[" to "[",
        "{" to "{",
        "{\"a\"" to "{\"a\"",
        "{\"a\":1" to "{\"a\":1",
        "[1" to "[1",
        "string ends in backslash" to "\"a\\",
        "truncated \\u" to "\"\\u12\"",
        "non-hex \\u" to "\"\\uZZZZ\"",
        "bare minus" to "-",
        "exponent no digits" to "1e",
        "trailing minus" to "1-",
        "1e+" to "1e+",
        "deep nesting 5000" to "[".repeat(5000),
        "control char in string" to "\"a\u0001b\"",
    )

    @Test fun everyBrokenInputRaisesBJsonErrorAndNothingElse() {
        val wrong = mutableListOf<String>()
        for ((label, s) in broken) {
            try {
                BJson.parse(s)
                wrong += "$label: parsed instead of failing"
            } catch (e: BJsonError) {
                // المتوقع
            } catch (e: Throwable) {
                wrong += "$label: ${e.javaClass.simpleName} instead of BJsonError"
            }
        }
        assertTrue("مداخل مقطوعة عدّت أو رمت استثناء غلط: $wrong", wrong.isEmpty())
    }

    @Test fun theBrokenSetIsNotSilentlyEmpty() {
        assertEquals(14, broken.size)
    }

    @Test fun aValidValueStillParses() {
        assertEquals(5, BJson.parse("5"))
    }
}
