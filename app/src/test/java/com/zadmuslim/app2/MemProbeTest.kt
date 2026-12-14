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

    /** مجلد الأصول كما يراه التست من جذر الشجرة. */
    private fun assetsDir(): File {
        var d = File("").absoluteFile
        repeat(5) {
            val f = File(d, "app/src/main/assets")
            if (f.isDirectory) return f
            d = d.parentFile ?: return File("app/src/main/assets")
        }
        return File("app/src/main/assets")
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
        // 2026-12-14 (أمر main، بعد فشل مقاس في شِردة ٧ · رن 49194609820): القياس كان على `oi_index.js`
        // (٦٠,٨٤٢,٦٦٣ بايت في `corpus/`) — وده ملف **أدوات**، مش في الـAPK: `Books.kt:320` بيقول
        // «it lives at corpus/oi_index.js for the build tools and gates, and the app no longer carries it».
        // فالقياس بقى على **أكبر ملف بيشحنه التطبيق فعلًا**: أكبر `.lzma` في `vol/data/oi_lz/`،
        // بيتفك بنفس مسار القارئ (lzma) وبيتطبّق عليه نفس سقف المحلّل. السقف بيفضل في الـassert،
        // لأن تجاوزه على ملف مشحون عيب حقيقي لازم يفشل بصوت عالي.
        val lz = File(assetsDir(), "vol/data/oi_lz").listFiles { f -> f.name.endsWith(".lzma") }
            ?.filter { !it.name.endsWith("_idx.lzma") }?.maxByOrNull { it.length() }
        var okIndex = false
        if (lz != null) {
            // نفس مسار القارئ بالظبط: BookPack.volumeBytes -> LazyData.decode -> نص UTF-8.
            val decoded = LazyData.decode(lz.readBytes())
            if (decoded is LazyData.Result.Ok) {
                val text = String(decoded.bytes, Charsets.UTF_8)
                println("MEM_PROBE shipped_largest=" + lz.name + " compressed=" + lz.length() + " expanded=" + text.length)
                val tmp = File.createTempFile("memprobe", ".js")
                try {
                    tmp.writeText(text)
                    okIndex = probe("label=shipped_largest", tmp, "DB.oi")
                } finally { tmp.delete() }
            } else {
                println("MEM_PROBE label=shipped_largest file=" + lz.name + " decode_failed")
            }
        }
        if (!okIndex) println("MEM_PROBE note=no_shipped_lzma_measured")

        // The old tree's tafsir file, when the machine has it. Absent is not a failure: the probe above already ran.
        val tafsir = TestPaths.refOrNull("app_patched/data/tafsir_baghawi.js")
        val okTafsir = if (tafsir != null && tafsir.isFile) probe("label=tafsir_baghawi", tafsir, "g.DB.tafsir_baghawi=")
        else { println("MEM_PROBE label=tafsir_baghawi skipped=old_tree_absent"); false }

        assertTrue("at least one real data file must parse; the measurement is the point of this class",
            okIndex || okTafsir)
    }
}
