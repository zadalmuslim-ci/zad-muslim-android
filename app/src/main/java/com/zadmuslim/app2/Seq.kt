/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * 2026-12-11 (F4، النصف الثانى): عدّاد الرجوع للخلف. بلا أندرويد، مقيس في SeqTest.
 *
 * الـAAD بيمنع نقل البلوب من ملف لملف، لكنه ما بيمنعش إرجاع نسخة قديمة من نفس الملف (rollback). كل بلوب بقى
 * جوّاه عدّاد متزايد: `ZAD1` + 8 بايت عدّاد + النص. البلوب اللى عدّاده أقدم من اللى اتشاف قبل كده بيترفض.
 */
object Seq {
    private val MAGIC = byteArrayOf(0x5A, 0x41, 0x44, 0x31) // "ZAD1"

    fun frame(n: Long, payload: ByteArray): ByteArray {
        val out = ByteArray(12 + payload.size)
        System.arraycopy(MAGIC, 0, out, 0, 4)
        for (i in 0 until 8) out[4 + i] = ((n ushr (56 - 8 * i)) and 0xFF).toByte()
        System.arraycopy(payload, 0, out, 12, payload.size)
        return out
    }

    /** (العدّاد أو null لبلوب قديم بلا عدّاد، النص). */
    fun unframe(blob: ByteArray): Pair<Long?, ByteArray> {
        if (blob.size < 12) return null to blob
        for (i in 0 until 4) if (blob[i] != MAGIC[i]) return null to blob
        var n = 0L
        for (i in 0 until 8) n = (n shl 8) or (blob[4 + i].toLong() and 0xFF)
        return n to blob.copyOfRange(12, blob.size)
    }

    /** البلوب مقبول لو عدّاده ≥ اللى اتشاف. الأقدم = إرجاع للخلف. */
    fun verdict(seen: Long, incoming: Long): Boolean = incoming >= seen
}
