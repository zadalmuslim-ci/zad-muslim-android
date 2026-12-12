/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import java.security.MessageDigest

/**
 * تكافؤ شرائح لملفات المحتوى **الأساسي** (المحور ١ — نسخة الإنقاذ).
 *
 * ليه: لو ملف بيانات تلف على القرص **والأصل في الـAPK** كمان مخالف للـpin، مفيش مصدر تالت
 * يعيد بناءه. التكافؤ بيغطي الحالة دي بشريحة XOR واحدة لكل مجموعة شرائح.
 *
 * القرارات المقيسة (main، 2026-12-12):
 *  • الأساسي بس: ١٩ ملف · ٥٧٫٢ ميجا ⇒ تكافؤ ≈ ٧ ميجا. الباقي (١٦١٫٩ ميجا) الغلط فيه بيبان.
 *  • شريحة واحدة لكل مجموعة ٨ شرائح: تلف شريحتين في نفس المجموعة **مش مغطّى** — سطر هادي.
 *  • الكتابة على الخلفية بعد أول تحقق ناجح، مش على مسار الإقلاع.
 *
 * الصيغة (`filesDir/parity/<name>.p8`):
 *   سطر ١: `ZADP8 1 <chunk> <size> <chunks>`
 *   سطر ٢: أول ١٦ حرف من sha256 لكل شريحة، مفصولة بفاصلة
 *   بعده : شرائح XOR لكل مجموعة، بطول <chunk> لكل مجموعة
 */
object Parity {
    const val CHUNK = 256 * 1024
    const val GROUP = 8
    private const val MAGIC = "ZADP8 1"

    private fun pdir(root: File): File = File(root, "parity")
    /**
     * 2026-12-12 (تكافؤ الـAPK): نفس الاسم جوّه أصول الـAPK — `assets/parity/<name>.p8`.
     * بيتولّد وقت البناء بـ`tools/make_apk_parity.py` بنفس الصيغة بالحرف.
     */
    fun apkParityPath(name: String): String = "parity/" + name.replace('/', '_') + ".p8"

    private fun pfile(root: File, name: String): File = File(root, apkParityPath(name))

    fun has(root: File, name: String): Boolean = pfile(root, name).isFile

    /** الملفات الأساسية اللي عندها تكافؤ — للفحص الشامل. */
    fun covered(root: File): List<String> = DataStore.ESSENTIAL.filter { has(root, it) }.sorted()

    fun write(root: File, name: String, src: File): Boolean {
        if (name !in DataStore.ESSENTIAL) return false
        if (!src.isFile || src.length() <= 0) return false
        return try {
            val size = src.length()
            // 2026-12-12 (قرار المالك): الشريحة = min(CHUNK, size). قبل كده ملف ٧٣ بايت كان
            // بيدفع شريحة ٢٥٦ كيلو كاملة (basmala.txt: ٢٦٢,١٤٤ بايت تكافؤ بدل ١٠٦).
            // الصيغة ما اتغيّرتش: <chunk> مكتوب في رأس الملف، والقارئ بيقراه.
            val chunk = minOf(CHUNK.toLong(), size).toInt().coerceAtLeast(1)
            val chunks = ((size + chunk - 1) / chunk).toInt()
            val groups = (chunks + GROUP - 1) / GROUP
            val hashes = StringBuilder()
            val parity = Array(groups) { ByteArray(chunk) }
            val buf = ByteArray(chunk)
            src.inputStream().use { ins ->
                for (i in 0 until chunks) {
                    var n = 0
                    while (n < chunk) {
                        val r = ins.read(buf, n, chunk - n)
                        if (r < 0) break
                        n += r
                    }
                    val md = MessageDigest.getInstance("SHA-256")
                    md.update(buf, 0, n)
                    hashes.append(hex(md.digest()).take(16))
                    if (i < chunks - 1) hashes.append(',')
                    val p = parity[i / GROUP]
                    for (b in 0 until chunk) p[b] = (p[b].toInt() xor (if (b < n) buf[b].toInt() else 0)).toByte()
                }
            }
            val out = java.io.ByteArrayOutputStream()
            out.write("$MAGIC $chunk $size $chunks\n".toByteArray())
            out.write(hashes.toString().toByteArray())
            out.write('\n'.code)
            for (p in parity) out.write(p)
            AtomicIo.write(pfile(root, name), out.toByteArray(), pdir(root))
            true
        } catch (e: Throwable) {
            ErrLog.log("PARITY", "write failed for $name: " + e.javaClass.simpleName)
            false
        }
    }

