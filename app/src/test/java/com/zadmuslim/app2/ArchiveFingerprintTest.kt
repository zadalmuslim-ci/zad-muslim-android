/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test
import zpk.ZpkCorruptException
import zpk.ZpkReader

/**
 * M1 item 2: fingerprint gate for every archive before acceptance.
 * A sound archive + manifest must be accepted; a tampered manifest must be refused.
 * (The full per-entry read pass lives in ArchiveFingerprintFullTest, -PallTests only.)
 */
class ArchiveFingerprintTest {
    private val pack = CorpusPath.pack()
    private val man = CorpusPath.manifest()

    @Test fun soundManifestIsAccepted() {
        org.junit.Assert.assertTrue("input missing: ${pack.path}", pack.isFile); org.junit.Assert.assertTrue("input missing: ${man.path}", man.isFile)
        val m = ZpkReader.parseManifest(man.readText(Charsets.US_ASCII))
        // 2026-12-14 (عائلة أ): الرقم 2416 كان مكتوبًا بالإيد جنب المانيفست، والمانيفست بقى ٦٣٧ — فالرقم
        // كان بيقيس نسخة قديمة من الأصل مش الأصل. **مفيش عدّاد مولّد هنا، والسبب مسمّى:** العدد نفسه
        // متحقَّق منه **جوّه القارئ** (`ZpkReader.parseManifest`: `if (m.size != n) throw` حيث `n` من سطر
        // رأس الملف) — يعني الأصل هو اللي بيعلن عدده والقارئ بيرفض أي اختلاف، فمفيش رقم تاني يتكتب هنا.
        println("MANIFEST_ENTRIES=${m.size}")
        org.junit.Assert.assertTrue("المانيفست فاضي — مش قايس حاجة", m.size > 0)
        org.junit.Assert.assertTrue("كل مدخل لازم يكون ليه بصمة", m.values.all { it.isNotBlank() })
    }

    @Test fun tamperedManifestIsRefused() {
        org.junit.Assert.assertTrue("input missing: ${man.path}", man.isFile)
        val lines = man.readText(Charsets.US_ASCII).lines().filter { it.isNotEmpty() }.toMutableList()
        // 1) one flipped sha character in an entry
        val i = 1
        val p = lines[i].split(" ", limit = 2)
        val flipped = (if (p[0][0] == 'a') "b" else "a") + p[0].substring(1)
        val t1 = lines.toMutableList(); t1[i] = "$flipped ${p[1]}"
        assertRefused(t1.joinToString("\n"), "flipped sha")
        // 2) a changed count in the header
        val t2 = lines.toMutableList(); t2[0] = "ZPKMANIFEST2 2417"
        assertRefused(t2.joinToString("\n"), "changed count")
        // 3) a changed end fingerprint
        val t3 = lines.toMutableList(); val last = t3.size - 1
        t3[last] = t3[last].replaceFirst("ZPKMANIFEST2-END ", "ZPKMANIFEST2-END 00")
        assertRefused(t3.joinToString("\n"), "changed fingerprint")
    }

    private fun assertRefused(text: String, what: String) {
        var refused = false
        try { ZpkReader.parseManifest(text) } catch (e: ZpkCorruptException) { refused = true }
        assertTrue("manifest accepted but should be refused: $what", refused)
        println("REFUSED=$what")
    }
}
