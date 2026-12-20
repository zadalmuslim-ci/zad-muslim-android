/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * **قتل العملية في نص الكتابة** — وعدّ الصفوف اللي خلصت فعلًا.
 *
 * القاعدة (مقيسة ٢٠٢٦-١٢-١٤): أداة كانت بتجمع كل النتائج في الذاكرة وتكتبها في الآخر، فقتل الجوب في
 * النص ضيّع **كل** القياس. المطلوب هنا: الصفوف على القرص = الصفوف اللي خلصت، **مش** صفر ومش خليط.
 *
 * التست بيقتل **عملية حقيقية** (`destroyForcibly`) وهي بتكتب، وبيقارن:
 *  ١) عدد السطور على القرص = عدد السطور اللي الطفل أعلن إنها خلصت (فرق سطر واحد كأقصى:
 *     القتل ممكن يقع بين الكتابة والإعلان).
 *  ٢) مفيش سطر مقطوع (`lastPartial == null`) — يعني مفيش كتابة نصف-طريق.
 *  ٣) الكتابة بعد القتل لسه شغالة والملف مقروء (الملف ما اتقفلش على حالة تالفة).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RowDurabilityKillTest {

    private fun childClasspath(): String = System.getProperty("java.class.path").orEmpty()

    @Test fun killingTheWriterKeepsExactlyTheCompletedRows() {
        val dir = File(RuntimeEnvironment.getApplication().cacheDir, "rowkill").apply { mkdirs() }
        val file = File(dir, "rows_${System.nanoTime()}.tsv")
        if (file.exists()) file.delete()
        val java = File(File(System.getProperty("java.home"), "bin"), "java").absolutePath
        val p = ProcessBuilder(java, "-cp", childClasspath(), "com.zadmuslim.app2.RowKillChild",
            file.absolutePath, "20000")
            .redirectErrorStream(true)
            .start()
        var announced = 0
        var killed = false
        try {
            p.inputStream.bufferedReader().use { r ->
                while (true) {
                    val line = r.readLine() ?: break
                    if (line.startsWith("ROW ")) {
                        announced++
                        // نقتل بعد ٦٠ سطر: العدد مش مهم، المهم إن القتل وقع في نص الشغل
                        if (announced >= 60 && !killed) {
                            p.destroyForcibly()
                            killed = true
                            break
                        }
                    } else if (line.startsWith("FAIL")) {
                        throw AssertionError("الطفل فشل في الكتابة: $line")
                    }
                }
            }
        } finally {
            p.destroyForcibly()
            p.waitFor()
        }
        assertTrue("الطفل ما اتقتلش — التست مش بيقيس قتل", killed)
        val onDisk = RowsFile.count(file)
        assertNull("فيه سطر مقطوع على القرص — الكتابة مش ذرّية", RowsFile.lastPartial(file))
        assertTrue("صفر سطر على القرص بعد $announced سطر خلصوا — كل القياس ضاع", onDisk > 0)
        assertTrue(
            "الصفوف على القرص ($onDisk) مش مطابقة لللي خلص ($announced)",
            onDisk == announced || onDisk == announced + 1
        )
        // الكتابة بعد القتل: الملف لسه سليم وقابل للإضافة
        assertTrue("الكتابة بعد القتل فشلت — الملف اتقفل على حالة تالفة", RowsFile.append(file, "after-kill\t0"))
        assertEquals(onDisk + 1, RowsFile.count(file))
    }

    @Test fun aFailedRowIsReportedAndNotCounted() {
        val dir = File(RuntimeEnvironment.getApplication().cacheDir, "rowfail").apply { mkdirs() }
        val file = File(dir, "rows_fail.tsv")
        if (file.exists()) file.delete()
        assertTrue(RowsFile.append(file, "first"))
        val okBefore = RowsFile.count(file)
        // الكتابة على مسار مجلد مستحيل (المجلد نفسه ملف) ⇒ لازم ترجع false، والعدّ ما يتغيّرش
        val blocked = File(dir, "blocked").apply { writeText("x") }
        val bad = File(blocked, "rows.tsv")
        assertTrue("كتابة على مسار مستحيل رجعت نجاح", !RowsFile.append(bad, "row"))
        assertEquals(okBefore, RowsFile.count(file))
    }
}