    /**
     * يحاول إصلاح ملف تالف من التكافؤ. true لو الملف بقى مطابق للـpin.
     * false بهدوء لو مفيش تكافؤ، أو التلف في أكتر من شريحة في نفس المجموعة.
     */
    fun heal(root: File, name: String, dst: File, want: String, size: Long): Boolean {
        val pf = pfile(root, name)
        if (!pf.isFile || !dst.isFile) return false
        try {
            val ins = pf.inputStream()
            try {
                val head = java.io.BufferedReader(java.io.InputStreamReader(ins, Charsets.UTF_8))
                val first = head.readLine() ?: return false
                val hashLine = head.readLine() ?: return false
                if (!first.startsWith(MAGIC)) return false
                val parts = first.split(' ')
                val chunk = parts[2].toInt(); val psize = parts[3].toLong(); val chunks = parts[4].toInt()
                if (chunk <= 0 || chunk > CHUNK || psize != size) return false
                val hashes = hashLine.split(',')
                if (hashes.size != chunks) return false
                val groups = (chunks + GROUP - 1) / GROUP
                val parity = Array(groups) { ByteArray(chunk) }
                for (g in 0 until groups) {
                    var n = 0
                    while (n < chunk) {
                        val r = ins.read(parity[g], n, chunk - n)
                        if (r < 0) break
                        n += r
                    }
                }
                val data = dst.readBytes()
                if (data.size.toLong() != size) return false
                val bad = ArrayList<Int>()
                for (i in 0 until chunks) {
                    val off = i * chunk
                    val n = minOf(chunk, data.size - off).coerceAtLeast(0)
                    val md = MessageDigest.getInstance("SHA-256")
                    md.update(data, off, n)
                    if (hex(md.digest()).take(16) != hashes[i]) bad.add(i)
                }
                if (bad.size != 1) return false
                val i = bad[0]; val g = i / GROUP
                val fixed = ByteArray(chunk)
                System.arraycopy(parity[g], 0, fixed, 0, chunk)
                for (j in g * GROUP until minOf((g + 1) * GROUP, chunks)) {
                    if (j == i) continue
                    val off = j * chunk
                    val n = minOf(chunk, data.size - off).coerceAtLeast(0)
                    for (b in 0 until chunk) {
                        val v = if (b < n) data[off + b].toInt() else 0
                        fixed[b] = (fixed[b].toInt() xor v).toByte()
                    }
                }
                val off = i * chunk
                val n = minOf(chunk, data.size - off).coerceAtLeast(0)
                for (b in 0 until n) data[off + b] = fixed[b]
                AtomicIo.write(dst, data, dst.parentFile)
                if (SafeRead.sha256(dst) == want) {
                    ErrLog.log("PARITY", "healed $name chunk $i from parity")
                    return true
                }
                ErrLog.log("PARITY", "$name healed chunk $i but the file still does not match its pin")
                return false
            } finally {
                ins.close()
            }
        } catch (e: Throwable) {
            ErrLog.log("PARITY", "heal failed for $name: " + e.javaClass.simpleName)
            return false
        }
    }

