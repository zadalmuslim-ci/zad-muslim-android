/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import zadcore.Json

/**
 * Measures what one parse of the largest real data file actually costs, so the size cap rests on a number.
 *
 * The largest file the app parses is `oi_index.js` (19,353,053 bytes, pinned in Integrity), and it ships in the tree,
 * so this probe runs wherever the tests run. It used to read only `app_patched/data/tafsir_baghawi.js` from the old
 * tree: on a machine without that tree the class failed on a missing input and measured nothing. The old-tree file is
 * still measured when it is present.
 *
 * A heap that runs out here is the JVM's heap, not the phone's, so it is printed as a measurement (`result=OOM`) and
 * does not fail the class: the number that matters is how much the parse needs against the heap it was given.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class MemProbeTest {
    private fun usedMb(): Double {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()) / 1048576.0
    }

    /** Parses [text] from the first `{` after [marker] and prints what the parse cost. Returns true when it parsed. */
    private fun probe(label: String, file: File, marker: String): Boolean {
        val rt = Runtime.getRuntime()
        val text = file.readText()
        val jsonStart = text.indexOf(marker).let { if (it >= 0) it + marker.length else 0 }
        val before = usedMb()
        val parsed = try {
            Json(text.substring(jsonStart)).parsePrefix()
        } catch (e: OutOfMemoryError) {
            println("MEM_PROBE $label file=${file.name} chars=${text.length} bytes=${file.length()} " +
                "heapMaxMb=${rt.maxMemory() / 1048576} usedBeforeMb=${"%.1f".format(before)} result=OOM " +
                "note=jvm_heap_not_device_heap")
            return false
        }
        val after = usedMb()
        println("MEM_PROBE $label file=${file.name} chars=${text.length} bytes=${file.length()} heapMaxMb=${rt.maxMemory() / 1048576} " +
            "usedBeforeMb=${"%.1f".format(before)} usedAfterMb=${"%.1f".format(after)} " +
            "parseDeltaMb=${"%.1f".format(after - before)} parsedType=${parsed?.javaClass?.simpleName}")
        return parsed != null
    }

    @Test fun largestRealFileParseCost() {
        // The shipped index, from the tree's own assets: the same bytes the APK carries and the app parses at startup.
        val index = TestPaths.asset("oi_index.js")
        val okIndex = probe("label=oi_index", index, "DB.oiIdx=")

        // The old tree's tafsir file, when the machine has it. Absent is not a failure: the probe above already ran.
        val tafsir = TestPaths.refOrNull("app_patched/data/tafsir_baghawi.js")
        val okTafsir = if (tafsir != null && tafsir.isFile) probe("label=tafsir_baghawi", tafsir, "g.DB.tafsir_baghawi=")
        else { println("MEM_PROBE label=tafsir_baghawi skipped=old_tree_absent"); false }

        assertTrue("at least one real data file must parse; the measurement is the point of this class",
            okIndex || okTafsir)
    }
}
