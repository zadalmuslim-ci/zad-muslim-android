/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.ByteArrayInputStream
import java.security.MessageDigest
import org.tukaani.xz.LZMAInputStream

/** Reader for the old tree's lazy data files (LZMA-alone, unknown size with end marker). Decode only on use; result cached; sha256 of the decoded bytes is checked against a trusted value when given. */
object LazyData {
    sealed class Result {
        class Ok(val bytes: ByteArray) : Result()
        class Bad(val reason: String) : Result()
    }
    private val cache = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    /** Decoded-output cap. Measured: the largest real .lzma decodes to 1,862,848 bytes, so 32 MiB is 18x the largest
     *  real file and no book is locked out. The cap is on the OUTPUT: capping the compressed input does not bound it. */
    const val MAX_DECODED: Long = 32L * 1024 * 1024

    /** Decodes LZMA-alone. The loop stops the moment the output crosses [MAX_DECODED], so a small file that expands to
     *  gigabytes fails as one Bad instead of taking the process down (V8: decompression bomb). */
    fun decode(compressed: ByteArray): Result = try {
        LZMAInputStream(ByteArrayInputStream(compressed)).use { i ->
            val out = java.io.ByteArrayOutputStream(1 shl 16)
            val buf = ByteArray(1 shl 16)
            var total = 0L
            while (true) {
                val n = i.read(buf); if (n < 0) break
                total += n
                if (total > MAX_DECODED) {
                    Faults.bad("lzma_bomb", Faults.MSG_CONTENT, java.io.IOException("decoded output over the $MAX_DECODED byte limit"))
                    return Result.Bad("lzma_bomb")
                }
                out.write(buf, 0, n)
            }
            Result.Ok(out.toByteArray())
        }
    } catch (e: Exception) {
        ErrLog.log("lazy.decode", "decode failed: " + e.javaClass.simpleName + " — " + e.message)
        Result.Bad("decode failed: " + e.javaClass.simpleName)
    }
    /** FailClosed: any mismatch returns Bad and nothing is cached. */
    fun load(key: String, compressed: ByteArray, expectedSha: String?): Result {
        cache[key]?.let { return Result.Ok(it) }
        val r = decode(compressed)
        if (r !is Result.Ok) return r
        if (expectedSha != null && sha256Hex(r.bytes) != expectedSha) return Result.Bad("sha256 mismatch for $key")
        cache[key] = r.bytes; return r
    }
    /** بايتات الكاش المفكوك دلوقتي — مقيسة من الخريطة نفسها، مش تقدير. */
    fun cacheBytes(): Long = cache.values.sumOf { it.size.toLong() }

    /** عدد المدخلات المفكوكة (للاختبار والتقرير). */
    fun cacheEntries(): Int = cache.size

    /**
     * تفريغ كاش النصوص المفكوكة. النص بيتفك تاني عند أول طلب بنفس التحقق (sha256)، فمفيش فقدان محتوى؛
     * الفايدة إن رام التطبيق ترجع للنظام من غير ما نلمس أي ملف ولا نطلب صلاحية.
     * بترجّع البايتات اللي اتحرّرت.
     */
    fun trimCache(): Long {
        val freed = cacheBytes()
        cache.clear()
        return freed
    }

    /** Test-facing alias. The one implementation is the top-level sha256Hex in Guard.kt. */
    fun sha256Hex(b: ByteArray): String = com.zadmuslim.app2.sha256Hex(b)
}
