/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zpk

import java.io.File
import java.io.RandomAccessFile

/** Single-byte flips in the header and in the index: every one must raise ZpkCorruptException and nothing else. */
fun main(a: Array<String>) {
    val src = File(a[0]); val tmp = File.createTempFile("atk", ".pack")
    src.inputStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o, 1 shl 20) } }
    val len = tmp.length(); val raf = RandomAccessFile(tmp, "rw")
    val positions = ArrayList<Long>()
    for (p in 0 until 40L) positions.add(p)
    val ioff = ByteArray(8).also { raf.seek(20); raf.readFully(it) }.let { java.nio.ByteBuffer.wrap(it).order(java.nio.ByteOrder.LITTLE_ENDIAN).long }
    val step = (len - ioff) / 460
    var p = ioff; while (p < len) { positions.add(p); p += maxOf(1, step) }
    var rejected = 0; var accepted = 0; var other = 0
    for (pos in positions) {
        raf.seek(pos); val old = raf.read(); raf.seek(pos); raf.write(old xor 0x5a)
        try { ZpkReader.open(tmp).close(); accepted++ } catch (e: ZpkCorruptException) { rejected++ } catch (e: Throwable) { other++; Dbg.p("OTHER at $pos ${e.javaClass.name}") }
        raf.seek(pos); raf.write(old)
    }
    raf.close(); tmp.delete()
    Dbg.p("mutations=${positions.size} rejected=$rejected accepted=$accepted other_exception=$other")
    // canary: unmodified pack must open
    Dbg.p("canary_clean_opens=" + try { ZpkReader.open(src).close(); true } catch (e: Throwable) { false })
}
