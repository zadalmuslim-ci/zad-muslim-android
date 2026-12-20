/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2026-12-13 (AI audit): الحارس اللي كان ناقص على مقطع قراءة الختم في `Packs.kt`.
 *
 * `corpusVerdictUncached` كان بينادي `readCapped(stamp.inputStream(), MAX_STAMP_BYTES)` من غير
 * `.use`: المقبض بيفضل مفتوح. كل باقي نداءات `readCapped` في الشجرة بتلفّها في `.use { }`
 * (MosqueIndex · OnThisDay · OemAutostart · OiLib · EmergencyCorner · MushafMap) — المكان ده وحده
 * اللي سقط من القاعدة.
 *
 * القاعدة اللي التست بيثبّتها: **أي `readCapped(` جاي من `inputStream()` لازم يكون ملفوف في
 * `.use {`**. مش بيقيس سلوك وقت التشغيل (المقبض مش ملحوظ من بره)؛ بيقيس اتساق المصدر، زي
 * `AssetPinGuardTest`.
 */
class PacksStampStreamClosedTest {

    private fun source(name: String): File {
        var d = File("").absoluteFile
        repeat(6) {
            val f = File(d, "app/src/main/java/com/zadmuslim/app2/" + name)
            if (f.isFile) return f
            d = d.parentFile ?: d
        }
        throw IllegalStateException("$name مش موجود من " + File("").absolutePath)
    }

    @Test
    fun everyReadCappedFromAStreamIsClosed() {
        val src = source("Packs.kt").readText()
        val offenders = src.lines().filter { it.contains("readCapped(") && it.contains("inputStream()") }
            .filterNot { it.contains(".use") }
        assertTrue(
            "readCapped من inputStream من غير .use (تسريب مقبض):\n" + offenders.joinToString("\n"),
            offenders.isEmpty()
        )
    }

    @Test
    fun theCorpusStampReadUsesUse() {
        val src = source("Packs.kt").readText()
        assertTrue(
            "قراءة الختم لازم تكون stamp.inputStream().use { readCapped(it, …) }",
            src.contains("stamp.inputStream().use {")
        )
    }
}
