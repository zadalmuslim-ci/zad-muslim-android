/* © زاد المسلم · 2026 */
package zadcore

/**
 * فهرس «الراوي ← أحاديثه»: مفتاح مطبَّع، وقيمة قائمة (كتاب، رقم صف).
 *
 * ليه ملف بايتات مش JSON: الفهرس بيتحسب وقت البناء وبيتشحن جوه الـAPK، وحجمه بيتقاس بالسقف.
 * الصيغة: `NIX3` ثم **أسماء الكتب** (عشان الملف يوصف نفسه وما يحصلش انحراف بين المولّد والتطبيق)،
 * ثم عدد المفاتيح، ولكل مفتاح: طول المفتاح + حروفه + عدد صفوفه + كل صف (رقم الكتاب ورقم الصف)
 * بأرقام متغيّرة الطول. المفاتيح مرتّبة، فالبحث ثنائي بلا خريطة في الرام.
 *
 * الفهرس **مش** بيضيف معلومة: بيقول الحديث ده فيه الراوي ده. مفيش رتبة ولا حكم ولا سنة هنا.
 */
/** صف واحد وقت البناء: الكتاب، وصف الحديث، ورقم الحديث في كتابه، واسم الراوي كما في النص. */
class NarratorHit(val book: Int, val row: Int, val num: Int, val name: String)

class NarratorIndex(
    private val books: Array<String>,
    private val keys: Array<String>,
    private val offsets: IntArray,
    private val bookIds: IntArray,
    private val rows: IntArray,
    private val nums: IntArray,
) {
    val keyCount: Int get() = keys.size
    val bookCount: Int get() = books.size

    /** اسم الكتاب اللي رقمه [id] زي ما كتبه ملفه، أو "" لو الرقم بره القايمة. */
    fun bookLabel(id: Int): String = books.getOrNull(id) ?: ""
    val entryCount: Int get() = rows.size

    /**
     * كل الأحاديث اللي فيها الراوي ده، بترتيب الكتاب ثم الصف: (رقم الكتاب، رقم الصف، **رقم الحديث**).
     * رقم الحديث من الملف نفسه — الشاشة بتعرضه للمستخدم، ورقم الصف بيفتح الحديث.
     */
    fun hadiths(name: String): List<IntArray> {
        val k = NarratorKey.of(name)
        if (k.isEmpty()) return emptyList()
        val i = lowerBound(k)
        if (i >= keys.size || keys[i] != k) return emptyList()
        val out = ArrayList<IntArray>(offsets[i + 1] - offsets[i])
        for (j in offsets[i] until offsets[i + 1]) out.add(intArrayOf(bookIds[j], rows[j], nums[j]))
        return out
    }

    fun keysStartingWith(prefix: String, limit: Int = 20): List<String> {
        val p = NarratorKey.of(prefix)
        if (p.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        var i = lowerBound(p)
        while (i < keys.size && out.size < limit && keys[i].startsWith(p)) { out.add(keys[i]); i++ }
        return out
    }

    private fun lowerBound(x: String): Int {
        var lo = 0
        var hi = keys.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (keys[mid] < x) lo = mid + 1 else hi = mid
        }
        return lo
    }

    companion object {
        const val MAGIC = "NIX3"

        /**
         * بناء الفهرس من صفوف (كتاب، صف، اسم راوٍ). الأسماء بتتطبَّع وتتجمّع، والصفوف بتترتّب وتتكرّر مرة واحدة.
         * [maxKeys] سقف أمان: لو تعدّى، البناء بيرمي بدل ما يطلع ملف ناقص بصمت.
         */
        fun build(books: List<String>, entries: Sequence<NarratorHit>, maxKeys: Int = 200_000): ByteArray {
            val map = HashMap<String, MutableList<Int>>(1 shl 14)
            val numsOf = HashMap<Int, Int>(1 shl 16)
            for (h in entries) {
                val k = NarratorKey.of(h.name)
                if (k.isEmpty()) continue
                val packed = (h.book shl 20) or (h.row and 0xFFFFF)
                map.getOrPut(k) { ArrayList(4) }.add(packed)
                numsOf[packed] = h.num
            }
            if (map.size > maxKeys) throw IllegalStateException("فهرس الرواة تعدّى السقف: " + map.size)
            val keys = map.keys.sorted()
            var total = 0
            for (k in keys) total += (map[k]?.size ?: 0)
            val out = java.io.ByteArrayOutputStream(total * 3 + keys.size * 24 + 16)
            out.write(MAGIC.toByteArray(Charsets.US_ASCII))
            varint(out, books.size)
            for (b in books) { val bb = b.toByteArray(Charsets.UTF_8); varint(out, bb.size); out.write(bb) }
            varint(out, keys.size)
            for (k in keys) {
                val b = k.toByteArray(Charsets.UTF_8)
                varint(out, b.size)
                out.write(b)
                val list = (map[k] ?: continue).distinct().sorted()
                varint(out, list.size)
                for (p in list) {
                    varint(out, p ushr 20)
                    varint(out, p and 0xFFFFF)
                    varint(out, numsOf[p] ?: 0)
                }
            }
            return out.toByteArray()
        }

        /** قراءة الفهرس من بايتاته. أي تلف = استثناء، مش فهرس ناقص. */
        fun read(bytes: ByteArray): NarratorIndex {
            val r = Reader(bytes)
            val magic = r.ascii(4)
            if (magic != MAGIC) throw IllegalArgumentException("مش فهرس رواة: " + magic)
            val nb = r.varint()
            val books = Array(nb) { "" }
            for (i in 0 until nb) books[i] = r.utf8(r.varint())
            val n = r.varint()
            val keys = Array(n) { "" }
            val offsets = IntArray(n + 1)
            val bookIds = ArrayList<Int>(n * 8)
            val rows = ArrayList<Int>(n * 8)
            val nums = ArrayList<Int>(n * 8)
            for (i in 0 until n) {
                keys[i] = r.utf8(r.varint())
                val c = r.varint()
                offsets[i] = bookIds.size
                for (j in 0 until c) { bookIds.add(r.varint()); rows.add(r.varint()); nums.add(r.varint()) }
            }
            offsets[n] = bookIds.size
            return NarratorIndex(books, keys, offsets, bookIds.toIntArray(), rows.toIntArray(), nums.toIntArray())
        }

        private fun varint(out: java.io.ByteArrayOutputStream, value: Int) {
            var v = value
            while (v >= 0x80) { out.write((v and 0x7F) or 0x80); v = v ushr 7 }
            out.write(v)
        }

        private class Reader(val b: ByteArray) {
            var i = 0
            fun ascii(n: Int): String { val s = String(b, i, n, Charsets.US_ASCII); i += n; return s }
            fun utf8(n: Int): String { val s = String(b, i, n, Charsets.UTF_8); i += n; return s }
            fun varint(): Int {
                var shift = 0
                var v = 0
                while (true) {
                    val c = b[i++].toInt() and 0xFF
                    v = v or ((c and 0x7F) shl shift)
                    if (c and 0x80 == 0) return v
                    shift += 7
                    if (shift > 28) throw IllegalStateException("رقم مشوّه في الفهرس")
                }
            }
        }
    }
}
