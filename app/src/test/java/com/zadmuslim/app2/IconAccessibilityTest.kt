/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * الوضع الأعمى في التطبيق — قياس ساكن على الشجرة نفسها، من غير تشغيل.
 *
 * القاعدة اللي بتحمر عليها:
 * ١) **كل نداء `IconV2(` و`ZadIconSlot(` لازم يمرّر `desc =`** — الأيقونات مرسومة على Canvas
 *    أو drawable، ومن غير وصف قارئ الشاشة مش شايفها. البارامتر إلزامي في الكود، والتست بيثبت إنه
 *    مش ساقط في أي نداء (أي أيقونة جديدة بلا وصف = أحمر).
 * ٢) **صفر `contentDescription = null`** في الشجرة.
 * ٣) **كل محطة دوك ليها اسم** — لأن اسم المحطة هو اللي بيتحول لوصف الأيقونة في `NavIconItem`.
 */
class IconAccessibilityTest {

    private fun root(): File {
        var d = File(".").absoluteFile
        while (!File(d, "app/src/main/java").isDirectory) d = d.parentFile ?: error("مش لاقي جذر الشجرة")
        return d
    }

    private fun sources(): List<File> = File(root(), "app/src/main/java").walkTopDown()
        .filter { it.isFile && it.name.endsWith(".kt") }.toList()

    private fun argsOf(t: String, open: Int): String {
        var depth = 1
        var i = open + 1
        while (i < t.length && depth > 0) {
            if (t[i] == '(') depth++ else if (t[i] == ')') depth--
            if (depth == 0) return t.substring(open + 1, i)
            i++
        }
        return t.substring(open + 1)
    }

    @Test
    fun everyIconCallCarriesADescription() {
        val missing = ArrayList<String>()
        var calls = 0
        for (name in listOf("IconV2", "ZadIconSlot")) {
            for (f in sources()) {
                val t = f.readText()
                var idx = t.indexOf("$name(")
                while (idx >= 0) {
                    val before = t.substring(maxOf(0, idx - 4), idx)
                    if (before != "fun ") {                       // التعريف مش نداء
                        calls++
                        val open = idx + name.length
                        val args = argsOf(t, open)
                        if (!Regex("""desc\s*=\s*""").containsMatchIn(args)) {
                            missing.add("${f.name}:${t.substring(0, idx).count { it == '\n' } + 1} ($name)")
                        }
                    }
                    idx = t.indexOf("$name(", idx + 1)
                }
            }
        }
        assertTrue("مفيش ولا نداء أيقونة في الشجرة — القياس أعمى", calls > 0)
        assertEquals("نداءات أيقونة بلا وصف", emptyList<String>(), missing)
        println("ICON_CALLS_WITH_DESC=$calls")
    }

    @Test
    fun noImageIsLeftWithoutADescription() {
        val bad = ArrayList<String>()
        for (f in sources()) {
            val t = f.readText()
            Regex("""contentDescription\s*=\s*null""").findAll(t).forEach {
                bad.add("${f.name}:${t.substring(0, it.range.first).count { c -> c == '\n' } + 1}")
            }
        }
        assertEquals("صور/أيقونات بلا وصف", emptyList<String>(), bad)
    }

    @Test
    fun everyDockStopHasTheNameThatBecomesItsDescription() {
        assertTrue("جدول محطات الدوك فاضي", NavShape.TAB_DESTS.isNotEmpty())
        assertEquals(
            "محطة بلا اسم — أيقونتها هتكون بلا وصف",
            emptyList<String>(),
            NavShape.TAB_DESTS.filter { it.second.isBlank() }.map { it.first ?: "home" },
        )
    }
}
