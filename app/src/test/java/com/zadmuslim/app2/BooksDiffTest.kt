/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test
import zpk.ZpkReader

/** Local CI: reads the real pack (read-only), compares the Kotlin book reader with node's parse of the old tree (bid = البداية والنهاية). */
class BooksDiffTest {
    private val pack = CorpusPath.pack(); private val man = CorpusPath.manifest()
    /** Null when the 2026-12-04 reference is not on this machine; the test then says so instead of dying in a constructor. */
    private val exp: File? = TestPaths.refOrNull("books_ref_20261204/bid_expected.csv")
    private fun sha(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    @Test fun bidayaMatchesNodeReferenceFromPack() {
        // 2026-12-22 — RETIRED (بصوت، مش بصمت). التست مش بيعدّى ومش بيتمسح: بيتخطى برسالة.
        // المدخلات اللى كان بيقيسها اتشالت كلها بقرار موثّق:
        //   · `bid_index.js` — اتشال من الأصول (4713371) · tools/REMOVED_PATHS.tsv:376 · tools/REMOVED.tsv:36
        //     (قرار main: «بوابة بتقيس bid_index.js اللى اتشال. بوابة زومبي أسوأ من بوابة غلط»).
        //   · `app_patched/data/bid_index.js` — مفيش مسار app_patched في الشجرة خالص.
        //   · `books_ref_20261204/bid_expected.csv` — مرجع ٢٠٢٦-١٢-٠٤ مش موجود في الشجرة.
        // مفيش بديل بيقيس نفس الحاجة (الفرق بين قارئ Kotlin وقارئ node للشجرة القديمة).
        // فالتست بيتقاعد بدل ما يعدّى بصمت أو يتعدّل شرطه عشان يخضّر.
        val bidIdx = TestPaths.refOrNull("app_patched/data/bid_index.js")
            ?: runCatching { TestPaths.asset("bid_index.js") }.getOrNull()
        org.junit.Assume.assumeTrue(
            "RETIRED 2026-12-22 — BooksDiffTest.bidayaMatchesNodeReferenceFromPack: مدخلاته اتشالت. " +
                "bid_index.js (4713371 · tools/REMOVED_PATHS.tsv:376 · tools/REMOVED.tsv:36) و " +
                "books_ref_20261204/bid_expected.csv مش موجودين، ومفيش بديل. مفيش قياس، ومش نجاح.",
            bidIdx != null && exp != null)
        org.junit.Assert.assertTrue("input missing: ${pack.path}", pack.isFile); org.junit.Assert.assertTrue("input missing: ${man.path}", man.isFile)
        org.junit.Assert.assertNotNull(
            "input missing: books_ref_20261204/bid_expected.csv — the node reference of 2026-12-04 that this class " +
                "compares against. It is not in the tree and not on this machine, so the class cannot measure " +
                "content loss against the old build; the volume index and the pack it reads are both present.", exp)
        val rows = exp!!.readLines().filter { it.isNotBlank() }.map { it.split(",") }
        var sections = 0; var same = 0; val bad = ArrayList<String>(); val t0 = System.nanoTime()
        ZpkReader.open(pack).use { r ->
            r.setManifest(ZpkReader.parseManifest(man.readText(Charsets.US_ASCII)))
            // The volume index the app ships. The old tree's copy was read here before, so the class failed on a
            // machine without that tree and measured nothing; the shipped asset is the stronger input anyway, because
            // it is the file the APK carries. Measured 2026-12-10: the only input still missing is the section-hash
            // reference (books_ref_20261204/bid_expected.csv), which no longer exists anywhere in the tree.
            val idxFile = bidIdx!!
            val vols = Books.volumes(idxFile.readText(), "bidIdx")
            assertNotNull(vols)
            val idxRow = rows.first { it[0] == "IDX" }
            assertEquals(idxRow[1].toInt(), vols!!.size)
            assertEquals(idxRow[2], vols.joinToString(" ") { "${it.id}:${it.secs.size}" })
            for (v in vols) {
                val secs = Books.sections(String(r.readAll("data/bid/bid%02d.js".format(v.id)), Charsets.UTF_8), "bid[${v.id}]")
                if (secs == null) { bad.add("vol ${v.id} unreadable"); continue }
                val volRow = rows.first { it[0] == "VOL" && it[1] == v.id.toString() }
                if (secs.size != volRow[2].toInt() || secs.size != v.secs.size) bad.add("vol ${v.id} count ${secs.size}")
                secs.forEachIndexed { i, s ->
                    sections++
                    val e = rows.first { it[0] == v.id.toString() && it[1] == i.toString() }
                    if (sha(s.title + "\u0000" + s.text) == e[3]) same++ else bad.add("vol ${v.id} sec $i")
                }
            }
        }
        println("BOOKS_DIFF book=bid volumes=${rows.first { it[0] == "IDX" }[1]} sections=$sections match=$same mismatch=${bad.size} ms=${(System.nanoTime() - t0) / 1_000_000} bad=${bad.take(5)}")
        assertEquals(emptyList<String>(), bad)
    }
}
