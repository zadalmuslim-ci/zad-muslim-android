/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File

/**
 * Every data read in the app goes through here (ع١). A file bigger than [MAX_BYTES] is refused before it is read,
 * so an oversized or corrupt file fails as one item instead of taking the process down with an OOM.
 *
 * The cap is measured, not guessed: the largest real file in the shipped packs is 7,436,687 bytes
 * (data/tafsir_baghawi.js, from the pack index of zad_corpus.pack: 2,385 entries, 534,425,551 bytes raw),
 * so 32 MiB is 4.3x the largest real file and no book is locked out.
 */
object SafeRead {
    const val MAX_BYTES: Long = 32L * 1024 * 1024
    /** Caps measured from the shipped tree (V8): largest content file 1,862,848 · largest .js 7,436,687 ·
     *  largest pack 41,485,239 · largest manifest well under 1 MiB. */
    const val MAX_CONTENT: Long = 8L * 1024 * 1024
    // 2026-12-12: سقف مستقل لفهرس البحث. المضغوط 6,288,606 بايت و`MAX_CONTENT` 8 ميجا — الفرق ٢٫١ ميجا
    // بس، وأي نمو في الفهرس بيخلّي **كل** قراءة تترفض ويقول «الفهرس لسه ما اتبناش». الفهرس ملف مشحون
    // بحجم معروف، وسقفه مايتساويش بسقف ملفات المحتوى.
    const val MAX_INDEX: Long = 32L * 1024 * 1024
    const val MAX_MANIFEST: Long = 1L * 1024 * 1024
    const val MAX_PACK: Long = 64L * 1024 * 1024

    /** A file on disk: its length is known, so the check comes before a single byte is read. */
    fun text(f: File): String {
        val n = f.length()
        if (n > MAX_BYTES) throw java.io.IOException("${f.name} is $n bytes, over the $MAX_BYTES limit")
        return text(f.reader())
    }

    /** A stream that has no length (an asset, /proc): it stops the moment the budget is gone. */
    fun text(r: java.io.Reader): String = r.use { rd ->
        val sb = StringBuilder(); val buf = CharArray(1 shl 16); var total = 0L
        while (true) {
            val n = rd.read(buf); if (n < 0) break
            total += n
            if (total > MAX_BYTES) throw java.io.IOException("data over the $MAX_BYTES byte limit")
            sb.append(buf, 0, n)
        }
        sb.toString()
    }

    /**
     * Bytes from a stream whose length is unknown (an asset, a zip entry, a decoded buffer): the read stops the moment
     * [max] is crossed, before the extra memory is allocated, and the failure is reported to the reader (V8).
     */
    fun bytes(r: java.io.InputStream, max: Long): Res<ByteArray> = r.use { i ->
        val out = java.io.ByteArrayOutputStream(1 shl 16)
        val buf = ByteArray(1 shl 16)
        var total = 0L
        try {
            while (true) {
                val n = i.read(buf); if (n < 0) break
                total += n
                if (total > max) return@use Faults.bad("read_big", Faults.MSG_CONTENT, java.io.IOException("stream over the $max byte limit"))
                out.write(buf, 0, n)
            }
            Res.Ok(out.toByteArray())
        } catch (e: Exception) { Faults.bad("read_io", Faults.MSG_CONTENT, e) }
    }

    /** Bytes of a file on disk: its length is known, so an oversized file is refused before a byte is read. */
    fun bytes(f: File, max: Long = MAX_BYTES): Res<ByteArray> {
        val n = f.length()
        if (n > max) return Faults.bad("file_big", Faults.MSG_CONTENT, java.io.IOException("${f.name} is $n bytes, over the $max limit"))
        return bytes(f.inputStream(), max)
    }

    /** The bytes, or null after the failure has been reported: for call sites whose contract is "not readable". */
    fun bytesOrNull(r: java.io.InputStream, max: Long): ByteArray? = (bytes(r, max) as? Res.Ok)?.v

    fun bytesOrNull(f: File, max: Long = MAX_BYTES): ByteArray? = (bytes(f, max) as? Res.Ok)?.v

    /** A streamed sha256: a fingerprint never needs the whole file in memory, and it cannot be blown up (V8). */
    fun sha256(f: File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i -> val buf = ByteArray(1 shl 16); while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
