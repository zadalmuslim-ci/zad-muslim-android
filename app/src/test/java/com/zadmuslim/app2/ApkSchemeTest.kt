/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2026-12-11 (F20/F21): البند `sec_signature_scheme` لازم يقيس توقيع v2/v3 الحقيقى من ملف الـAPK،
 * مش «خطط» ولا تاريخ تدوير. صافى: بيبني ملفات APK صناعية ببلوك توقيع حقيقى الشكل.
 */
class ApkSchemeTest {

    private fun apk(pairs: List<Pair<Long, ByteArray>>): File {
        val f = File.createTempFile("apkscheme", ".apk"); f.deleteOnExit()
        val body = "PK\u0003\u0004 fake zip body".toByteArray(Charsets.ISO_8859_1)
        val pairsBytes = java.io.ByteArrayOutputStream()
        for ((id, v) in pairs) {
            val h = java.nio.ByteBuffer.allocate(12).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            h.putLong(4L + v.size); h.putInt(id.toInt()); pairsBytes.write(h.array()); pairsBytes.write(v)
        }
        val p = pairsBytes.toByteArray()
        val size = p.size + 8 + 16
        val out = java.io.ByteArrayOutputStream()
        out.write(body)
        val h = java.nio.ByteBuffer.allocate(8).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        h.putLong(size.toLong()); out.write(h.array())
        out.write(p)
        out.write(h.array())
        out.write(ApkScheme.MAGIC.toByteArray(Charsets.US_ASCII))
        f.writeBytes(out.toByteArray())
        return f
    }

    @Test fun aV3BlockIsSeenAsV3() {
        val r = ApkScheme.of(apk(listOf(ApkScheme.V3 to byteArrayOf(1, 2, 3))))
        assertTrue(r.v3); assertFalse(r.v2); assertTrue(r.signedV2orV3)
        assertTrue(r.line(), r.line().contains("v3=true"))
    }

    @Test fun aV2BlockIsSeenAsV2() {
        val r = ApkScheme.of(apk(listOf(ApkScheme.V2 to byteArrayOf(9))))
        assertTrue(r.v2); assertFalse(r.v3); assertTrue(r.signedV2orV3)
    }

    @Test fun bothBlocksAreReportedSeparately() {
        val r = ApkScheme.of(apk(listOf(ApkScheme.V2 to byteArrayOf(1), ApkScheme.V3 to byteArrayOf(2), ApkScheme.V31 to byteArrayOf(3))))
        assertTrue(r.v2); assertTrue(r.v3); assertTrue(r.v31)
    }

    @Test fun anApkWithNoSigningBlockSaysSoInsteadOfPassing() {
        val f = File.createTempFile("apkscheme", ".apk"); f.deleteOnExit()
        f.writeBytes("PK\u0003\u0004 no signing block here, just a zip".toByteArray(Charsets.ISO_8859_1))
        val r = ApkScheme.of(f)
        assertFalse("ما يعدّيش على v1", r.signedV2orV3)
        assertTrue(r.line(), r.line().contains("v1"))
    }

    @Test fun aBlockWithOnlyUnknownPairsDoesNotCountAsSigned() {
        val r = ApkScheme.of(apk(listOf(0x12345678L to byteArrayOf(7))))
        assertFalse(r.signedV2orV3)
        assertTrue(r.line(), r.line().contains("v2") && r.line().contains("v3"))
    }

    @Test fun aTruncatedOrAbsurdBlockIsRefusedWithAReason() {
        val f = File.createTempFile("apkscheme", ".apk"); f.deleteOnExit()
        val body = ByteArray(64) { 0x41 }
        f.writeBytes(body)
        // طول بلوك ضخم بلا جسم: لازم «غير معقول» مش قراءة ٢ جيجا
        val h = java.nio.ByteBuffer.allocate(8).order(java.nio.ByteOrder.LITTLE_ENDIAN); h.putLong(1L shl 40)
        val out = java.io.ByteArrayOutputStream(); out.write(body); out.write(h.array()); out.write(ApkScheme.MAGIC.toByteArray(Charsets.US_ASCII))
        f.writeBytes(out.toByteArray())
        val r = ApkScheme.of(f)
        assertFalse(r.signedV2orV3)
        assertTrue(r.line(), r.line().contains("غير معقول"))
    }
}
