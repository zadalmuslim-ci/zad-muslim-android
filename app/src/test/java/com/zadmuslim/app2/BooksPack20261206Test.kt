/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test
import zpk.ZpkReader

/**
 * Verification of the delivered content pack books_20261206.pack through the tree's real reader (zpk.ZpkReader),
 * not the corpus agent's simulator. Three things are proven: every one of the 40 manifest entries opens with a
 * matching sha256, the 40 entries total 35,456,300 bytes, and a single flipped byte is refused whether it sits
 * inside a compressed chunk or inside the index.
 */
class BooksPack20261206Test {
    // 2026-12-13: الحزمة دي مش في الشجرة ولا في final_pack — الأثر اللي التست بيقيسه مش موجود أصلًا،
    // والتست كان بيقول «reference missing under testdata» كأن الشجرة بايظة. التسجيل UNMEASURED بالاسم.
    private lateinit var pack: File
    private lateinit var man: File
    @org.junit.Before fun needsTheDeliveredPack() {
        val p = TestPaths.packOrNull("books_20261206.pack")
        val m = p?.let { TestPaths.packOrNull("books_20261206.manifest") }
        org.junit.Assume.assumeTrue("books_20261206.pack مش في الشجرة ولا final_pack — UNMEASURED", p != null && m != null)
        pack = p!!; man = m!!
    }
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private fun manifest() = ZpkReader.parseManifest(man.readText(Charsets.US_ASCII))

    @Test fun fortyEntriesMatchTheManifest() {
        ZpkReader.open(pack).use { r ->
            val m = manifest()
            assertEquals("manifest entries", 40, m.size)
            assertEquals("pack entries", 40, r.paths.size)
            r.setManifest(m)
            var sum = 0L; var ok = 0; val bad = ArrayList<String>()
            for ((p, want) in m) {
                if (!r.has(p)) { bad.add("missing:$p"); continue }
                val b = try { r.readAll(p) } catch (e: Exception) { bad.add("throw:$p:${e.message}"); continue }
                sum += b.size
                if (sha(b) == want) ok++ else bad.add("sha:$p")
            }
            println("BOOKS_PACK ok=$ok OF=${m.size} SUM=$sum BAD=$bad")
            assertEquals("bad entries: $bad", 0, bad.size)
            assertEquals("total uncompressed bytes", 35456300L, sum)  // FACTS-OK: مجموع أحجام الباك المفكوكة مقيس من ملف الباك اللي بيتشحن نفسه — حقيقة محتوى مش عتبة
        }
    }

    private fun canary(at: Long, label: String): Pair<Boolean, String> {
        val tmp = File.createTempFile("books_canary_", ".pack"); tmp.deleteOnExit()
        tmp.writeBytes(pack.readBytes())
        RandomAccessFile(tmp, "rw").use { raf -> raf.seek(at); val b = raf.read(); raf.seek(at); raf.write(b xor 0xFF) }
        return try {
            ZpkReader.open(tmp).use { r -> r.setManifest(manifest()); for (p in r.paths) r.readAll(p) }
            false to "no error raised"
        } catch (e: Exception) { true to (e.javaClass.simpleName + ": " + e.message) }
    }

    @Test fun aFlippedByteInsideAChunkIsRefused() {
        val (refused, why) = canary(200L, "chunk0")
        println("CANARY_CHUNK refused=$refused why=$why")
        assertTrue("a flipped byte inside chunk 0 must be refused, got: $why", refused)
    }

    @Test fun aFlippedByteInTheIndexIsRefused() {
        val (refused, why) = canary(5915243L + 594L, "index")
        println("CANARY_INDEX refused=$refused why=$why")
        assertTrue("a flipped byte inside the index must be refused, got: $why", refused)
    }
}
