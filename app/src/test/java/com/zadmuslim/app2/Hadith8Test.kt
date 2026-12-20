/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The eight hadith books that had no screen: the registry carries them and the loader the screen uses returns text.
 *  Robolectric, JVM only, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class Hadith8Test {
    @Test fun eightHadithBooksAreRegisteredAndLoad() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        Packs.init(app)
        BookPack.newReader = TestPacks.open(File(TestPaths.asset("oi_new6.pack").path), "oi_new6")
        BookPack.fatawaReader = TestPacks.open(File(TestPaths.asset("fatawa_plain.pack").path), "fatawa_plain")
        // Registry.all() needs the app data loaded; the registry ids are read from the source the same way
        // ContentScreenTest does it, and the real proof is the loader returning text below.
        val src = File("src/main/java/com/zadmuslim/app2/Screens.kt").readText()
        val ids = src.split("ScreenDef(\"").drop(1).map { it.substringBefore("\"") }.toSet()
        val books = listOf(
            Triple("abudawud", "HAD_ABUDAWUD", "data/had_abudawud.js"),
            Triple("nasai", "HAD_NASAI", "data/had_nasai.js"),
            Triple("ibnmajah", "HAD_IBNMAJAH", "data/had_ibnmajah.js"),
            Triple("malik", "HAD_MALIK", "data/had_malik.js"),
            Triple("darimi", "HAD_DARIMI", "data/had_darimi.js"),
            Triple("ibnhibban", "HAD_IBNHIBBAN", "data/had_ibnhibban.js"),
            Triple("ibnkhuzaymah", "HAD_IBNKHUZAYMAH", "data/had_ibnkhuzaymah.js"),
            Triple("adabmufrad", "HAD_ADABMUFRAD", "data/had_adabmufrad.js"))
        var ok = 0
        val bad = ArrayList<String>()
        for ((id, v, f) in books) {
            val inReg = id in ids
            val b = Hadiths.load(v, f)
            val n = b?.hadiths?.size ?: 0
            println("HAD8 id=$id registry=$inReg name=${b?.name} kits=${b?.kits?.size} hadith=$n")
            if (inReg && b != null && n > 0) ok++ else bad.add(id)
        }
        println("HAD8_OK=$ok OF=${books.size} BAD=$bad")
        assertTrue("all eight open with text", bad.isEmpty())
    }
}
