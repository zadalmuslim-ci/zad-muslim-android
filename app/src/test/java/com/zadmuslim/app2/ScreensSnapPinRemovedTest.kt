/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * screens_snap.json is a generated render cache, not content: it was lost with the environment that produced it, it is
 * not shipped, and it must never be pinned again. A pin on a file that cannot be produced is a false fingerprint, which
 * is worse than no fingerprint at all. This test is the guard: it fails if the pin or a manifest row comes back.
 */
class ScreensSnapPinRemovedTest {
    private val name = "screens_snap" + ".json"
    private val pinFiles = listOf("../tools/assets_sha256.txt", "../tools/TREE_MANIFEST.txt", "src/main/assets/content_manifest.txt")

    @Test fun noManifestPinsTheRenderCache() {
        val bad = ArrayList<String>()
        for (f in pinFiles) {
            val t = File(f)
            assertTrue("pin file missing: $f", t.isFile)
            if (t.readText().contains(name)) bad.add(f)
        }
        assertEquals("$name has no pin; it came back in: $bad", 0, bad.size)
    }

    @Test fun integrityHasNoPinEntryForIt() {
        val src = File("src/main/java/com/zadmuslim/app2/Integrity.kt").readText()
        assertFalse("Integrity.kt pins $name again", src.contains("\"$name\" to Pair("))
    }

    @Test fun bootReadsItOptionallySoAbsenceDoesNotArmRepair() {
        val src = File("src/main/java/com/zadmuslim/app2/MainActivity.kt").readText()
        assertFalse("boot reads $name through txtG(), which counts a missing file as damage", src.contains("Snaps.raw = txtG(\"$name\")"))
    }
}
