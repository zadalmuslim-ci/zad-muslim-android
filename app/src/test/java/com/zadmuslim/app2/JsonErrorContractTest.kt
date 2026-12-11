package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import zadcore.Json
import zadcore.JsonError

/**
 * R25 — عقد الخطأ في `zadcore.Json`.
 *
 * ٢٣ مدخل مشوّه كانوا بيرموا `StringIndexOutOfBoundsException` (١٣) أو `NumberFormatException` (١٠)
 * بدل `JsonError`. التست ده بيغذّي **نفس الـ١٢ مدخل** (كل واحد بيتنادى بـ`parse()` وبـ`parsePrefix()`
 * = ٢٤ نداء، منهم ٢٣ استثناء) وبيشترط: `JsonError` بس، وأي استثناء تاني = فشل.
 */
class JsonErrorContractTest {

    /** المداخل اللي كانت بتفجّر البارسر، بنفس البايتات. */
    private val badInputs = listOf(
        "[" to "[",
        "{" to "{",
        "{\"a\"" to "{\"a\"",
        "{\"a\":1" to "{\"a\":1",
        "[1" to "[1",
        "نص بينتهي بشرطة مائلة" to "\"a\\",
        "هروب \\u مقطوع" to "\"\\u12\"",
        "هروب \\u مش hex" to "\"\\uZZZZ\"",
        "ناقص لوحده" to "-",
        "أس بلا أرقام" to "1e",
        "شرطة في الآخر" to "1-",
        "1e+" to "1e+"
    )

    @Test
    fun everyMalformedInputRaisesJsonErrorOnly() {
        var checked = 0
        for ((label, text) in badInputs) {
            for (prefix in listOf(false, true)) {
                val how = if (prefix) "parsePrefix" else "parse"
                val thrown: Throwable? = try {
                    if (prefix) Json(text).parsePrefix() else Json(text).parse()
                    null
                } catch (t: Throwable) {
                    t
                }
                checked++
                if (thrown == null) {
                    fail("المدخل <$label> عبر $how رجّع قيمة بدل ما يرفض")
                }
                assertTrue(
                    "المدخل <$label> عبر $how رمى ${thrown!!.javaClass.simpleName} مش JsonError",
                    thrown is JsonError
                )
            }
        }
        assertEquals("عدد النداءات المفحوصة", 24, checked)
    }

    /** ٢٣ استثناء في الأصل: التأكيد إنهم اتحوّلوا كلهم، مش جزء منهم. */
    @Test
    fun twentyThreeFormerCrashingCallsAreNowJsonError() {
        var crashed = 0
        for ((_, text) in badInputs) {
            for (prefix in listOf(false, true)) {
                try {
                    if (prefix) Json(text).parsePrefix() else Json(text).parse()
                } catch (e: JsonError) {
                    crashed++
                } catch (t: Throwable) {
                    fail("لسه بيطلع ${t.javaClass.simpleName} على <$text>")
                }
            }
        }
        assertEquals("عدد النداءات اللي بترفض بـJsonError", 24, crashed)
    }

    /** المدخل السليم لازم يفضل شغّال — الإصلاح مش بإغلاق البارسر. */
    @Test
    fun validInputStillParses() {
        val v = Json("""{"a":[1,2.5,-3,true,null,"x\u0041"]}""").parse() as Map<*, *>
        val a = v["a"] as List<*>
        assertEquals(1.0, a[0] as Double, 0.0)
        assertEquals(2.5, a[1] as Double, 0.0)
        assertEquals(-3.0, a[2] as Double, 0.0)
        assertEquals(true, a[3])
        assertEquals(null, a[4])
        assertEquals("xA", a[5])
    }
}
