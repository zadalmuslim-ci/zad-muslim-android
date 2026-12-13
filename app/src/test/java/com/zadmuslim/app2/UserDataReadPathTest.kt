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
    private val wired = setOf(
        // الدفعة ١
        "tracker", "salahLog", "sadaqa", "silat", "niyyat",
        // الدفعة ٢
        "goals", "b3Prio", "program", "dates", "health",
        // الدفعة ٣
        "notes", "journal", "ideas", "noteTags", "plans",
        // الدفعة ٤
        "hcards", "cards", "marks", "highs", "myGloss",
        // الدفعة ٥
        "tadabburLog", "imgindex144", "expenses", "debts", "contacts",
        // الدفعة ٦
        "b20Ibadah", "b20Sadaqa", "duanames", "b3Dead", "b20Countdown",
        // الدفعة ٧
        "b2QuoteCard", "b3Cert", "b3Shared", "b3Teacher", "b8Quote",
        // الدفعة ٨
        "iweek", "lifeChart", "spiritDash", "timetrack", "b20Shop",
        // الدفعة ٩
        "ahMarks", "b10vnote", "fontarch", "sharecodes",
        // الدفعة ١٠ — العرض بدون إذن (السلوك النظامي واقف على قرار الصلاحيات)
        "adhkarRem", "b10dnd", "b12Quiet", "b12Elder", "focus", "silence", "saver", "protectionLimits", "meds", "b20Meds",
    )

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

    @Test fun theNextUpcomingSkipsPastAndUndated() {
        val rows = listOf(UDRow("ماضي", "", 5), UDRow("مش مختوم", "", 0), UDRow("بعد بكرة", "", 12), UDRow("النهاردة", "", 10))
        assertEquals("النهاردة", UserDataDigest.nextUpcomingOf(rows, 10)?.title)
        assertEquals("بعد بكرة", UserDataDigest.nextUpcomingOf(rows, 11)?.title)
        assertEquals(null, UserDataDigest.nextUpcomingOf(rows, 13))
    }

    @Test fun sinceDaysCountsInsideTheWindowOnly() {
        val rows = listOf(1L, 7L, 10L).map { UDRow("x", "", it) }
        assertEquals(2, UserDataDigest.sinceDaysOf(rows, 7, 10))
        assertEquals(3, UserDataDigest.sinceDaysOf(rows, 30, 10))
        assertEquals(0, UserDataDigest.sinceDaysOf(rows, 0, 10))
    }

    companion object {
        /** السقف: شاشات بيانات المستخدم − الموصول. بينزل مع كل دفعة، ومينفعش يطلع. */
        const val BASELINE_UNWIRED = 8
    }
}
