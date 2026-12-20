/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Dumps the text the app itself shows for every direct (non-OpenITI) book, so the audit measures the shipped text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class DumpDirectTest {
    @Test fun dump() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        Packs.init(app)
        // The asset packs are ZPK v3 (chunk-sealed with a device DEK). The JVM test has no keystore, so read the same
        // build's v2 containers, which carry an identical entry list and identical plaintext.
        BookPack.newReader = TestPacks.open(File(TestPaths.asset("oi_new6.pack").path), "oi_new6")
        BookPack.fatawaReader = TestPacks.open(File(TestPaths.asset("fatawa_plain.pack").path), "fatawa_plain")
        BookPack.rootLoader = { p -> try { app.assets.open(p).readBytes().toString(Charsets.UTF_8) } catch (e: Exception) { null } }
        BookPack.assetLoader = { p -> try { app.assets.open(p).readBytes().toString(Charsets.UTF_8) } catch (e: Exception) { null } }
        val json = File("src/main/assets/oi_books.json").readText()
        val lib = Oi.load(json)!!
        val out = TestPaths.out("apptexts/direct_text")
        out.mkdirs()
        var books = 0; var vols = 0; var units = 0; var chars = 0; var empty = 0; var idx = 0
        val index = StringBuilder()
        for (b in lib.books) {
            if (b.src != "direct" || b.shape == "group") continue
            val vs = Direct.volumes(b)
            if (vs == null) { println("NOVOL " + b.shape + " " + b.key + " files=" + b.files.size); continue }
            val sb = StringBuilder()
            for (v in vs) {
                val secs = Direct.sections(b, v) ?: continue
                for (s in secs) {
                    if (s.title.isNotBlank()) sb.append(s.title.trim()).append('\n')
                    for (ln in s.text.split('\n')) {
                        val f = ln.trim()
                        if (f.isNotEmpty()) { sb.append(f).append('\n'); chars += f.length }
                    }
                    units++
                }
                vols++
            }
            if (sb.isEmpty()) { empty++; println("EMPTY " + b.shape + " " + b.key); continue }
            val safe = "b%03d".format(idx++)
            val txt = sb.toString()
            File(out, "$safe.txt").writeText(txt)
            index.append(safe).append('\t').append(b.key).append('\t').append(b.shape).append('\t').append(txt.length).append('\n')
            books++
        }
        File(out, "_index.tsv").writeText(index.toString())
        println("DIRECT_DUMP books=$books vols=$vols units=$units chars=$chars empty=$empty")
        assertTrue("some direct books were dumped", books > 0)
    }
}
