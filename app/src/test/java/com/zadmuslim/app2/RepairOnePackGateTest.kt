/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بوابة (2026-12-12): ممنوع أي مسار في الكود يستدعي `DataStore.repairOne` على ملف `.pack`.
 *
 * السبب: الحزم بتتقرا من مكانها في الـAPK ومابينسخهاش (DataStore.init، قرار 2026-12-11). أي نداء
 * `repairOne` على حزمة بينسخها على جهاز المستخدم (~٥٦ ميجا للحزم التلاتة) وبيحوّل «فحص» لمشكلة مساحة.
 * القاعدة بتتقاس على النص: كل نداء `repairOne(` لازم يكون جوّه دالة فيها استثناء الحزم (`".pack"`)
 * قبل النداء.
 *
 * **كاناري:** نداء غير محمي مزروع لازم يوقّع أحمر.
 */
class RepairOnePackGateTest {

    private val dir = File("src/main/java/com/zadmuslim/app2")
    private val sources: List<File> = dir.listFiles { f -> f.name.endsWith(".kt") }!!.toList()

    /** كود بلا تعليقات: نداء جوّه تعليق مش نداء. */
    private fun code(f: File): List<String> =
        f.readText().lines().filterNot { it.trimStart().startsWith("//") || it.trimStart().startsWith("*") }

    /** النداءات اللي مفيش استثناء للحزم في الـ٣٠ سطر اللي قبلها. */
    private fun unguarded(files: List<File>): List<String> {
        val out = ArrayList<String>()
        for (f in files) {
            val lines = code(f)
            lines.forEachIndexed { i, line ->
                if (!line.contains("repairOne(")) return@forEachIndexed
                if (line.contains("fun repairOne")) return@forEachIndexed
                val window = lines.subList(maxOf(0, i - 30), i + 1).joinToString("\n")
                // 2026-12-14: الاستثناء ليه شكلين في الكود: سلسلة `".pack"` في المكان نفسه، أو دالة
                // الحماية `covers(name)` اللي بترجّع false للحزم (PeriodicCheck.kt). التاني كان بيتحسب
                // نداء غير محمي، فالبوابة كانت بتحمرّ على الكود الصح.
                val guarded = window.contains(".pack") || window.contains("covers(")
                if (!guarded) out.add(f.name + ":" + (i + 1))
            }
        }
        return out
    }

    @Test fun everyRepairCallIsGuardedAgainstSealedPacks() {
        val bad = unguarded(sources)
        assertEquals("نداء repairOne مش محمي باستثناء الحزم: " + bad, 0, bad.size)
    }

    @Test fun canaryAnUnguardedCallIsCaught() {
        val fake = File.createTempFile("packcanary", ".kt")
        fake.writeText("fun x(name: String, e: Pair<String, Long>) { DataStore.repairOne(name, e) }\n")
        try {
            assertTrue("الكاناري عدّى — البوابة مش شايفة النداء غير المحمي", unguarded(listOf(fake)).isNotEmpty())
        } finally {
            fake.delete()
        }
    }
}
