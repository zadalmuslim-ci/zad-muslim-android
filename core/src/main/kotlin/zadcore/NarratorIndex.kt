/* © زاد المسلم · 2026 */
package zadcore

import java.io.File
import java.util.Locale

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

        // ── المولّد: من مجلد `had_*.js` المشحون لملف `narrators.nix` ────────────────────────────────
        // 2026-12-13 (G125): كان ده `object NarratorIndexBuild` علوي في `main` ومستهلكه الوحيد تست،
        // والبوابة ما بتحسبش التستات — فكان بيطلع «تعريف خامل». المنطق اتنقل جوّه الكلاس اللي التطبيق
        // بيقراه فعلًا (`Narrators.index()` بينادي `NarratorIndex.read`)، فالتعريف بقى له مستهلك حقيقي
        // وما اتغيّرش حرف في الحساب.
        //
        // التشغيل: java -cp <classes> zadcore.NarratorIndex <مجلد had_*.js> <ملف الخروج>

        private fun str(x: Any?): String? = x as? String
        private fun int(x: Any?): Int? = (x as? Double)?.toInt() ?: (x as? Long)?.toInt()

        private fun rowsOf(node: Any?): List<Pair<Int, String>> {
            val hs = node as? List<*> ?: return emptyList()
            val out = ArrayList<Pair<Int, String>>(hs.size)
            for (r in hs) {
                val a = r as? List<*> ?: continue
                val t = str(a.getOrNull(3)) ?: continue
                out.add(Pair(int(a.getOrNull(0)) ?: 0, t))
            }
            return out
        }

        private fun parseFile(f: File, varName: String): Map<*, *>? {
            val s = f.readText()
            val k = s.indexOf("window.$varName=")
            val from = if (k >= 0) k + "window.$varName=".length else s.indexOf('{')
            if (from < 0) return null
            return Json(s.substring(from)).parsePrefix() as? Map<*, *>
        }

        /** كل نصوص الأحاديث في مكتبة مشحونة، بترتيب ثابت (اسم الملف ثم الصف). */
        /** أسماء الكتب بترتيب الفهرس نفسه — هي اللي بتتشحن جوه الملف عشان التطبيق ما يخمّنش. */
        fun bookLabels(dir: File): List<String> {
            val files = dir.listFiles { f -> f.name.matches(Regex("had_[a-z0-9]+\\.js")) }?.sortedBy { it.name } ?: emptyList()
            return files.map { f ->
                val base = f.name.removeSuffix(".js")
                val varName = "HAD_" + base.substringAfter("had_").uppercase(Locale.US)
                (parseFile(f, varName)?.get("name") as? String) ?: base
            }
        }

        fun corpus(dir: File): List<Pair<Int, List<Pair<Int, String>>>> {
            val files = dir.listFiles { f -> f.name.matches(Regex("had_[a-z0-9]+\\.js")) }?.sortedBy { it.name } ?: emptyList()
            val out = ArrayList<Pair<Int, List<Pair<Int, String>>>>(files.size)
            for ((bookIndex, f) in files.withIndex()) {
                val base = f.name.removeSuffix(".js")
                val varName = "HAD_" + base.substringAfter("had_").uppercase(Locale.US)
                val root = parseFile(f, varName) ?: continue
                val all = ArrayList<Pair<Int, String>>()
                all.addAll(rowsOf(root["h"]))
                val parts = int(root["parts"]) ?: 1
                for (p in 2..parts) {
                    val pf = File(dir, base + "__p" + p.toString().padStart(2, '0') + ".js")
                    if (!pf.exists()) continue
                    val pr = parseFile(pf, varName + "__p" + p.toString().padStart(2, '0')) ?: continue
                    all.addAll(rowsOf(pr["h"]))
                }
                out.add(Pair(bookIndex, all))
            }
            return out
        }

        /** صفوف (كتاب، صف، اسم راوٍ) لكل راوٍ في كل حديث عنده سند. */
        fun entries(dir: File): Sequence<NarratorHit> = sequence {
            for ((book, rows) in corpus(dir)) {
                for ((i, row) in rows.withIndex()) {
                    val p = IsnadParser.parse(row.second)
                    if (!p.hasChain) continue
                    for (n in p.narrators) yield(NarratorHit(book, i, row.first, n.name))
                }
            }
        }

        @JvmStatic fun main(args: Array<String>) {
            val dir = File(args[0])
            val out = File(args[1])
            val bytes = NarratorIndex.build(bookLabels(dir), entries(dir))
            out.writeBytes(bytes)
            val idx = NarratorIndex.read(bytes)
            println("NARRATOR_INDEX file=" + out.name + " bytes=" + bytes.size +
                " keys=" + idx.keyCount + " entries=" + idx.entryCount)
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
