/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The shape of every catalogue entry, field by field. A single wrong type here is not a small defect: Oi.load
 * returns null when one entry has a field of the wrong type, so the whole library disappears from the app while
 * every count taken outside the loader still looks right. That is how six books written with "n": "1" instead of
 * "n": 1 emptied the library. This test names the entry and the field instead of leaving a null behind.
 */
class OiBooksShapeTest {
    private val json by lazy { File("src/main/assets/oi_books.json").readText() }

    @Test fun everyEntryHasTheTypesTheLoaderRequires() {
        val root = zadcore.Jx.map(zadcore.Json(json).parsePrefix())!!
        val books = zadcore.Jx.list(root["books"])!!
        assertTrue("the catalogue must not be empty", books.isNotEmpty())
        val bad = ArrayList<String>()
        for ((i, b) in books.withIndex()) {
            val m = zadcore.Jx.map(b)
            if (m == null) { bad.add("#$i is not an object"); continue }
            val key = m["key"]
            val label = (zadcore.Jx.str(key) ?: "#$i").toString()
            if (zadcore.Jx.str(key).isNullOrBlank()) bad.add("$label: key is not a non-empty string")
            if (zadcore.Jx.str(m["cat"]).isNullOrBlank()) bad.add("$label: cat is not a non-empty string")
            if (zadcore.Jx.str(m["name"]).isNullOrBlank()) bad.add("$label: name is not a non-empty string")
            val n = m["n"]
            if (n !is Int && n !is Double) bad.add("$label: n is ${n?.javaClass?.simpleName} (${n}), must be a number")
        }
        assertEquals("catalogue entries whose types the loader refuses: $bad", emptyList<String>(), bad)
    }

    @Test fun theLoaderOpensTheWholeCatalogue() {
        val lib = Oi.load(json)
        assertTrue("Oi.load must open the shipped catalogue; a null here empties the library screen", lib != null)
        val books = zadcore.Jx.list(zadcore.Jx.map(zadcore.Json(json).parsePrefix())!!["books"])!!
        val aliased = books.count { zadcore.Jx.str(zadcore.Jx.map(it)?.get("alias")) != null }
        assertEquals("the library shows every entry that is not an alias", books.size - aliased, lib!!.books.size)
    }
}
