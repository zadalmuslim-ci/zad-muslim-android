/* © زاد المسلم · 2026 */
import zadcore.ZsiDocs
import java.io.File
import java.io.RandomAccessFile

private fun String.fromHex(): String {
    require(length % 2 == 0)
    return ByteArray(length / 2) { i ->
        val a = Character.digit(this[2 * i], 16)
        val b = Character.digit(this[2 * i + 1], 16)
        require(a >= 0 && b >= 0)
        (a * 16 + b).toByte()
    }.toString(Charsets.UTF_8)
}

/** Compare the independent Kotlin source projection, the Python TSV and the binary ZSI1 in lockstep. */
fun main(args: Array<String>) {
    require(args.size == 4)
    val cap = args[3].toInt()
    RandomAccessFile(args[2], "r").use { index ->
        fun int() = index.readInt()
        fun s(): String {
            val size = int()
            require(size >= 0 && size <= (1 shl 24))
            return ByteArray(size).also(index::readFully).toString(Charsets.UTF_8)
        }
        require(int() == 0x5A534931 && int() == 1) { "Not ZSI1 v1" }
        val count = int(); int(); int()
        val bookOff = index.readLong(); val docOff = index.readLong()
        index.seek(bookOff)
        val keys = Array(int()) { s().also { s() } }
        index.seek(docOff); check(int() == count)
        File(args[0]).bufferedReader(Charsets.UTF_8).use { raw ->
            File(args[1]).bufferedReader(Charsets.UTF_8).use { docs ->
                val ords = mutableMapOf<String, Int>()
                var pending = raw.readLine()
                var n = 0
                var explicitRaw = 0
                while (pending != null) {
                    val cur = pending ?: break          // G8: صفر `!!` — الفحص الصريح بدل تأكيد غير آمن
                    val key = cur.substringBefore('\t')
                    val pairs = sequence {
                        while (pending?.substringBefore('\t') == key) {
                            val p = (pending ?: break).split('\t', limit = 3)
                            pending = raw.readLine()
                            yield(p[1].fromHex() to p[2].fromHex())
                        }
                    }
                    for (row in ZsiDocs.rows(key, pairs)) {
                        val ord = ords[key] ?: 0
                        ords[key] = ord + 1
                        if (row.raw) explicitRaw++
                        val src = docs.readLine()?.split('\t', limit = 5)
                            ?: error("No TSV for $key#$ord")
                        check(src.size == 5 && src[0] == key && src[2].toInt() == ord && src[3] == row.title && src[4] == row.body) {
                            "Kotlin / TSV parity failed at $key#$ord (row $n)"
                        }
                        check(n < count) { "Missing ZSI1 row at $key#$ord" }
                        val ikey = keys[int()]; val iord = int(); val chars = int(); val title = s()
                        val expected = if (cap > 0) row.title.take(cap) else row.title
                        check(ikey == key && iord == ord && title == expected && chars == expected.length * 2) {
                            "ZSI1 / source parity failed at $key#$ord (row $n)"
                        }
                        n++
                    }
                }
                check(docs.readLine() == null && n == count) { "Extra indexed rows: gate=$n index=$count" }
                println("ZSI_SOURCE_PARITY MATCH rows=$n keys=${ords.size} rawBio=$explicitRaw missing=0 extra=0")
            }
        }
    }
}
