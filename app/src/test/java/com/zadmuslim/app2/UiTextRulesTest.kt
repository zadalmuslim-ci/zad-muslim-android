/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * صاحب المشروع UI text rules (2026-12-05): the interface is simplified MSA, so «في» must never appear;
 * no Latin digit inside Arabic text; no file path on a screen. A rule that stops the defect coming
 * back beats fixing it once, and the seven range tests proved how easily a test passes on anything.
 */
class UiTextRulesTest {
    private val files = File("src/main/java/com/zadmuslim/app2").listFiles { f -> f.name.endsWith(".kt") }!!

    /** Comments are not UI text: block comments go, and a trailing " //" comment is cut. */
    private fun stripComments(t: String): String =
        t.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), " ")
            .lines().joinToString("\n") { l -> if (l.trimStart().startsWith("//")) "" else l.substringBefore(" //") }

    /** ${...} is code, not text, and a URL is not Arabic prose. */
    private fun literals(t: String): List<String> =
        Regex("\"([^\"\\\\]|\\\\.)*\"").findAll(stripComments(t).replace(Regex("\\$\\{[^}]*\\}"), "X"))
            .map { it.value.trim('"') }.toList()

    private val arabic = Regex("[\\u0621-\\u064A]")
    private fun ui(s: String) = arabic.containsMatchIn(s) && !s.contains("http")

    private fun offences(re: Regex): List<String> = files.flatMap { f ->
        literals(f.readText()).filter { ui(it) && re.containsMatchIn(it) }.map { "${f.name}: $it" }
    }

    @Test fun noAlifMaksuraInsteadOfYaa() {
        val bad = offences(Regex("(?<![\\u0621-\\u0649])فى(?![\\u0621-\\u0649])"))
        assertEquals("«في» must be «في»: $bad", emptyList<String>(), bad)
    }

    @Test fun noLatinDigitsInArabicText() {
        val bad = offences(Regex("[0-9]"))
        assertEquals("Latin digits inside Arabic text: $bad", emptyList<String>(), bad)
    }

    @Test fun noFilePathsOnScreen() {
        val bad = offences(Regex("res/|\\.raw|/data/|/sdcard|/storage/"))
        assertEquals("file path on a screen: $bad", emptyList<String>(), bad)
    }
}
