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
    /** 2026-12-11: السلوك اتغيّر عن قصد — `AtomicIo` بقى **يرفض** هدف مجلد بدل ما يمسحه بالـdeleteRecursively
     *  (مسح مجلد بيانات بغلطة مسار واحدة). التست القديم كان بيثبت السلوك القديم اللي اتشال، فبقى حارس
     *  على الرفض نفسه: الكتابة على مجلد = استثناء، والمجلد وما جواه يفضلوا زي ما هما. */
    @Test fun refusesDirectoryTargetAndLeavesItIntact() {
        val f = File(dir, "c")
        File(f, "x").mkdirs()
        val threw = try { AtomicIo.writeText(f, "ok"); false } catch (e: Exception) { true }
        assertTrue("الكتابة على مجلد لازم ترمي", threw)
        assertTrue("المجلد ما يتمسحش", f.isDirectory)
        assertTrue("المحتوى ما يتمسحش", File(f, "x").isDirectory)
    }
    /** الكود من غير تعليقات: التست بيفحص اللي بيتنفّذ، والتعليقات بتذكر أسماء ممنوعة للشرح بس. */
    private fun code(f: java.io.File): String =
        f.readText()
            .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//[^\\n]*"), "")
    @Test fun sourceHasNoDirectWrites() {
        val src = File("src/main/java/com/zadmuslim/app2").listFiles { x -> x.name.endsWith(".kt") && x.name != "AtomicIo.kt" }!!
        val bad = src.filter { Regex("(?<!AtomicIo)\\.(writeText|writeBytes)\\(|FileWriter|appendText").containsMatchIn(code(it)) }.map { it.name }
        assertEquals(emptyList<String>(), bad)
    }
    @Test fun sourceHasNoBannedApis() {
        val src = File("src/main/java/com/zadmuslim/app2").listFiles { x -> x.name.endsWith(".kt") }!!
        val bad = src.filter { Regex("DexClassLoader|PathClassLoader|Class\\.forName|WebView|\\.getMethod\\(|loadLibrary|Runtime\\.getRuntime\\(\\)\\.exec").containsMatchIn(code(it)) }.map { it.name }
        assertEquals(emptyList<String>(), bad)
    }
}
