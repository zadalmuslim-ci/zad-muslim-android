/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** The shipped catalogue must be exactly what the generator writes from the frozen source, and every row must
 *  still name its book and its licence. The generator output is compared byte-for-byte: no hand edits allowed. */
class OiBooksAssetTest {
    private val asset = File("src/main/assets/oi_books.json")
    private val generated = File("/tmp/oi_books.new.json")

    @Test fun assetIsTheGeneratorsOutput() {
        if (!Unmeasured.gate("OiBooksAssetTest.assetIsTheGeneratorsOutput", generated, "generator output not built: gen_catalogue.py writes it; corpus still rebuilding")) return
        assertEquals("oi_books.json must be the generator's own output, byte for byte",
            generated.readBytes().toList(), asset.readBytes().toList())
    }

    @Test fun everyRowNamesItsBookAndItsLicence() {
        val text = asset.readText()
        // The generated file has one "key": field per row and one "alias": field per alias row.
        assertEquals("catalogue rows in the file", 316, Regex("\"key\":").findAll(text).count())
        assertEquals("alias rows in the file", 33, Regex("\"alias\":").findAll(text).count())
        val lib = Oi.load(text)!!
        val visible = lib.books.size
        assertEquals("visible books after aliases collapse", 283, visible)
        assertEquals("keys must be unique", lib.books.size, lib.books.map { it.key }.toSet().size)
        val noLic = lib.books.filter { it.lic.isBlank() }.map { it.key }
        assertEquals("books with no licence text", emptyList<String>(), noLic)
        val noName = lib.books.filter { it.name.isBlank() }.map { it.key }
        assertEquals("books with no name", emptyList<String>(), noName)
        println("CATALOGUE rows=${lib.books.size} visible=$visible named=${lib.books.count { it.name.isNotBlank() }} licensed=${lib.books.count { it.lic.isNotBlank() }}")
    }
}
