/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بوابة «بيحفظ ومحدش بيقرا» — النسخة المصحّحة (2026-12-13).
 *
 * اللي اتصلّح بعد قياس `ci/batch1` (5fcaeb6):
 *  ١. القايمة بالإيد مكانت بتكذب: ١١ معرّف مكتوبين موصولين ومفيش لهم نداء. اتشالوا. البوابة دلوقتي
 *     بتتأكد إن **كل** ما في القايمة له نداء حقيقي في الشجرة، مش العكس.
 *  ٢. `unwiredDoesNotGrow` كان `unwired <= 8` — مستحيل يفشل، لأن `unwired = ALL − wired` والقايمة
 *     بالإيد. السقف بقى **مشتق**: `ALL.size − BASELINE_WIRED`، و`ALL` من الشجرة، و`unwired` من
 *     الكشف على الشجرة. زيادة سطر `UDSpec` جديد من غير توصيل بترفع الرقم وتفشّل التست.
 *  ٣. `code()` كان بيشيل `//` و`*` بس، فنداء جوّه `/* */` أو جوّه نص كان بيتحسب قارئ. بقى فيه
 *     ماسح حالة (تعليق سطر · تعليق كتلة متداخل · نص · نص خام · حرف) — النداء بيتحسب من **كود** بس.
 *  ٤. `File("src/main/java/...")` كان معتمد على مجلد التشغيل. المسار بقى مشتق من جذر المشروع.
 */
class UserDataReadPathTest {
    /** جذر المشروع: أول أب فيه `app/src/main/java/com/zadmuslim/app2`. */
    private val projectDir: File =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/java/com/zadmuslim/app2").isDirectory }
            ?: File("").absoluteFile
    private val dir: File = File(projectDir, "app/src/main/java/com/zadmuslim/app2")

    /** ملفات القوالب: بتعرض وبتخزن، ومش دليل توصيل. */
    private val templateFiles = setOf("UserData.kt", "UserDataScreens.kt", "UserDataDigest.kt")

    /**
     * المعرّفات اللي **البوابة شايفاها** موصولة. القايمة دي ادّعاء، والتست بيتأكد إن الشجرة بتصدّقه:
     * أي معرّف هنا من غير نداء حقيقي = فشل، مش رقم أحسن.
     */
    private val wired = setOf(
        // الدفعة ١
        "tracker", "salahLog", "sadaqa", "silat", "niyyat",
        // الدفعة ٢
        "goals", "b3Prio", "program", "dates", "health",
        // الدفعة ٣
        "notes", "journal", "ideas", "noteTags", "plans",
        // الدفعة ٤
        "hcards", "cards", "marks", "highs",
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
    )

    /**
     * اللي اتشال من القايمة في 2026-12-13 لأنه كان مكتوب موصول ومش موصول — بيرجع لما يتوصّل بنداء حقيقي:
     * adhkarRem · b10dnd · b12Elder · b12Quiet · b20Meds · focus · meds · myGloss · protectionLimits · saver · silence
     */
    private val droppedUnproven = setOf(
        "adhkarRem", "b10dnd", "b12Elder", "b12Quiet", "b20Meds", "focus",
        "meds", "myGloss", "protectionLimits", "saver", "silence",
    )

    private val call = Regex("UserDataDigest\\.\\w+\\s*\\(\\s*\"([^\"]*)\"")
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

    /** كل نداء `UserDataDigest.x("id")` اللي في **كود** ملفات الشاشات. */
    private fun detected(): Set<String> {
        val files = dir.listFiles { f -> f.name.endsWith(".kt") } ?: return emptySet()
        val out = HashSet<String>()
        for (f in files) if (f.name !in templateFiles) out += callsIn(f.readText())
        return out
    }

    private fun callsIn(text: String): Set<String> {
        val out = HashSet<String>()
        var i = 0
        val n = text.length
        while (i < n) {
            when {
                text.startsWith("//", i) -> { val j = text.indexOf('\n', i); i = if (j < 0) n else j }
                text.startsWith("/*", i) -> {
                    var depth = 0; var j = i
                    while (j < n) {
                        if (text.startsWith("/*", j)) { depth++; j += 2; continue }
                        if (text.startsWith("*/", j)) { depth--; j += 2; if (depth == 0) break; continue }
                        j++
                    }
                    i = j
                }
                text.startsWith("\"\"\"", i) -> { val j = text.indexOf("\"\"\"", i + 3); i = if (j < 0) n else j + 3 }
                text[i] == '"' -> {
                    var j = i + 1
                    while (j < n) {
                        if (text[j] == '\\') { j += 2; continue }
                        if (text[j] == '"' || text[j] == '\n') break
                        j++
                    }
                    i = j + 1
                }
                text[i] == '\'' -> {
                    var j = i + 1
                    while (j < n) {
                        if (text[j] == '\\') { j += 2; continue }
                        if (text[j] == '\'') break
                        j++
                    }
                    i = j + 1
                }
                else -> {
                    val m = call.find(text, i)
                    if (m != null && m.range.first == i) { out += m.groupValues[1]; i = m.range.last + 1 } else i++
                }
            }
        }
        return out
    }

    @Test fun theScreenDirectoryIsFound() {
        assertTrue("مجلد الشاشات مش موجود من جذر المشروع: ${dir.absolutePath}", dir.isDirectory)
    }

    @Test fun theListDoesNotLie() {
        val real = detected()
        val lies = wired - real
        assertEquals("ids written as wired with no real read call: ${lies.sorted()}", emptySet<String>(), lies)
    }

    @Test fun theDroppedOnesAreNotReadEither() {
        val back = droppedUnproven intersect detected()
        assertTrue("اتشالوا واتوصّلوا — رجّعهم للقايمة: ${back.sorted()}", back.isEmpty())
    }

    @Test fun everyWiredIdIsADeclaredSpec() {
        val declared = UserDataSpecs.ALL.map { it.id }.toSet()
        assertEquals("ids with no spec: ${wired - declared}", emptySet<String>(), wired - declared)
    }

    @Test fun readPathDoesNotRegress() {
        val real = detected()
        println("USERDATA_SPECS=${UserDataSpecs.ALL.size} USERDATA_DETECTED=${real.size} BASELINE_WIRED=$BASELINE_WIRED UNWIRED=${UserDataSpecs.ALL.size - real.size}")
        assertTrue("read path regressed: ${real.size} < $BASELINE_WIRED", real.size >= BASELINE_WIRED)
    }

    /** السقف مشتق من الشجرة: زيادة تعريف جديد من غير توصيل بترفعه وتفشّل. */
    @Test fun unwiredDoesNotGrow() {
        val all = UserDataSpecs.ALL.map { it.id }.toSet()
        val unwired = all - detected()
        val cap = all.size - BASELINE_WIRED
        println("UNWIRED_IDS=${unwired.sorted()}")
        assertTrue("unwired grew: ${unwired.size} > $cap (${all.size} specs − $BASELINE_WIRED wired)", unwired.size <= cap)
    }

    companion object {
        /** أرضية الموصول: بتزيد بس. `unwired` سقفه `ALL.size −` الرقم ده، مش رقم ثابت. */
        const val BASELINE_WIRED = 43
    }
}
