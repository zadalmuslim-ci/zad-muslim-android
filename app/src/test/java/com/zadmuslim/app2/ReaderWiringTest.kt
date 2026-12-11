package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * توصيل أدوات القارئ — ٩ من ٩. عارض الصفحات الممسوحة اتشال ٢٠٢٦-١٢-١١: مفيش مصدر صفحات فى التطبيق، فمفيش زرار يفتح قسم فاضى.
 *
 * القدرة اللى مالهاش استدعاء من بره ملفات الأدوات مالهاش وجود عند المستخدم، مهما كان كودها صح.
 * التست بيثبت لكل أداة: استدعاء من شاشة القارئ، ومدخل ظاهر بـ`testTag`، وإن الأداة مش موصولة
 * من جوه ملف تعريفها بس. وفيه فحص إن كل مدخل ليه مفتاح تشغيل (حالة بتتغيّر) مش زرار بلا مفعول.
 *
 * الشريط بقى واحد للشاشتين (`ReaderToolbar.kt`)، فالمدخلات السبعة الأولى بتتولد هناك بالبادئة `tag`،
 * والشريط هو المدخل الوحيد بعد ما اتشال زر الصفحات الممسوحة (`cs_scan`) ٢٠٢٦-١٢-١١. التست بيقبل الاتنين وبيثبت إن الشاشتين
 * بتركّبوا نفس الشريط — وهو الضمان الجديد: مفيش شريط تانى يتفرّع.
 */
class ReaderWiringTest {
    private val dir = File("src/main/java/com/zadmuslim/app2")
    private fun text(n: String) = File(dir, n).readText()

    /** الأداة · الاستدعاء · لاحقة التاج (`tag + "_quote"` في الشريط، أو `"cs_quote"` في الشاشة) · مفتاح التشغيل. */
    private data class Tool(val name: String, val call: String, val suffix: String, val toggle: String)

    private val tools = listOf(
        Tool("QuoteCard", "QuoteCardView(", "_quote", "!quote.on"),
        Tool("BookMap", "BookMapView(", "_map", "!map.on"),
        Tool("Notes", "Notes.write(", "_note", "!note.on"),
        Tool("DualReader", "DualReader(", "_dual", "!dual.on"),
        Tool("ReadingRuler", "ReadingRuler(", "_ruler", "!ruler.on"),
        Tool("Listen", "Speaker(", "_listen", "speaker.stop()"),
        Tool("BiometricLock", "BiometricGate.confirm(", "_lock", "BiometricLock.setEnabled(it)"),
        Tool("PaperMode", "ReaderModes.PAPER", "_paper", "!paper.on"),
        Tool("InkMode", "ReaderModes.INK", "_ink", "!ink.on"),
    )

    /** الشريط المشترك: المدخلات بتتولد فيه من `tag`. */
    private fun bar() = text("ReaderToolbar.kt")

    @Test fun allShippedToolsAreWired() {
        assertEquals("the batch is the nine shipped tools", 9, tools.size)
        val screens = text("ContentScreen.kt") + bar()
        val missing = tools.filter { it.call !in screens }.map { it.name }
        assertEquals("tools with no call site: $missing", emptyList<String>(), missing)
    }

    @Test fun everyToolHasAVisibleEntryPoint() {
        val cs = text("ContentScreen.kt")
        val b = bar()
        val missing = tools
            .filter { "tag + \"" + it.suffix + "\"" !in b && "\"cs" + it.suffix + "\"" !in cs }
            .map { it.name }
        assertEquals("tools with no testTag entry: $missing", emptyList<String>(), missing)
    }

    @Test fun everyEntryPointHasASwitch() {
        val screens = text("ContentScreen.kt") + bar()
        val missing = tools.filter { it.toggle !in screens }.map { it.name }
        assertEquals("entries that draw a button but change nothing: $missing", emptyList<String>(), missing)
    }

    @Test fun bothScreensRenderTheOneToolbar() {
        assertTrue("ContentScreen must use the shared toolbar", "ReaderToolbar(" in text("ContentScreen.kt"))
        assertTrue("ReaderSurface must use the shared toolbar", "ReaderToolbar(" in text("ReaderSurface.kt"))
        assertTrue("the toolbar must take the screen prefix, not hard-code one",
            "tag = \"cs\"" in text("ContentScreen.kt"))
    }

    @Test fun noToolIsWiredOnlyInsideItsOwnFile() {
        val others = dir.listFiles { f -> f.name.endsWith(".kt") }!!
            .filter { it.name != "ReaderKit.kt" && it.name != "ReaderTools.kt" }
        val missing = tools.filter { t -> others.none { f -> t.call in f.readText() } }.map { it.name }
        assertEquals("only called inside the tools files: $missing", emptyList<String>(), missing)
    }

    @Test fun theVoiceToolReallyUsesTheSystemEngine() {
        val rt = text("ReaderTools.kt")
        assertTrue("the listen tool must use the real TextToSpeech engine", "TextToSpeech(" in rt)
        assertTrue("speech must be stoppable", "fun stop(" in rt)
        assertTrue("speech must be released with the screen", "shutdown()" in rt)
        assertFalse("no network speech service", "http" in rt.lowercase().replace("https://schemas", ""))
    }

    @Test fun theLockIsOptionalAndNeverBlocksReading() {
        val rt = text("ReaderTools.kt")
        assertTrue("lock must fall through when it cannot prompt", "ok()\n            return" in rt)
        // 2026-12-11: القيمة اتنقلت لـLockPolicy (ReaderKit.kt:263 بقى `LockPolicy.DEFAULT_ON`)،
        // فالفحص بيتّبع القيمة لمكانها الجديد بدل ما يفضل أحمر على نص قديم.
        assertTrue("lock default is off", "DEFAULT_ON = false" in text("LockPolicy.kt"))
    }
}
