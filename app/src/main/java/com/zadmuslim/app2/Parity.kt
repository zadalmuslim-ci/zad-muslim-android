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
    private fun pfile(root: File, name: String): File = File(pdir(root), name.replace('/', '_') + ".p8")

    fun has(root: File, name: String): Boolean = pfile(root, name).isFile

    /** الملفات الأساسية اللي عندها تكافؤ — للفحص الشامل. */
    fun covered(root: File): List<String> = DataStore.ESSENTIAL.filter { has(root, it) }.sorted()

    fun write(root: File, name: String, src: File): Boolean {
        if (name !in DataStore.ESSENTIAL) return false
        if (!src.isFile || src.length() <= 0) return false
        return try {
            val size = src.length()
            val chunks = ((size + CHUNK - 1) / CHUNK).toInt()
            val groups = (chunks + GROUP - 1) / GROUP
            val hashes = StringBuilder()
            val parity = Array(groups) { ByteArray(CHUNK) }
            val buf = ByteArray(CHUNK)
            src.inputStream().use { ins ->
                for (i in 0 until chunks) {
                    var n = 0
                    while (n < CHUNK) {
                        val r = ins.read(buf, n, CHUNK - n)
                        if (r < 0) break
                        n += r
                    }
                    val md = MessageDigest.getInstance("SHA-256")
                    md.update(buf, 0, n)
                    hashes.append(hex(md.digest()).take(16))
                    if (i < chunks - 1) hashes.append(',')
                    val p = parity[i / GROUP]
                    for (b in 0 until CHUNK) p[b] = (p[b].toInt() xor (if (b < n) buf[b].toInt() else 0)).toByte()
                }
            }
            val out = java.io.ByteArrayOutputStream()
            out.write("$MAGIC $CHUNK $size $chunks\n".toByteArray())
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
                if (chunk != CHUNK || psize != size) return false
                val hashes = hashLine.split(',')
                if (hashes.size != chunks) return false
                val groups = (chunks + GROUP - 1) / GROUP
                val parity = Array(groups) { ByteArray(CHUNK) }
                for (g in 0 until groups) {
                    var n = 0
                    while (n < CHUNK) {
                        val r = ins.read(parity[g], n, CHUNK - n)
                        if (r < 0) break
                        n += r
                    }
                }
                val data = dst.readBytes()
                if (data.size.toLong() != size) return false
                val bad = ArrayList<Int>()
                for (i in 0 until chunks) {
                    val off = i * CHUNK
                    val n = minOf(CHUNK, data.size - off).coerceAtLeast(0)
                    val md = MessageDigest.getInstance("SHA-256")
                    md.update(data, off, n)
                    if (hex(md.digest()).take(16) != hashes[i]) bad.add(i)
                }
                if (bad.size != 1) return false
                val i = bad[0]; val g = i / GROUP
                val fixed = ByteArray(CHUNK)
                System.arraycopy(parity[g], 0, fixed, 0, CHUNK)
                for (j in g * GROUP until minOf((g + 1) * GROUP, chunks)) {
                    if (j == i) continue
                    val off = j * CHUNK
                    val n = minOf(CHUNK, data.size - off).coerceAtLeast(0)
                    for (b in 0 until CHUNK) {
                        val v = if (b < n) data[off + b].toInt() else 0
                        fixed[b] = (fixed[b].toInt() xor v).toByte()
                    }
                }
                val off = i * CHUNK
                val n = minOf(CHUNK, data.size - off).coerceAtLeast(0)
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

    private fun hex(b: ByteArray): String {
        val sb = StringBuilder(b.size * 2)
        for (x in b) sb.append(String.format("%02x", x))
        return sb.toString()
    }
}
