/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * 2026-12-13 (main): الثابت اللي التطبيق بيقيس بيه ملف المحتوى لازم يتقاس هو نفسه على **الملف الحقيقي**.
 *
 * العيب اللي بتمنعه: `CorpusImport.BYTES` كان `68,560,422` على `main` والحزمة الحقيقية `118,043,939`،
 * والمقارنة مساواة بالظبط ⇒ الاستيراد **مستحيل ينجح**، والرسالة بتقول للمستخدم «الملف المختار أكبر من
 * المتوقع… تأكد إنك اخترت الملف الصح» — بتلومه على غلط التطبيق. و`sizeLine()` بتعرض ٦٥٫٤ ميجا بدل ١١٢٫٦.
 *
 * القاعدة: مفيش رقم بايتس مكتوب بالإيد بيتصدّق — بيتقارن بالأصل، والبصمة هي الإثبات.
 * التست بيقرا نفس الحزمة اللي التطبيق بيشحنها (`CorpusPath.pack()`)، ولو الحزمة مش موجودة **بيفشل
 * باسمها**: «مش مقيس» مش نجاح.
 */
class CorpusImportSizeTest {

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s ->
            val b = ByteArray(1 shl 20)
            while (true) { val n = s.read(b); if (n <= 0) break; md.update(b, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    @Test fun theByteConstantEqualsTheShippedPack() {
        val pack = CorpusPath.pack()
        assertEquals(
            "CorpusImport.BYTES = ${CorpusImport.BYTES} والحزمة الحقيقية ${pack.length()} بايت (${pack.path}) — " +
                "الرقم المكتوب بالإيد مش مطابق للأصل، والاستيراد هيقع على المستخدم الصح",
            pack.length(), CorpusImport.BYTES,
        )
    }

    @Test fun theShaConstantEqualsTheShippedPack() {
        val pack = CorpusPath.pack()
        assertEquals(
            "CorpusImport.EXPECTED_SHA مش مطابق لبصمة الحزمة الحقيقية (${pack.path}) — البصمة هي الإثبات",
            sha256(pack), CorpusImport.EXPECTED_SHA,
        )
    }

    @Test fun theSizeLineIsDerivedFromTheSameConstant() {
        val line = CorpusImport.sizeLine()
        val mb = "%.1f".format(java.util.Locale.US, CorpusImport.BYTES / 1_048_576.0)
        assertTrue("سطر الحجم مش محسوب من الثابت: $line", line.contains(mb))
        assertTrue(
            "سطر الحجم مش فيه البايتات: $line",
            line.contains(java.lang.String.format(java.util.Locale.US, "%,d", CorpusImport.BYTES)),
        )
    }

    @Test fun aStaleLowerConstantStillLetsTheRealFileThrough() {
        // ثابت أقدم وأصغر من الملف الحقيقي: البصمة هي الحكم، والحجم بيمنع الناقص بس.
        val real = 118_043_939L
        val stale = 68_560_422L
        assertTrue("ملف كامل بصحة الحجم مش بيتقبل بسبب ثابت قديم", CorpusImportPolicy.lengthMatches(real, stale))
        assertTrue("ملف ناقص لازم يترفض", !CorpusImportPolicy.lengthMatches(stale, real))
    }
}
