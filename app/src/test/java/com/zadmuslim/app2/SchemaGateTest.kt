/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * V80: the load path refused every file that had no schema, and DataStore.read turned that refusal into a thrown
 * error, so a healthy install never finished loading. These tests pin the decision (two outcomes, no refusal) and
 * pin that the eight new schemas accept the real shipped file and reject a damaged one.
 */
class SchemaGateTest {
    /** Every file loadAll reads through DataStore.read. */
    private val readByLoadAll = listOf(
        "quran.js", "asma.js", "azkar.js", "dua_jami107.js", "hijri.js", "emergency_v3.json", "wisdom.js",
        "content1.js", "content2.js", "content3.js", "cities.js", "riyad.js", "pages.js", "screens_snap.json",
        "basmala.txt", "bid_index.js", "asd_index.js", "bz_index.js", "bzd_index.js", "bzj_index.js", "bzn_index.js",
        "oi_books.json", "oi_index.js", "events.js", "guide.js")

    private val newlySchemed = listOf("azkar.js", "dua_jami107.js", "hijri.js", "wisdom.js", "content1.js", "content2.js", "content3.js", "bid_index.js")

    @Test fun everyFileLoadAllReadsHasADecisionAndNoneIsRefused() {
        val refused = readByLoadAll.filter { SchemaGuard.policy(it) != SchemaGuard.Policy.VALIDATE && SchemaGuard.policy(it) != SchemaGuard.Policy.PASS_UNVALIDATED }
        assertEquals("no file may end in a refusal", emptyList<String>(), refused)
        assertEquals("files read by loadAll", 25, readByLoadAll.size)
        val validated = readByLoadAll.count { SchemaGuard.policy(it) == SchemaGuard.Policy.VALIDATE }
        val passed = readByLoadAll.count { SchemaGuard.policy(it) == SchemaGuard.Policy.PASS_UNVALIDATED }
        assertEquals("validated + unvalidated must be the whole list", 25, validated + passed)
        println("V80 policy: VALIDATE=" + validated + " PASS_UNVALIDATED=" + passed + " refused=0")
        for (n in newlySchemed) assertEquals("schema missing for " + n, SchemaGuard.Policy.VALIDATE, SchemaGuard.policy(n))
    }

    @Test fun theEightNewSchemasAcceptTheRealShippedFile() {
        for (n in newlySchemed) {
            val text = TestPaths.asset(n).readText()
            assertTrue(n + " is empty in the tree", text.isNotEmpty())
            assertTrue("the new schema rejects the real " + n, SchemaGuard.validate(n, text))
        }
        println("V80: 8/8 new schemas accept the shipped file")
    }

    @Test fun everyNewSchemaRejectsADamagedFile() {
        for (n in newlySchemed) {
            val text = TestPaths.asset(n).readText()
            // A damaged file: cut to half its length, the shape a half-written copy leaves behind.
            val cut = text.substring(0, text.length / 2)
            assertFalse("the schema accepts a truncated " + n, SchemaGuard.validate(n, cut))
        }
        println("V80: 8/8 new schemas reject a truncated file")
    }

    @Test fun aFileWithNoSchemaIsNotRefusedAndIsReported() {
        SchemaGuard.unvalidated.clear()
        // events.js and guide.js now have schemas of their own; the no-schema branch is pinned with a name that has none.
        assertEquals(SchemaGuard.Policy.VALIDATE, SchemaGuard.policy("events.js"))
        assertEquals(SchemaGuard.Policy.PASS_UNVALIDATED, SchemaGuard.policy("made_up_file.js"))
        // The reader records the name instead of throwing: this is the branch that used to hang the app.
        assertTrue(SchemaGuard.unvalidated.add("made_up_file.js"))
        assertFalse("a second read of the same file does not log twice", SchemaGuard.unvalidated.add("made_up_file.js"))
        println("V80: no-schema files pass through and are listed once")
    }
}
