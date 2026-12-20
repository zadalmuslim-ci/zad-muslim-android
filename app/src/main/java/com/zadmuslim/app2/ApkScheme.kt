/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import java.io.RandomAccessFile

/**
 * 2026-12-11 (F20/F21): توقيع v2/v3 الحقيقى من ملف الـAPK نفسه.
 *
 * البند القديم `sec_signature_scheme` كان بيعدّ «خطط» مش توقيع: `signingCertificateHistory` (تاريخ تدوير الشهادة)
 * وسطر `n += 0` ميت. النتيجة بند فحص ما ينفعش يفشل — تدليس.
 *
 * الطريقة: بلوك توقيع الـAPK (APK Signing Block) مكتوب فى آخر الملف قبل الـZIP comment:
 *   [8 بايت طول][أزواج][8 بايت نفس الطول]["APK Sig Block 42"]
 * وكل زوج: [8 بايت طول][4 بايت معرّف][القيمة]. معرّفات التوقيع:
 *   v2 = 0x7109871a · v3 = 0xf05368c0 · v3.1 = 0x1b93ad61
 * مفيش بلوك ⇒ APK موقّع v1 بس (JAR signature) — وده «مش v2 ولا v3» بصراحة، مش «مقيس».
 *
 * بلا أندرويد: بيقرا ملف، فبيتقاس على JVM عادى فى `ApkSchemeTest`.
 */
object ApkScheme {
    const val MAGIC = "APK Sig Block 42"
    const val V2 = 0x7109871aL
    const val V3 = 0xf05368c0L
    const val V31 = 0x1b93ad61L
    /** سقف معقول للبلوك: الشجرة بتشحن شهادة واحدة. بلوك أكبر من كده = قراءة مرفوضة، مش ذاكرة مفتوحة. */
    const val MAX_BLOCK = 8L shl 20

    /** v2/v3/v3.1 موجود ولا لأ، وسبب لما الحاجة مش مقاسة. */
    class Found(val v2: Boolean, val v3: Boolean, val v31: Boolean, val why: String = "") {
        /** التوقيع الحديث موجود (v3 أو v2): ده اللى بيحمى محتوى الـAPK كله من العبث. */
        val signedV2orV3: Boolean get() = v2 || v3
        fun line(): String = "v2=" + v2 + " v3=" + v3 + (if (v31) " v3.1=true" else "") + (if (why.isNotEmpty()) " (" + why + ")" else "")
    }

    fun of(f: File): Found {
        val len = f.length()
        if (len < 32) return Found(false, false, false, "الملف أصغر من ٣٢ بايت")
        RandomAccessFile(f, "r").use { raf ->
            val tail = ByteArray(24)
            raf.seek(len - 24); raf.readFully(tail)
            if (String(tail, 8, 16, Charsets.US_ASCII) != MAGIC) return Found(false, false, false, "مفيش APK Sig Block (توقيع v1 بس)")
            val size = leLong(tail, 0)
            if (size < 24 || size > MAX_BLOCK || size > len - 8) return Found(false, false, false, "طول بلوك التوقيع غير معقول: " + size)
            val start = len - size - 8
            // بعد حقل الطول الأول: [الأزواج][نفس الطول][السحر] = size بايت بالظبط.
            val block = ByteArray(size.toInt())
            raf.seek(start + 8); raf.readFully(block)
            var v2 = false; var v3 = false; var v31 = false
            var i = 0
            val end = block.size - 8 - 16                     // آخر ٢٤ بايت: الطول + السحر (اتقروا فوق)
            while (i + 12 <= end) {
                val pairLen = leLong(block, i)
                if (pairLen < 4 || i + 8 + pairLen > end) return Found(v2, v3, v31, "زوج توقيع غير معقول عند " + i)
                val id = leInt(block, i + 8).toLong() and 0xffffffffL
                when (id) {
                    V2 -> v2 = true
                    V3 -> v3 = true
                    V31 -> v31 = true
                }
                i += 8 + pairLen.toInt()
            }
            if (!v2 && !v3 && !v31) return Found(false, false, false, "بلوك التوقيع مفيهوش v2 ولا v3")
            return Found(v2, v3, v31)
        }
    }

    private fun leLong(b: ByteArray, o: Int): Long {
        var v = 0L
        for (i in 0 until 8) v = v or ((b[o + i].toLong() and 0xFF) shl (8 * i))
        return v
    }

    private fun leInt(b: ByteArray, o: Int): Int {
        var v = 0
        for (i in 0 until 4) v = v or ((b[o + i].toInt() and 0xFF) shl (8 * i))
        return v
    }
}
