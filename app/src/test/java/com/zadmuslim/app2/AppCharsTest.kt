/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * app_chars: for every book in the shipped library, the number of Arabic letters the app actually
 * renders (sections parsed by OiLib from the real packs, not a count over the raw file).
 * Writes build/test-out/app_chars.csv (key,chars,vols,sections) and resumes: keys already in the file are skipped.
 * JVM (Robolectric), not a device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class AppCharsTest {
    private fun arabicLetters(s: String): Int {
        var n = 0
        for (c in s) {
            val b = Character.UnicodeBlock.of(c)
            if (b != Character.UnicodeBlock.ARABIC) continue
            if (c in '\u064B'..'\u0652' || c == '\u0640') continue   // harakat + tatweel are not letters
            if (c.isLetter()) n++
        }
        return n
    }

    @Test fun everyLibraryBookChars() {
        val f = CorpusPath.pack(); org.junit.Assert.assertTrue("input missing: ${f.path}", f.isFile)
        val out = TestPaths.out("app_chars.csv")
        val done = HashSet<String>()
        if (out.isFile) out.readLines().drop(1).forEach { done.add(it.substringBefore(',')) }
        val r = zpk.ZpkReader.open(f)
        CorpusPath.manifest().also { org.junit.Assert.assertTrue("input missing: ${it.path}", it.isFile) }.takeIf { it.isFile }?.let { r.setManifest(zpk.ZpkReader.parseManifest(it.readText(Charsets.US_ASCII))) }
        /* Every pack the app opens must be wired here, or a book with text measures zero.
           The shipped set is the corpus + oi_new6.pack + fatawa_plain.pack; the legacy three are retired. */
        val n6 = File("src/main/assets/oi_new6.pack")
        val nr = if (n6.also { org.junit.Assert.assertTrue("input missing: ${it.path}", it.isFile) }.isFile) TestPacks.open(n6, "oi_new6") else null
        val fp = File("src/main/assets/fatawa_plain.pack")
        val fr = if (fp.also { org.junit.Assert.assertTrue("input missing: ${it.path}", it.isFile) }.isFile) TestPacks.open(fp, "fatawa_plain") else null
        BookPack.reader = r; BookPack.newReader = nr; BookPack.fatawaReader = fr
        try {
            val lib = Oi.load(File("src/main/assets/oi_books.json").readText())!!
            val oiIndex = File("src/main/assets/oi_index.js").readText()
            if (!out.isFile) out.writeText("key,chars,vols,sections\n")
            var books = 0
            for (b in lib.books) {
                if (b.key in done) continue
                var chars = 0; var vols = 0; var secs = 0
                val vs = Oi.volumes(b, oiIndex) ?: emptyList()
                for (v in vs) {
                    vols++
                    val ss = Oi.sections(b, v.id) ?: continue
                    secs += ss.size
                    for (s in ss) chars += arabicLetters(s.text)
                }
                out.appendText("${b.key},$chars,$vols,$secs\n")
                books++
                if (books % 20 == 0) println("APPCHARS books=$books key=${b.key} chars=$chars")
            }
            println("APPCHARS done books=$books total_rows=" + out.readLines().size)
        } finally { BookPack.reader = null; BookPack.newReader = null; BookPack.fatawaReader = null; r.close(); nr?.close(); fr?.close() }
    }
}
