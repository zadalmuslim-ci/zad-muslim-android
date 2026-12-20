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

    /**
     * Comments are not UI text: block comments go, and a trailing " //" comment is cut.
     *
     * 2026-12-13: البلوك كومنت بيتشال **بعدد سطوره** (سطر جديد مكان كل سطر) عشان أرقام السطور فى رسالة
     * الفشل تفضل مطابقة للملف الحقيقى — قبل كده كان بيتحوّل لمسافة واحدة فكل الأرقام بعد أول كومنت بتزحف.
     */
    private fun stripComments(t: String): String {
        val noBlock = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL).replace(t) { m ->
            "\n".repeat(m.value.count { it == '\n' })
        }
        return noBlock.lines().joinToString("\n") { l ->
            if (l.trimStart().startsWith("//")) "" else l.substringBefore(" //")
        }
    }

    /** ${...} is code, not text, and a URL is not Arabic prose. */
    private fun literals(t: String): List<String> =
        Regex("\"([^\"\\\\]|\\\\.)*\"").findAll(stripComments(t).replace(Regex("\\$\\{[^}]*\\}"), "X"))
            .map { it.value.trim('"') }.toList()

    /** نفس الحرفيات بس مع رقم السطر: الفشل لازم يقول الملف **والسطر**، مش الملف بس. */
    private fun literalsWithLines(t: String): List<Pair<Int, String>> {
        val s = stripComments(t).replace(Regex("\\$\\{[^}]*\\}"), "X")
        val out = ArrayList<Pair<Int, String>>()
        s.lines().forEachIndexed { i, line ->
            Regex("\"([^\"\\\\]|\\\\.)*\"").findAll(line).forEach { m -> out.add((i + 1) to m.value.trim('"')) }
        }
        return out
    }

    private val arabic = Regex("[\\u0621-\\u064A]")

    private fun ui(s: String) = arabic.containsMatchIn(s) && !s.contains("http")

    /** استثناء مسمّى بسبب مكتوب، على ملف كله (زى صفوف مقتبسة حرفيًا أو نص قرآنى). */
    private class AllowedFile(val name: String, val why: String)

    private val allowedFiles = listOf(
        AllowedFile("CuratedTopics.kt", "صفوف مقتبسة حرفيًا من كتب المصادر — تعديلها تحريف للنقل، مش نص واجهة"),
        AllowedFile("QuranQuoteDisplay.kt", "نصوص قرآنية مشكولة منقولة حرفيًا — لا تُمسّ (منها «يا أسَفى» بالرسم العثمانى)"),
    )

    /** كل مرة نص فى ملف محمى بيتعدّى، بتتسجّل هنا — عشان الاستثناء الميت يبان. */
    private val fileSkipHits = HashMap<String, Int>()

    private fun protectedFile(name: String): Boolean =
        allowedFiles.any { it.name == name }.also { if (it) fileSkipHits[name] = (fileSkipHits[name] ?: 0) + 1 }

    private fun offences(re: Regex): List<String> = files.flatMap { f ->
        literalsWithLines(f.readText()).filter { (_, s) -> ui(s) && re.containsMatchIn(s) }
            .filterNot { (_, _) -> protectedFile(f.name) }
            .map { (ln, s) -> "${f.name}:$ln: $s" }
    }

    @Test fun noAlifMaksuraInsteadOfYaa() {
        val bad = offences(Regex("(?<![\\u0621-\\u0649])فى(?![\\u0621-\\u0649])"))
        assertEquals("«في» must be «في»: $bad", emptyList<String>(), bad)
    }

    /** استثناء مسمّى بسبب مكتوب، على نص بيطابقه. */
    private class AllowedText(val pattern: Regex, val why: String)

    /**
     * 2026-12-13: قاعدة «مفيش رقم لاتينى جوّه نص عربى» كانت بتعدّ **أى** حرفية فيها حرف عربى + رقم،
     * فحمرت على ٢٠ موضع أغلبهم مش نص واجهة: نمط regex (`\d{1,2}`)، ونص تنسيق (`%.1f`)، وأسماء رخص
     * وإصدارات (ODbL 1.0 · CC BY-NC-SA 4.0 · KFGQPC Hafs V3 · v2/v3)، ونص قرآنى مشكول، ومعرّف تقنى (FNSP1)،
     * وصفوف مقتبسة حرفيًا من كتب المصادر فى `CuratedTopics.kt`.
     *
     * القاعدة عن **نص الواجهة**، فالمستثنى هنا مسمّى بسبب، و**الاستثناء الميت بيفشل**: لو النص المطابق
     * اتشال أو اتغيّر، التست بيحمر ويقول إن الاستثناء بقى بلا مطابقة — استثناء بلا مطابقة مايتسابش.
     */
    private val allowedDigits = listOf(
        AllowedText(Regex("\\\\"), "نمط برمجى (regex) — مش نص واجهة"),
        AllowedText(Regex("%[0-9]*\\.?[0-9]*[fsd]"), "نص تنسيق: الرقم بيتحقن وقت العرض، مش مكتوب فى النص"),
        AllowedText(Regex("ODbL [0-9]|CC BY-NC-SA [0-9]|KFGQPC Hafs V[0-9]"), "اسم رخصة أو إصدار خط — مش رقم عربى"),
        AllowedText(Regex("v[0-9](/v[0-9])?"), "إصدار توقيع APK (v1/v2/v3) — مصطلح تقنى"),
        AllowedText(Regex("\\bp[0-9]{2}\\b"), "مؤشرات أداء (p50/p90/p99) — مش نص واجهة"),
        AllowedText(Regex("FNSP1"), "معرّف تقنى لملف الحواشى"),
    )

    @Test fun noLatinDigitsInArabicText() {
        val allowedHits = HashMap<Int, Int>()

        val bad = files.flatMap { f ->
            val skip = protectedFile(f.name)
            literalsWithLines(f.readText())
                .filter { (_, s) -> ui(s) && Regex("[0-9]").containsMatchIn(s) }
                .mapNotNull { (ln, s) ->
                    if (skip) return@mapNotNull null
                    val idx = allowedDigits.indexOfFirst { it.pattern.containsMatchIn(s) }
                    if (idx >= 0) {
                        allowedHits[idx] = (allowedHits[idx] ?: 0) + 1
                        null
                    } else "${f.name}:$ln: $s"
                }
        }
        val checked = files.sumOf { literalsWithLines(it.readText()).count { (_, x) -> ui(x) && Regex("[0-9]").containsMatchIn(x) } }
        println(
            "UI_TEXT_DIGITS checked=$checked allowed=${allowedHits.values.sum()} " +
                "protectedFiles=${fileSkipHits.values.sum()} offences=${bad.size}",
        )
        assertEquals("Latin digits inside Arabic text: $bad", emptyList<String>(), bad)
        val deadText = allowedDigits.indices.filter { (allowedHits[it] ?: 0) == 0 }.map { allowedDigits[it].why }
        assertTrue("استثناء نص بلا مطابقة (استثناء ميت) — شيله أو صحّحه: $deadText", deadText.isEmpty())
        val deadFile = allowedFiles.map { it.name }.filter { (fileSkipHits[it] ?: 0) == 0 }
        assertTrue("استثناء ملف بلا مطابقة: $deadFile", deadFile.isEmpty())
    }

    /**
     * كاناري: الاستثناءات ما خلتش البوابة عمياء. نص واجهة فيه رقم لاتينى لازم يفضل بيتلقط،
     * والنمط/التنسيق/النص المشكول لازم يعدّوا.
     */
    @Test fun theDigitCanaryStillSeesUiText() {
        fun flagged(raw: String): Boolean = literalsWithLines(raw).any { (_, s) ->
            ui(s) && Regex("[0-9]").containsMatchIn(s) && allowedDigits.none { it.pattern.containsMatchIn(s) }
        }
        assertTrue("كاناري: نص واجهة فيه رقم لاتينى ما اتلقطش", flagged("Text(\"الساعة 8:00 ص\")"))
        assertFalse("كاناري: نمط regex اتلقط غلط", flagged("Text(\"(\\\\d{1,2}):(\\\\d{2})\")"))
        assertFalse("كاناري: نص تنسيق اتلقط غلط", flagged("Text(\"%.1f كم\")"))
        assertFalse("كاناري: نص قرآنى مشكول (ملف محمى) اتلقط غلط", flagged("Text(\"مُجْتَمِعُونَ\")"))
    }

    @Test fun noFilePathsOnScreen() {
        val bad = offences(Regex("res/|\\.raw|/data/|/sdcard|/storage/"))
        assertEquals("file path on a screen: $bad", emptyList<String>(), bad)
    }
}
