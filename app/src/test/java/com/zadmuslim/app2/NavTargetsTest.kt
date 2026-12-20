/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بوابة أهداف التنقّل (2026-12-12): كل هدف تنقّل في التطبيق لازم يقابل `ScreenDef` مسجّلة.
 *
 * السبب: قياس على `c77bd5b` لقى **٥ معرّفات يتيمة في ٧ لينكات ميتة** — زرار «الأذكار» في «كبير وواضح»،
 * صفّين في الإعدادات، وثلاثة صفوف في شاشة «أدوات». المستخدم بيدوس على زرار ومفيش حاجة بتحصل، ومفيش بوابة
 * مسكتهم. التست ده بيمسك التلات طبقات: الساكنة (`go = "…"`) · `Nav.go("…")` في الشاشات · `ZAD_SETTINGS`.
 *
 * **كاناري:** هدف يتيم مزروع لازم يوقّع أحمر — البوابة اللي تعدّي وهي مش شايفة حاجة أسوأ من العيب اللي بتحميه.
 */
class NavTargetsTest {
    private val dir = File("src/main/java/com/zadmuslim/app2")
    private val sources: List<File> = dir.listFiles { f -> f.name.endsWith(".kt") }!!.toList()

    private fun text(f: File) = f.readText()

    /** المعرّفات المسجّلة — من `ScreenDef("…")` في `Screens.kt` وحده (مصدر التسجيل الوحيد). */
    private fun registered(): Set<String> =
        Regex("""ScreenDef\("([a-z0-9_]+)"""").findAll(code(File(dir, "Screens.kt")))
            .map { it.groupValues[1] }.toSet()

    /** كود بلا تعليقات: `ScreenDef("x")` جوّه تعليق مش تسجيل، ومايتحسبش شاشة موجودة. */
    private fun code(f: File): String =
        text(f).lines().filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }.joinToString("\n")

    /** كل أهداف التنقّل في الملفات، بالاسم والموضع. */
    private fun targets(files: List<File>): Map<String, List<String>> {
        val out = LinkedHashMap<String, MutableList<String>>()
        val patterns = listOf(
            Regex("""\bgo\s*=\s*"([a-z0-9_]+)""""),
            Regex("""\bNav\.go\(\s*"([a-z0-9_]+)""""),
            Regex("""\bNav\.target\s*=\s*"([a-z0-9_]+)""""),
            Regex("""\broute\s*=\s*"([a-z0-9_]+)""""),
            // الطبقة الخامسة: صفوف الإعدادات — `ZadSetting("id", …)` بتوّدي بـ`Nav.go(s.id, 1)`.
            Regex("""ZadSetting\("([a-z0-9_]+)""""),
        )
        for (f in files) {
            code(f).lines().forEachIndexed { i, line ->
                for (p in patterns) for (m in p.findAll(line))
                    out.getOrPut(m.groupValues[1]) { mutableListOf() }.add("${f.name}:${i + 1}")
            }
        }
        return out
    }

    @Test fun everyNavigationTargetHasARegisteredScreen() {
        val reg = registered()
        val t = targets(sources)
        val orphans = t.filterKeys { it !in reg }
        assertEquals(
            "أهداف تنقّل بلا شاشة مسجّلة: " + orphans.entries.joinToString(" · ") { "${it.key} ← ${it.value}" },
            0, orphans.size,
        )
        println("NAV_TARGETS=${t.size} REGISTERED=${reg.size} ORPHANS=0")
    }

    @Test fun canaryAnOrphanTargetIsCaught() {
        // ملف مزروع فيه هدف مش مسجّل — نفس الفحص لازم يرجّعه.
        val fake = File.createTempFile("navcanary", ".kt")
        fake.writeText("""fun x() { Nav.go("__orphan_canary__", 1) }""")
        try {
            val orphans = targets(listOf(fake)).filterKeys { it !in registered() }
            assertTrue("الكاناري عدّى — البوابة مش شايفة الهدف اليتيم", orphans.containsKey("__orphan_canary__"))
        } finally { fake.delete() }
    }
}
