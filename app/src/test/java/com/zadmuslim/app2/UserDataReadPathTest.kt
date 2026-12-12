/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بوابة «بيحفظ ومحدش بيقرا».
 *
 * العيب اللي البوابة اتكتبت عشانه (جرد 2026-12-13 على 41dffad8): ٦٣ شاشة بيانات مستخدم
 * بتفتح وبتخزن، ومفيش ملف واحد برّه ملفات القوالب بيقرا اللي اتخزن. الشاشة كانت بتوعد
 * والمخزن بيسمع، ومحمد مش شايف حاجة.
 *
 * القاعدة: المعرّف يتحسب «موصّل» لما يكون له **نداء قراءة** `UserDataDigest.<دالة>("<id>")`
 * من ملف شاشة (أي ملف في `src/main/java/com/zadmuslim/app2` ما عدا ملفات القوالب نفسها).
 * السقف بينزل مع كل دفعة، ومينفعش يطلع.
 */
class UserDataReadPathTest {
    private val dir = File("src/main/java/com/zadmuslim/app2")

    /** المعرّفات اللي اتوصلت فعلًا — الموجة ١، الدفعة ١. */
    private val wired = setOf("tracker", "salahLog", "sadaqa", "silat", "niyyat")

    /** ملفات القوالب: بتعرض وبتخزن، ومش دليل توصيل. */
    private val templateFiles = setOf("UserData.kt", "UserDataScreens.kt", "UserDataDigest.kt")

    private fun code(f: File): String =
        f.readText().lines()
            .filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }
            .joinToString("\n")

    private fun screensCode(): String =
        dir.listFiles { f -> f.name.endsWith(".kt") }!!
            .filter { it.name !in templateFiles }
            .joinToString("\n") { code(it) }

    @Test fun everyWiredIdIsReadFromAScreenFile() {
        val text = screensCode()
        val missing = wired.filter {
            !Regex("UserDataDigest\\.\\w+\\(\\s*\"" + Regex.escape(it) + "\"").containsMatchIn(text)
        }
        assertEquals("ids stored and never read: $missing", emptyList<String>(), missing)
    }

    @Test fun everyWiredIdIsADeclaredSpec() {
        val declared = UserDataSpecs.ALL.map { it.id }.toSet()
        assertEquals("ids with no spec: ${wired - declared}", emptySet<String>(), wired - declared)
    }

    @Test fun unwiredDoesNotGrow() {
        val all = UserDataSpecs.ALL.map { it.id }.toSet()
        val unwired = all - wired
        println("USERDATA_WIRED=${wired.size} USERDATA_UNWIRED=${unwired.size} UNWIRED_IDS=${unwired.sorted()}")
        assertTrue("unwired grew: ${unwired.size} > $BASELINE_UNWIRED", unwired.size <= BASELINE_UNWIRED)
    }

    // ---------------------------------------------------------------- الحساب النقي

    @Test fun theDayCountsOnlyThatDay() {
        val rows = listOf(UDRow("أ", "", 10), UDRow("ب", "", 10), UDRow("ج", "", 9), UDRow("د", "", 0))
        assertEquals(2, UserDataDigest.onDay(rows, 10))
        assertEquals("اليوم صفر معناه مش مختوم، مش النهاردة", 0, UserDataDigest.onDay(rows, 0))
    }

    @Test fun theStreakCountsConsecutiveDaysAndStopsAtAGap() {
        val rows = listOf(8L, 9L, 10L, 12L).map { UDRow("x", "", it) }
        assertEquals(3, UserDataDigest.streakOf(rows, 10))
        assertEquals("لسه ما سجّلش النهاردة — السلسلة بإمبارح", 3, UserDataDigest.streakOf(rows, 11))
        assertEquals(0, UserDataDigest.streakOf(rows, 14))
        assertEquals(0, UserDataDigest.streakOf(emptyList(), 10))
    }

    @Test fun sinceDaysCountsInsideTheWindowOnly() {
        val rows = listOf(1L, 7L, 10L).map { UDRow("x", "", it) }
        assertEquals(2, UserDataDigest.sinceDaysOf(rows, 7, 10))
        assertEquals(3, UserDataDigest.sinceDaysOf(rows, 30, 10))
        assertEquals(0, UserDataDigest.sinceDaysOf(rows, 0, 10))
    }

    companion object {
        /** السقف: ٦٤ شاشة بيانات − ٥ موصولة. بينزل مع كل دفعة، ومينفعش يطلع. */
        const val BASELINE_UNWIRED = 59
    }
}
