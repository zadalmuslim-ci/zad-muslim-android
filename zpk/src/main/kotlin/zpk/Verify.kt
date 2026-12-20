/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zpk

import java.io.File

/** P2 acceptance: open pack, verify manifest sha256 for every entry, attack cases rejected. */
fun main(a: Array<String>) {
    val pack = File(a[0]); val man = File(a[1])
    val m = ZpkReader.parseManifest(man.readText(Charsets.US_ASCII))
    val t0 = System.currentTimeMillis()
    ZpkReader.open(pack).use { r ->
        r.setManifest(m)
        val names = r.paths.sorted()
        Dbg.p("entries=${names.size} manifest=${m.size} setEqual=${names.toSet() == m.keys}")
        var ok = 0; var bad = 0
        for (n in names) { try { r.readAll(n); ok++ } catch (e: ZpkCorruptException) { bad++; Dbg.p("BAD $n ${e.message}") } }
        Dbg.p("verified_ok=$ok bad=$bad ms=${System.currentTimeMillis() - t0} decodedChunks=${r.decodedChunks}")
    }
    // canaries: a manifest with one flipped hex digit must be rejected for that file; a truncated pack must be refused at open
    val flipped = HashMap(m); val k = m.keys.first()
    val orig = m[k] ?: ""
    flipped[k] = (if (orig.startsWith("0")) "1" else "0") + orig.substring(1)
    ZpkReader.open(pack).use { r -> r.setManifest(flipped); Dbg.p("canary_flip_rejected=" + try { r.readAll(k); false } catch (e: ZpkCorruptException) { true }) }
    val tmp = File.createTempFile("trunc", ".pack"); tmp.outputStream().use { o -> pack.inputStream().use { it.copyTo(o, 1 shl 20) ; } }
    java.io.RandomAccessFile(tmp, "rw").use { it.setLength(pack.length() - 1000) }
    Dbg.p("canary_truncated_rejected=" + try { ZpkReader.open(tmp).close(); false } catch (e: ZpkCorruptException) { true })
    tmp.delete()
}
