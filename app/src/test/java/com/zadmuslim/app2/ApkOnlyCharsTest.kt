/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * How much of the library works with nothing but the packs inside the APK (no imported corpus).
 * Writes the counts to build/test-out/app_chars_apk.csv and prints them. JVM (Robolectric), not a device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ApkOnlyCharsTest {
    private fun letters(s: String): Int {
        var n = 0
        for (c in s) {
            val b = Character.UnicodeBlock.of(c)
            if (b != Character.UnicodeBlock.ARABIC) continue
            if (c in '\u064B'..'\u0652' || c == '\u0640') continue
            if (c.isLetter()) n++
        }
        return n
    }

    @Test fun libraryWithoutTheImportedCorpus() {
        val dir = File("src/main/assets")
        val s = TestPacks.open(File(dir, "oi_new6.pack"), "oi_new6")
        val f = TestPacks.open(File(dir, "fatawa_plain.pack"), "fatawa_plain")
        BookPack.newReader = s; BookPack.fatawaReader = f
        try {
            val lib = Oi.load(File("src/main/assets/oi_books.json").readText())!!
            val oiIndex = File("src/main/assets/oi_index.js").readText()
            val out = TestPaths.out("app_chars_apk.csv")
            out.writeText("key,chars,vols,sections\n")
            var withText = 0; var empty = 0; var totalChars = 0L
            for (b in lib.books) {
                var chars = 0; var vols = 0; var secs = 0
                val vs = Oi.volumes(b, oiIndex) ?: emptyList()
                for (vol in vs) {
                    vols++
                    val ss = Oi.sections(b, vol.id) ?: continue
                    secs += ss.size
                    for (x in ss) chars += letters(x.text)
                }
                out.appendText("${b.key},$chars,$vols,$secs\n")
                totalChars += chars
                if (chars > 0) withText++ else empty++
            }
            println("APKONLY books=${lib.books.size} WITH_TEXT=$withText EMPTY=$empty CHARS=$totalChars")
            org.junit.Assert.assertTrue("the library must carry books", lib.books.size > 0)
            org.junit.Assert.assertTrue("no library book carried any text", withText > 0)
            org.junit.Assert.assertTrue("library characters must be positive", totalChars > 0)
            org.junit.Assert.assertEquals("the CSV must hold one row per book plus the header", lib.books.size + 1, out.readLines().size)
        } finally { BookPack.newReader = null; BookPack.fatawaReader = null; s.close(); f.close() }
    }
}
