/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * بدائل مرخصة داخل المكتبة المشحونة (بند ٢٣):
 *  ٥١ الرسالة للشافعي  -> «المستصفى من علم الأصول» للغزالي (key=x052, قسم fiqh)
 *  ٥٥ الموسوعة الفقهية -> «عمدة الفقه» لابن قدامة (key=omb, قسم fiqh)
 *  ١١٢ متن الرحبية      -> «عمدة الفقه — كتاب الفرائض» من نفس الكتاب
 * الإثبات: الفهرس يُقرأ من أصل التطبيق، والنص يُفكّ من الحزمة. JVM، ليس جهازًا.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class LibraryAltTest {
    private fun withPacks(block: () -> Unit) {
        val f = CorpusPath.pack(); org.junit.Assert.assertTrue("input missing: ${f.path}", f.isFile)
        val r = zpk.ZpkReader.open(f)
        CorpusPath.manifest().takeIf { it.isFile }?.let { r.setManifest(zpk.ZpkReader.parseManifest(it.readText(Charsets.US_ASCII))) }
        // 2026-12-13: gap252.pack مش بيتشحن في الـAPK. التست بيقيس اللي بيتشحن: موجود → بيتقرا، مش موجود → null
        // وبيتسجّل سطر unmeasured بسبب مكتوب، بدل فشل بيقول «input missing» على حزمة عمرها ما وصلت المنتج.
        val gr = TestPaths.optionalAsset("gap252.pack")?.let { g ->
            zpk.ZpkReader.open(g).also { x ->
                TestPaths.refOrNull("gap252.manifest")?.takeIf { it.isFile }?.let {
                    x.setManifest(zpk.ZpkReader.parseManifest(it.readText(Charsets.US_ASCII)))
                }
            }
        }
        BookPack.reader = r; BookPack.gapReader = gr
        try { block() } finally { BookPack.reader = null; BookPack.gapReader = null; r.close(); gr?.close() }
    }

    private fun asset(name: String): String = File("src/main/assets/$name").readText()

    @Test fun licensedAlternativesAreInTheShippedLibrary() = withPacks {
        val lib = Oi.load(asset("oi_books.json"))
        assertNotNull("library index", lib)
        val oiIndex = asset("oi_index.js")
        println("LIB books=" + lib!!.books.size)
        for (key in listOf("x052", "omb")) {
            val b = lib.books.firstOrNull { it.key == key }
            assertNotNull("book $key in library", b)
            val vols = Oi.volumes(b!!, oiIndex)
            assertNotNull("volumes of $key", vols)
            var secs = 0
            var faraidTitle: String? = null
            var faraidLen = 0
            for (v in vols!!) {
                val ss = Oi.sections(b, v.id) ?: continue
                secs += ss.size
                if (faraidTitle == null) {
                    val hit = ss.firstOrNull { it.title.contains("الفرائض") }
                    if (hit != null) { faraidTitle = hit.title; faraidLen = hit.text.length }
                }
            }
            println("LIB_ALT key=" + key + " name=" + b.name + " vols=" + vols.size + " sections=" + secs +
                " faraid=" + (faraidTitle ?: "-") + " faraidLen=" + faraidLen)
            assertTrue("sections of $key", secs > 0)
            if (key == "omb") {
                var faraidHits = 0
                for (v in vols) for (x in Oi.sections(b, v.id) ?: emptyList()) {
                    if (x.text.contains("\u0627\u0644\u0641\u0631\u0627\u0626\u0636") ||
                        x.text.contains("\u0627\u0644\u0639\u0635\u0628\u0629") ||
                        x.text.contains("\u0627\u0644\u0641\u0631\u0648\u0636")) faraidHits++
                }
                println("OMB_FARAID_SECTIONS " + faraidHits)
                assertTrue("faraid material inside omb", faraidHits > 0)
                val maghni = lib.books.first { it.key == "omd" }
                val mv = Oi.volumes(maghni, oiIndex)
                var ms = 0
                for (v in mv ?: emptyList()) ms += (Oi.sections(maghni, v.id) ?: emptyList()).size
                println("LIB_ALT key=omd name=" + maghni.name + " vols=" + (mv?.size ?: 0) + " sections=" + ms)
                assertTrue("maghni has text", ms > 0)
            }
        }
    }

    /** بند ١٣٩ سير وقصص شعبية: ملف الشجرة فارغ (DB.sirpop={v:1,items:[]}) — البديل المرخص داخل المكتبة: سيرة شعبية كاملة. */
    @Test fun folkEpicAlternativeIsInTheShippedLibrary() = withPacks {
        val lib = Oi.load(asset("oi_books.json"))!!
        val oiIndex = asset("oi_index.js")
        for (key in listOf("oiz", "ojc")) {
            val b = lib.books.firstOrNull { it.key == key }
            assertNotNull("book $key", b)
            val vols = Oi.volumes(b!!, oiIndex)
            assertNotNull("volumes of $key", vols)
            var secs = 0
            var chars = 0
            for (v in vols!!) for (x in Oi.sections(b, v.id) ?: emptyList()) { secs++; chars += x.text.length }
            println("LIB_FOLK key=" + key + " name=" + b.name + " cat=" + b.cat + " vols=" + vols.size + " sections=" + secs + " chars=" + chars)
            assertTrue("text of $key", secs > 0 && chars > 5000)
        }
    }
}
