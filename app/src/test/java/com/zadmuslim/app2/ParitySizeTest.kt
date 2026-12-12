/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * قياس حجم التكافؤ **الفعلي**، مش محسوب.
 *
 * القرار (main، 2026-12-12): تكافؤ للمحتوى الأساسي بس. الرقم اللي بيبنى عليه القرار لازم
 * يطلع من تشغيل: حجم `parity/<name>.p8` ونسبته للأصل، وعدد الملفات الأساسية اللي عندها تكافؤ.
 * التست بيطبع الأرقام في اللوج (سطور `PARITY_MEASURED …`) عشان حد يقدر يقراها من الـCI.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ParitySizeTest {

    @Test fun paritySizeAndCoverageAreMeasured() {
        val root = File(System.getProperty("java.io.tmpdir"), "zad-parity-" + System.nanoTime())
        root.mkdirs()
        try {
            // ملف أساسي حقيقي من الشجرة (أو من مجلد البيانات لو الإقلاع سبق).
            val name = "quran.js"
            val src = File(DataStore.dir, name).takeIf { it.isFile }
                ?: File(root, name).also { it.writeBytes(ByteArray(1 shl 20) { (it * 31).toByte() }) }
            assertTrue("الملف المصدر مش موجود: $src", src.isFile)

            val ok = Parity.write(root, name, src)
            assertTrue("Parity.write رجعت false لملف أساسي", ok)
            val pf = File(File(root, "parity"), "quran.js.p8")
            assertTrue("ملف التكافؤ مش موجود", pf.isFile)

            val ratio = 100.0 * pf.length() / src.length()
            println("PARITY_MEASURED file=$name src=${src.length()} parity=${pf.length()} ratio=%.2f%%".format(ratio))
            println("PARITY_MEASURED covered=${Parity.covered(root).size} essential=${DataStore.ESSENTIAL.size}")

            // الناموس: التكافؤ مش أكبر من الأصل، وبيقدر يعيد بناء شريحة واحدة تالفة.
            assertTrue("التكافؤ أكبر من الأصل: ${pf.length()} > ${src.length()}", pf.length() <= src.length())
            val bytes = src.readBytes()
            bytes[bytes.size / 2] = (bytes[bytes.size / 2].toInt() xor 0x5A).toByte()
            src.writeBytes(bytes)
            assertFalse("الملف بعد التخريب لسه مطابق للـpin؟", SafeRead.sha256(src) == Integrity.FILES.getValue(name).first)
            val healed = Parity.heal(root, name, src, Integrity.FILES.getValue(name).first, Integrity.FILES.getValue(name).second)
            assertTrue("التكافؤ ما قدرش يعيد بناء شريحة واحدة تالفة", healed)
            assertEquals("الملف بعد الإصلاح مش مطابق للـpin",
                Integrity.FILES.getValue(name).first, SafeRead.sha256(src))
        } finally {
            root.deleteRecursively()
        }
    }
}
