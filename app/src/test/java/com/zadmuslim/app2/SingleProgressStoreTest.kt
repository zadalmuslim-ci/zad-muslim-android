/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * مخزن تقدّم واحد للحفظ — تست ثابت (JVM، بلا أندرويد ولا Robolectric).
 *
 * العيب اللي اتولد منه (٢٠٢٦-١٢-١٢): كان في جدولين تقدّم (`HifzStore` و`HifzSrs`)،
 * فمراجعة في «ورد الختمة» ما كانتش بتوصل لـ«ورد المراجعة». التست بيمنع رجوع الجدول
 * التاني، وبيمنع أي كتابة لجدول المراجعة من برّه [HifzStore].
 *
 * البوابة G155 في `tools/gates.py` بتقيس نفس الناموس على الشجرة الكاملة؛ التست ده
 * بيخلي الكسر يبان في كومبايل التستات كمان، مش في البوابة بس.
 */
class SingleProgressStoreTest {

    private val main = File("src/main/java/com/zadmuslim/app2")

    /** الكود بلا تعليقات — نفس قاعدة البوابة: التعليق اللي بيشرح العيب مش عيب. */
    private fun code(f: File): String {
        val raw = f.readText()
        val noBlock = raw.replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
        return noBlock.lines().joinToString("\n") { it.substringBefore("//") }
    }

    private fun sources(): List<File> =
        main.listFiles { f -> f.isFile && f.name.endsWith(".kt") }?.sortedBy { it.name } ?: emptyList()

    @Test fun theAppHasNoSecondProgressTable() {
        val files = sources()
        assertTrue("مفيش كود تطبيق في " + main.absolutePath, files.isNotEmpty())
        val second = files.filter { f ->
            val t = code(f)
            t.contains("HifzSrs") || t.contains("\"srs_") || t.contains("'srs_")
        }.map { it.name }
        assertEquals("جدول تقدّم تاني في: " + second, 0, second.size)
        println("PROGRESS_STORES=1 SECOND_STORES=" + second.size)
    }

    @Test fun everyProgressWriteGoesThroughTheOneStore() {
        val writers = sources().filter { code(it).contains("HifzCodec.encode(") }.map { it.name }
        assertEquals("كتابة جدول المراجعة من برّه HifzStore: " + writers, listOf("HifzStore.kt"), writers)
        println("PROGRESS_WRITERS=" + writers.joinToString(","))
    }

    @Test fun theOneStoreMigratesTheLegacyTableExactlyOnce() {
        val t = File(main, "HifzStore.kt").readText()
        assertTrue("الترحيل مش موصول في loadDeck", t.contains("HifzLegacy.migrate("))
        assertTrue("علامة الترحيل مش بتتقري", t.contains("HifzLegacy.MIGRATED_KEY"))
        assertTrue("مفيش مسار تقييم واحد", t.contains("fun review("))
        println("MIGRATION=wired REVIEW_PATH=one")
    }
}
