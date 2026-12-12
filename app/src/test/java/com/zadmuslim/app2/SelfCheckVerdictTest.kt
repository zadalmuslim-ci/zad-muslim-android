/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * جملة «الفحص الشامل»: أربعة أرقام، كلها من [SelfCheck.Result]، ومفيش «تم» بلا الأرقام.
 *
 * التست دي دالة نقية على نتيجة المحرك، فمابتشغّلش فحص ولا محاكي: اللي بتقيسه هو إن الشاشة
 * بتقول الحقيقة اللي المحرك رجّعها، وإنها مابتخترعش رقم ولا بتقول «تم».
 */
class SelfCheckVerdictTest {

    private fun res(
        cycles: Int = 30,
        passed: Int = 30,
        failed: Int = 0,
        repaired: Int = 0,
        done: Int = cycles,
        cancelled: Boolean = false,
    ) = SelfCheck.Result(
        cycles = cycles,
        passedCycles = passed,
        checks = 100,
        failed = failed,
        ms = 1,
        firstFailures = emptyList(),
        repaired = repaired,
        cancelled = cancelled,
        done = done,
    )

    @Test fun theFourNumbersAreAllInTheSentence() {
        val line = SelfCheckVerdict.line(res(cycles = 30, passed = 28, failed = 5, repaired = 1))
        // كل رقم بالمصدر بتاعه، بالأرقام العربية زي باقي الشاشة.
        assertTrue("عدد الدورات مش في الجملة: $line", line.contains(ar(30)))
        assertTrue("الدورات السليمة مش في الجملة: $line", line.contains(ar(28)))
        assertTrue("الدورات اللي فيها عيب مش في الجملة: $line", line.contains(ar(2)))
        assertTrue("عدد الملفات اللي اتصلحت مش في الجملة: $line", line.contains("إصلاح " + ar(1)))
        assertTrue("عدد الفحوص اللي فشلت مش في الجملة: $line", line.contains("فشل " + ar(5)))
        // وحدات صريحة: ملف وفحص، مش «اتصلح ١ من ٢» اللي بيخلط ملفات بدورات.
        assertTrue("وحدة الملف مش مكتوبة: $line", line.contains("ملف"))
        assertTrue("وحدة الفحص مش مكتوبة: $line", line.contains("فحوص"))
    }

    @Test fun aCleanRunStillShowsZeros() {
        val line = SelfCheckVerdict.line(res(cycles = 30, passed = 30, failed = 0, repaired = 0))
        assertTrue("صفر العيوب مش ظاهر: $line", line.contains(ar(0) + " فيها عيب"))
        assertTrue("صفر الإصلاح مش ظاهر: $line", line.contains("إصلاح " + ar(0)))
        assertTrue("صفر الفشل مش ظاهر: $line", line.contains("فشل " + ar(0)))
    }

    @Test fun aStoppedRunSaysWhereItStopped() {
        val line = SelfCheckVerdict.line(res(cycles = 30, passed = 12, done = 12, cancelled = true))
        assertTrue("مكان التوقف مش مكتوب: $line", line.contains("اتوقف عند الدورة " + ar(12)))
        // وميقولش إنه كمّل ٣٠ دورة.
        assertTrue("بيقول إنه عدّى ٣٠ سليمة وهو وقف عند ١٢: $line", !line.contains(ar(30) + " سليمة"))
    }

    @Test fun theNumbersComeFromTheResultNotFromTyping() {
        val a = SelfCheckVerdict.line(res(cycles = 30, passed = 29))
        val b = SelfCheckVerdict.line(res(cycles = 30, passed = 27))
        assertNotEquals("الجملة واحدة لنتيجتين مختلفتين: $a", a, b)
        val c = SelfCheckVerdict.line(res(cycles = 12, passed = 12))
        assertTrue("عدد الدورات مش متغيّر مع المدخل: $c", c.contains(ar(12)))
    }

    @Test fun theSentenceNeverClaimsDoneWithoutNumbers() {
        val line = SelfCheckVerdict.line(res(cycles = 30, passed = 30, failed = 7))
        assertFalse("الجملة بتقول «تم»: $line", line.contains("تم"))
    }
}
