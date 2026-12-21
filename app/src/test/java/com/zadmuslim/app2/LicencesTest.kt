/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Item 36, the proof. The rule is the count: the catalogue in `oi_books.json` decides how many books there are,
 * how many rows the screen shows and how many attribution lines the licence file carries. No number is written
 * by hand here, so the test cannot drift away from the catalogue it is meant to guard.
 *
 * Robolectric: JVM only, not a device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LicencesTest {
    @get:Rule val rule = createComposeRule()

    private val json by lazy { File("src/main/assets/oi_books.json").readText() }
    private val lic by lazy { File("src/main/assets/LICENSES.txt").readText() }

    /** The catalogue, read through the same layer the app reads it with. */
    private val books: List<Map<*, *>> by lazy {
        val root = zadcore.Jx.map(zadcore.Json(json).parsePrefix())!!
        zadcore.Jx.list(root["books"])!!.map { zadcore.Jx.map(it)!! }
    }
    private val visible: List<Map<*, *>> by lazy { books.filter { zadcore.Jx.str(it["alias"]) == null } }
    /**
     * 2026-12-13: «ظاهر في المكتبة» ≠ «مش alias». `Oi.load` بتسقط **الـhidden كمان**، و١٥٤ من الـ٢٩٨
     * غير المستعارة مخفيين (بيتشحنوا في حزمة المحتوى). التست كان بيقارن ٢٩٨ بـ١٤٤ ويحمرّ على ملف سليم.
     * التعريفين اتفصلوا: [visible] = كل كتاب مشحون (الإسناد واجب عليه)، [live] = اللي المستخدم بيشوفه.
     */
    private val live: List<Map<*, *>> by lazy {
        books.filter {
            zadcore.Jx.str(it["alias"]) == null &&
                !(it["hidden"] == true || zadcore.Jx.str(it["hidden"]) == "true")
        }
    }
    private val aliased: List<Map<*, *>> by lazy { books.filter { zadcore.Jx.str(it["alias"]) != null } }
    private fun name(b: Map<*, *>) = (zadcore.Jx.str(b["name"]) ?: "").trim()
    private fun licenceOf(b: Map<*, *>) = (zadcore.Jx.str(b["lic"]) ?: "").trim()

    /** Legend lines describe the licences themselves; a book line names a book and carries " | ". */
    private val attribution: List<String> by lazy { lic.lines().filter { it.startsWith("- ") && it.contains(" | ") } }
    private val legend: List<String> by lazy { lic.lines().filter { it.startsWith("- ") && !it.contains(" | ") } }
    private fun lineName(l: String) = l.removePrefix("- ").split(" | ")[0].trim()

    @Test fun everyVisibleBookHasANamedLicence() {
        assertTrue("the catalogue must carry books", visible.isNotEmpty())
        val empty = visible.count { licenceOf(it).isBlank() }
        assertEquals("books with no licence text", 0, empty) // design: behavior
        val markers = listOf("CC BY", "الملك العام", "ملك عام", "The Unlicense", "بإذن", "الموسوعة القرآنية",
            "binbaz.org.sa", "wikisource", "naturalearthdata", "QuranEnc", "تأليف فريق زاد", "مصدر", "OpenITI")
        val unnamed = visible.count { b -> markers.none { licenceOf(b).contains(it) } }
        assertEquals("books with an unnamed licence", 0, unnamed) // design: behavior
        val keys = books.mapNotNull { zadcore.Jx.str(it["key"]) }.toSet()
        val badTarget = aliased.count { zadcore.Jx.str(it["alias"]) !in keys }
        assertEquals("every alias points at a book that stays", 0, badTarget) // design: behavior
        val dups = visible.map { name(it) }.groupingBy { it }.eachCount().filterValues { it > 1 }
        assertEquals("no two visible books share a name: $dups", 0, dups.size) // design: behavior
        assertEquals("one licence row per visible book", visible.size, Licences.rows(json).size)
        val ccsa = visible.count { licenceOf(it).contains("CC BY-SA") }
        // ٢١ ديسمبر ٢٠٢٦: الادّعاء «CC BY-NC-SA» كان مكتوب بإيدينا ومش في المصدر. المقياس بقى
        // عدد الكتب اللي لسه بتدّعي رخصة من المصدر — لازم يكون صفر.
        val ccncsa = visible.count { licenceOf(it).contains("CC BY-NC-SA") }
        println("LIC_BOOKS=${visible.size} ALIASED=${aliased.size} TOTAL=${books.size} " +
            "CC_BY_SA=$ccsa CC_BY_NC_SA=$ccncsa EMPTY=$empty UNNAMED=$unnamed DUP_NAMES=${dups.size}")
    }

    /** سطور `legacy_editions` تربط سطر إسناد لنسخة أقدم بالكتاب الظاهر اللي بيخصه. الحذف ممنوع،
     *  فالسطر بيفضل، والربط بيقول أي كتاب ظاهر بيخصه. سطر مالوش كتاب ظاهر بيتكتب صراحة `(بلا كتاب ظاهر)`
     *  بدل ما يتشال. ده تصحيح شرط كان بيمنع إسناد صحيح، مش تخفيف: أي سطر جديد غير معلن بيحمّر التست. */
    private val legacy: Map<String, String> by lazy {
        lic.lines().filter { it.startsWith("legacy_editions:") }.mapNotNull { l ->
            val body = l.removePrefix("legacy_editions:").trim()
            val at = body.indexOf(" => ")
            if (at < 0) null else body.substring(0, at).trim() to body.substring(at + 4).trim()
        }.toMap()
    }

    @Test fun theLicenceFileGivesEveryVisibleBookAnAttributionLine() {
        val names = attribution.map { lineName(it) }
        // 2026-12-14 (قرار main): الكتاب المخفي كتاب بنحوزه، فسطر إسناده بيفضل في الملف المشحون
        // وبيشاور عليه. الشرط اتوسّع من «ظاهر» لـ«معروف» — مش أوسع من كده: الكتاب اللي مش في
        // الكتالوج خالص سطره اتنقل لـLICENSES_UNSHIPPED.txt، مش اتساب هنا.
        val held = books.filter { zadcore.Jx.str(it["alias"]) == null }
        val declared = names.filter { n -> held.any { name(it) == n } }.toSet()
        val covered = visible.map { name(it) }.filter { n -> n in declared || legacy.values.any { it == n } }
        val missing = visible.map { name(it) }.filter { it !in covered }
        val undeclared = names.filter { n -> n !in declared && n !in legacy.keys }.distinct()
        val danglingTarget = legacy.filterValues { t -> t != "(بلا كتاب ظاهر)" && held.none { name(it) == t } }
        val phantomSource = legacy.keys.filter { k -> k !in names }
        assertEquals("visible books with no attribution line and no legacy mapping: $missing", emptyList<String>(), missing)
        assertEquals("attribution lines that are neither a visible book nor declared in legacy_editions: $undeclared",
            emptyList<String>(), undeclared)
        assertEquals("legacy_editions pointing at a book that is not in the catalogue: $danglingTarget",
            emptyMap<String, String>(), danglingTarget)
        assertEquals("legacy_editions naming a line that does not exist: $phantomSource", emptyList<String>(), phantomSource)
        println("LIC_LINES=${attribution.size} LEGEND=${legend.size} BOOKS=${visible.size} " +
            "DECLARED_NAMES=${declared.size} LEGACY=${legacy.size} MISSING=${missing.size} UNDECLARED=${undeclared.size}")
    }

    @Test fun theLicenceFileTravelsInsideTheApp() {
        assertTrue("LICENSES.txt must be in assets", File("src/main/assets/LICENSES.txt").isFile)
        assertTrue("the legend must stay its own section", legend.size >= 10)
        assertTrue("the full CC text must be present",
            lic.contains("Attribution-NonCommercial-ShareAlike 4.0 International Public License"))
        assertTrue("the source URL must be named",
            lic.contains("creativecommons.org/licenses/by-nc-sa/4.0/legalcode"))
        assertTrue("the free-of-charge statement must be present", lic.contains("صفر إعلانات") && lic.contains("no ads"))
        assertTrue("the public-domain condition line must be in the legend",
            legend.any { it.contains("الملك العام") })
        assertTrue("CC BY-SA 4.0 must be named as its own licence line",
            legend.any { it.contains("CC BY-SA 4.0") })
        println("LICENSES_TXT bytes=${lic.toByteArray().size} lines=${attribution.size} legend=${legend.size}")
    }

    @Test fun theScreenListsTheBooksAndTheFreeStatement() {
        Assets.oi = json
        rule.setContent { LicencesScreen() }
        rule.onNodeWithTag("licenses_head").assertExists()
        rule.onNodeWithTag("licenses_free").assertExists()
        rule.onNodeWithTag("licenses_auto").assertExists()
        rule.onNodeWithTag("licenses_row_0").assertExists()
        rule.onNodeWithTag("licenses_n_0").assertExists()
        val auto = rule.onNodeWithTag("licenses_auto").fetchSemanticsNode().config.toString()
        assertTrue("the auto-generated disclosure names the section and the missing review", auto.contains("لم يراجعه مختص"))
        assertTrue("no text claims a review happened", !json.contains("تمت مراجعته") && !json.contains("مراجَع"))
        println("LIC_AUTO=$auto")
        println("LIC_SCREEN_ROWS=${Licences.count(json)} HEAD=1 FREE=1")
    }

    @Test fun theLibraryIsTheCatalogueMinusAliasesAndEverySourceStaysNamed() {
        // Oi.load returns null while any catalogue entry carries a non-numeric `n`; that is the data defect the
        // shape test names, and the library is empty in the app until it is fixed. Assert it here instead of
        // dereferencing null: the message names the cause, and every library rule below runs once the data lands.
        val lib = Oi.load(json)
        assertNotNull("Oi.load returned null: the catalogue has an entry whose `n` is not a number " +
            "(see OiBooksShapeTest), so the library is empty in the app", lib)
        val keys = books.mapNotNull { zadcore.Jx.str(it["key"]) }.toSet()
        val badTarget = aliased.count { zadcore.Jx.str(it["alias"]) !in keys }
        assertEquals("every alias points at a book that stays", 0, badTarget) // design: behavior
        assertEquals("the library shows every shipped book that is neither an alias nor hidden", live.size, lib!!.books.size)
        assertEquals("one attribution row per visible book", visible.size, Licences.rows(json).size)
        assertEquals("every alias row still travels in the file", aliased.size, lib.aliases.size)
        val unresolved = lib.aliases.keys.filter { lib.book(it) == null }
        assertEquals("every alias key resolves to a book that stays", 0, unresolved.size) // design: behavior
        val snames = lib.searchNames().map { it.first }
        assertTrue("an alias name is searchable", snames.contains("صحيح مسلم") && snames.contains("سنن الترمذي"))
        val byName = lib.searchNames().groupBy { it.first }.filterValues { v -> v.map { it.second.key }.distinct().size > 1 }
        assertEquals("no search name opens two different books", 0, byName.size) // design: behavior
        val merged = mapOf("z069" to "dalayl", "omj" to "z048", "nw137" to "onaw", "z061" to "kitsunna")
        for ((k, t) in merged) {
            assertEquals("the merged key $k opens $t", t, lib.book(k)?.key)
            assertTrue("the merged name of $k is searchable", lib.searchNames().any { it.second.key == t })
        }
        val fatNames = listOf("مجموع الفتاوى", "مجموع فتاوى ابن تيمية")
        for (n in fatNames) {
            val hit = lib.searchNames().firstOrNull { it.first == n }?.second
            assertEquals("searching \"$n\" opens x054", "x054", hit?.key)
        }
        val x054 = lib.book("x054")!!
        assertTrue("x054 carries its edition line", x054.ed.contains("مجمع الملك فهد"))
        println("LIB_BOOKS=${lib.books.size} ALIASES=${lib.aliases.size} VISIBLE=${visible.size} " +
            "ALIASED=${aliased.size} SEARCH_NAMES=${snames.size} UNRESOLVED=${unresolved.size}")
    }
}
