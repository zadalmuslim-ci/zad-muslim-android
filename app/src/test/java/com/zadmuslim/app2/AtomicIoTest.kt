/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AtomicIoTest {
    private val dir = File(System.getProperty("java.io.tmpdir"), "atomic_" + System.nanoTime()).also { it.mkdirs() }
    @Test fun replacesExistingFile() { val f = File(dir, "a"); AtomicIo.writeText(f, "one"); AtomicIo.writeText(f, "two"); assertEquals("two", f.readText()); assertFalse(File(dir, "a.tmp").exists()) }
    @Test fun leftoverTempDoesNotCorruptTarget() { val f = File(dir, "b"); AtomicIo.writeText(f, "good"); File(dir, "b.tmp").writeText("half"); AtomicIo.writeText(f, "new"); assertEquals("new", f.readText()) }
    @Test fun relativeNameWithNoParentIsWrittenInTheWorkingDirectory() {
        // A relative name has no parent; the temp file must still land in the same directory as the target, or the
        // rename crosses filesystems and stops being atomic.
        val f = File("atomic_rel_" + System.nanoTime())
        try { AtomicIo.writeText(f, "ok"); assertEquals("ok", f.readText()); assertTrue(f.isFile) } finally { f.delete() }
    }
    /**
     * 2026-12-13 (أول قياس لـ:app:testDebugUnitTest، رن 150895990680 على bb70ba99):
     * التست ده كان اسمه `replacesDirectoryInPlace` وبيطلب إن `writeText` على مجلد **يستبدله بملف**.
     * ده عكس القرار المسجّل في `AtomicIo.kt:31` (2026-12-11، هجوم أحمر بند ١): الاسم لو جاي من
     * محتوى (نسخة احتياطية مثلًا) بيبقى `../data`، والكتابة كانت بتمسح مجلد البيانات كله وتخلّيه
     * ملف عادي — فالتطبيق مبقاش يقدر يستخرج أو يصلح أي محتوى. القرار: **الكتابة على مجلد = رفض**.
     * فالتست هو اللي كان بايظ مش الكود. بقى يثبت الرفض، وإن المجلد ومحتواه مااتمسحوش.
     */
    @Test fun refusesADirectoryTargetAndLeavesItIntact() {
        val f = File(dir, "c")
        File(f, "x").mkdirs()
        val refused = try {
            AtomicIo.writeText(f, "ok")
            false
        } catch (e: IllegalArgumentException) {
            true
        }
        assertTrue("AtomicIo.writeText قبل هدف مجلد — المفروض يرفض (AtomicIo.kt:31)", refused)
        assertTrue("المجلد نفسه اتمسح — ده اللي القرار بيمنعه", f.isDirectory)
        assertTrue("المحتوى اللي جوّه المجلد اتمسح", File(f, "x").isDirectory)
    }
    /** الكود من غير تعليقات: التست بيفحص اللي بيتنفّذ، والتعليقات بتذكر أسماء ممنوعة للشرح بس. */
    private fun code(t: String): String =
        t.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//[^\\n]*"), "")
    private fun code(f: java.io.File): String = code(f.readText())

    /** 2026-12-13: الأنماط بقت قيم مشروطة، والكاناري بيقيس **نفسها** — «كاناري على نسخة تانية من المنطق مش كاناري». */
    private val directWrites = Regex("(?<!AtomicIo)\\.(writeText|writeBytes)\\(|FileWriter|appendText")
    private val bannedApis = Regex("DexClassLoader|PathClassLoader|Class\\.forName|WebView|\\.getMethod\\(|loadLibrary|Runtime\\.getRuntime\\(\\)\\.exec")
    @Test fun sourceHasNoDirectWrites() {
        val src = File("src/main/java/com/zadmuslim/app2").listFiles { x -> x.name.endsWith(".kt") && x.name != "AtomicIo.kt" }!!
        val bad = src.filter { directWrites.containsMatchIn(code(it)) }.map { it.name }
        assertEquals(emptyList<String>(), bad)
    }
    @Test fun sourceHasNoBannedApis() {
        val src = File("src/main/java/com/zadmuslim/app2").listFiles { x -> x.name.endsWith(".kt") }!!
        val bad = src.filter { bannedApis.containsMatchIn(code(it)) }.map { it.name }
        assertEquals(emptyList<String>(), bad)
    }

    /**
     * 2026-12-13 (أمر main: أي تست بيقيس نص لازم يثبت إنه بيفشل على عيب مزروع):
     * كاناري على **نفس** [directWrites] و[bannedApis] اللي الفحصين فوق بيستخدموها، وفي الاتجاهين:
     * عيب مزروع لازم يتمسك، وكود سليم أو تعليق لازم مايتحسبش. من غيره العدّاد يقدر يبقى أعمى
     * (regex بايظ، أو [code] بقى بيسيب التعليقات) والتست يفضل أخضر على شجرة مليانة مخالفات.
     */
    @Test fun theCountersCatchAPlantedViolationAndIgnoreComments() {
        assertTrue("عدّاد الكتابة المباشرة أعمى — مسكش writeText مزروع",
            directWrites.containsMatchIn(code("fun x() { File(\"a\").writeText(\"b\") }\n")))
        assertTrue("عدّاد الـAPI الممنوعة أعمى — مسكش Class.forName مزروع",
            bannedApis.containsMatchIn(code("val c = Class.forName(\"x\")\n")))
        assertFalse("نداء AtomicIo.writeText اتحسب مخالفة",
            directWrites.containsMatchIn(code("AtomicIo.writeText(f, \"x\")\n")))
        assertFalse("تعليق فيه اسم ممنوع اتحسب مخالفة",
            bannedApis.containsMatchIn(code("// Class.forName هنا للشرح بس\n")))
    }
}