    /**
     * 2026-12-12 (تكافؤ الـAPK): إصلاح **تيار** — بياخد الأصل من أى مصدر (أصول الـAPK) وتكافؤه،
     * وبيكتب الناتج مصحّحًا. بيشتغل بلا سياق أندرويد، فبيتقاس في JVM.
     *
     * بيرجّع true بس لو sha256 الكاتب كله == [want] — **مش «الشريحة اتصلحت»**.
     * false لو: الشريحة التالفة أكتر من واحدة في نفس المجموعة · التكافؤ ناقص/تالف · الطول غلط · أى استثناء.
     */
    fun healStream(
        open: () -> java.io.InputStream,
        p8: java.io.InputStream,
        want: String,
        out: java.io.OutputStream,
    ): Boolean {
        return try {
            val head = java.io.BufferedReader(java.io.InputStreamReader(p8, Charsets.UTF_8))
            val first = head.readLine() ?: return false
            val hashLine = head.readLine() ?: return false
            if (!first.startsWith(MAGIC)) return false
            val parts = first.split(' ')
            if (parts.size < 5) return false
            val chunk = parts[2].toInt(); val psize = parts[3].toLong(); val chunks = parts[4].toInt()
            if (chunk <= 0 || chunk > CHUNK || chunks <= 0) return false
            val hashes = hashLine.split(',')
            if (hashes.size != chunks) return false
            val groups = (chunks + GROUP - 1) / GROUP
            val parity = Array(groups) { ByteArray(chunk) }
            for (g in 0 until groups) if (readFully(p8, parity[g], chunk) != chunk) return false

            val bad = ArrayList<Int>()
            open().use { ins ->
                val buf = ByteArray(chunk)
                for (i in 0 until chunks) {
                    val n = readFully(ins, buf, chunk)
                    val md = MessageDigest.getInstance("SHA-256")
                    md.update(buf, 0, n)
                    if (hex(md.digest()).take(16) != hashes[i]) bad.add(i)
                }
            }
            // الشريحة الواحدة بس هى اللى XOR بيعرف يعيدها. اتنين فى نفس المجموعة = مستحيل.
            if (bad.size != 1) return false
            val bi = bad[0]
            val bg = bi / GROUP

            val mdAll = MessageDigest.getInstance("SHA-256")
            var total = 0L
            open().use { ins ->
                var i = 0
                while (i < chunks) {
                    if (i / GROUP == bg) {
                        val from = bg * GROUP
                        val to = minOf((bg + 1) * GROUP, chunks)
                        val bufs = ArrayList<ByteArray>()
                        val lens = ArrayList<Int>()
                        for (j in from until to) {
                            val b = ByteArray(chunk)
                            bufs.add(b); lens.add(readFully(ins, b, chunk))
                        }
                        val fixed = ByteArray(chunk)
                        System.arraycopy(parity[bg], 0, fixed, 0, chunk)
                        for (k in bufs.indices) {
                            if (from + k == bi) continue
                            val n = lens[k]
                            for (b in 0 until chunk) {
                                fixed[b] = (fixed[b].toInt() xor (if (b < n) bufs[k][b].toInt() else 0)).toByte()
                            }
                        }
                        for (k in bufs.indices) {
                            val src = if (from + k == bi) fixed else bufs[k]
                            val n = lens[k]
                            out.write(src, 0, n); mdAll.update(src, 0, n); total += n
                        }
                        i = to
                    } else {
                        val b = ByteArray(chunk)
                        val n = readFully(ins, b, chunk)
                        out.write(b, 0, n); mdAll.update(b, 0, n); total += n
                        i++
                    }
                }
            }
            out.flush()
            if (total != psize) return false
            hex(mdAll.digest()) == want
        } catch (e: Throwable) {
            ErrLog.log("PARITY", "healStream failed: " + e.javaClass.simpleName)
            false
        }
    }

    private fun readFully(ins: java.io.InputStream, buf: ByteArray, len: Int): Int {
        var n = 0
        while (n < len) {
            val r = ins.read(buf, n, len - n)
            if (r < 0) break
            n += r
        }
        return n
    }

    private fun hex(b: ByteArray): String {
        val sb = StringBuilder(b.size * 2)
        for (x in b) sb.append(String.format("%02x", x))
        return sb.toString()
    }
}
