/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Item 35 (dedication line on every screen + the dedication page) and item 43 (changelog).
 *  Robolectric: JVM only, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class DedicationTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @org.junit.Before fun dataReady() { rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }; assertTrue("content load failed: " + ErrLog.snapshot().takeLast(3), Data.ready.value); CorpusImport.skipped = true; // قرار 2026-12-07: انتظار ٩٠ ثانية على Packs.ready مستحيل ينجح على شجرة من غير حزمة المحتوى،
        // وبيحرق ٩٠ ثانية في كل تست. بنستنى ١٠ ثوانى وبعدها التست بيكمّل — والنتيجة بتتسجّل زي ما هي.
        try { rule.waitUntil(UiWait.CAP_MS) { Packs.ready } } catch (e: Throwable) { } }

    /** The footer is on home and on a sample of real screens (light, runs in the fast gate). */
    @Test fun footerIsOnHomeAndOnSampleScreens() {
        rule.onNodeWithTag("dedication_footer").assertTextEquals(Dedication.FOOTER)
        val sample = listOf("quran", "azkar", "dedication", "changelog", "sources", "muezzin", "library")
        var ok = 0; val failed = ArrayList<String>()
        for (id in sample) {
            try {
                rule.scrollToAndAssert(hasTestTag("home_" + id), scrollCapFor(Registry.all().size))
                rule.onNodeWithTag("home_" + id).performClick()
                rule.onNodeWithTag("dedication_footer").assertTextEquals(Dedication.FOOTER)
                ok++
            } catch (e: Throwable) { failed.add(id + ": " + e.message?.take(80)) }
            // 2026-12-12: كان catch فاضي — رجوع فاشل كان بيسيب الشاشة على صفحة تانية ويكمّل.
            try { rule.onNodeWithTag("back_home").performClick() }
            catch (e: Throwable) { failed.add("back_home after " + id + ": " + e.message?.take(80)) }
        }
        println("FOOTER_OK=$ok OF=${sample.size} FAILED=$failed")
        assertEquals("footer missing on: $failed", emptyList<String>(), failed)
    }

    /** Every screen renders inside App()'s two branches, so the footer must be wired into both.
     *  This is the structural half of "on every screen"; the runtime half is the sample above. */
    @Test fun footerIsWiredIntoBothAppBranches() {
        val t = File("src/main/java/com/zadmuslim/app2/MainActivity.kt").readText()
        val a = t.indexOf("fun App(quran"); val b = t.indexOf("@Composable", a + 10)
        val body = t.substring(a, b)
        val n = Regex("DedicationFooter\\(\\)").findAll(body).count()
        println("FOOTER_WIRED=$n BRANCHES=2")
        assertEquals("DedicationFooter() must be in both branches of App()", 2, n)
    }

    @Test fun dedicationPageShowsTheBrandLineAndTheDeceased() {
        rule.scrollToAndAssert(hasTestTag("home_dedication"), scrollCapFor(Registry.all().size))
        rule.onNodeWithTag("home_dedication").performClick()
        rule.onNodeWithTag("ded_line").assertTextEquals(Dedication.LINE)
        rule.onNodeWithTag("ded_name").assertTextEquals(Dedication.DEDICATEE)
        rule.onNodeWithTag("ded_phrase").assertTextEquals(Dedication.PHRASE)
    }

    @Test fun changelogListsEveryVersionWithItsDateAndLines() {
        rule.scrollToAndAssert(hasTestTag("home_changelog"), scrollCapFor(Registry.all().size))
        rule.onNodeWithTag("home_changelog").performClick()
        for (e in Changelog.entries) {
            rule.onNodeWithTag("chg_ver_" + e.version).assertTextEquals("${e.version} — ${e.date}")
            assertTrue("${e.version} has no lines", e.lines.isNotEmpty())
        }
        println("CHANGELOG_VERSIONS=${Changelog.entries.size} LINES=${Changelog.entries.sumOf { it.lines.size }}")
    }

    /** Item 41: the visible name. Read from the manifest file itself, not from memory. */
    @Test fun manifestLabelIsTheArabicName() {
        val t = File("src/main/AndroidManifest.xml").readText()
        assertTrue("label is not زاد المسلم", t.contains("android:label=\"زاد المسلم\""))
        assertTrue("old label still present", !t.contains("android:label=\"Zad2\""))
    }

    /** Comments carry no text to the screen, so the ban applies to code, not to the header. */
    private fun stripComments(src: String): String =
        Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL).replace(src, " ")
            .lineSequence().joinToString("\n") { it.substringBefore("//") }

    /** His instruction 2026-12-01: name and number in the header of every source file. */
    @Test fun everySourceFileCarriesTheCopyrightHeader() {
        val missing = ArrayList<String>()
        File("src/main/java/com/zadmuslim/app2").listFiles()!!.forEach { f ->
            if (!f.name.endsWith(".kt")) return@forEach
            val head = f.readText().take(400)
            if (!head.contains("") || !head.contains("")) missing.add(f.name)
        }
        assertEquals(emptyList<String>(), missing)
    }

    /** His own name and number must never be shown on a screen: only the brand line is.
     *  General rule, not a list of values: any Egyptian mobile literal in a screen source is a hit
     *  unless it is exactly the brand number, and the brand number itself must be a valid mobile. */
    @Test fun noPersonalNameOrNumberInAnyScreenSource() {
        val forbiddenNames = listOf("صاحب المشروع")
        val egyptianMobile = Regex("(?<!\\d)01[0125]\\d{8}(?!\\d)")
        val dirs = listOf(File("src/main/java/com/zadmuslim/app2"))
        val hits = ArrayList<String>()
        for (d in dirs) for (f in d.listFiles()!!) {
            if (!f.name.endsWith(".kt") || f.name == "Gen713.kt") continue
            // 2026-12-10: the copyright header carries his name on purpose, so the check is
            // on what a screen can show (string literals in code), not on comments.
            val t = stripComments(f.readText())
            for (w in forbiddenNames) if (w in t) hits.add("${f.name}: $w")
            for (m in egyptianMobile.findAll(t)) hits.add("${f.name}: ${m.value}")
        }
        for (n in listOf("src/main/AndroidManifest.xml")) {
            val t = File(n).readText()
            for (w in forbiddenNames) if (w in t) hits.add("$n: $w")
            for (m in egyptianMobile.findAll(t)) hits.add("$n: ${m.value}")
        }
        assertEquals(emptyList<String>(), hits)
        assertFalse("no Egyptian mobile may appear in any dedication text",
            egyptianMobile.containsMatchIn(listOf(Dedication.LINE, Dedication.FOOTER, Dedication.DEDICATEE, Dedication.PHRASE).joinToString(" ")))
    }
}
