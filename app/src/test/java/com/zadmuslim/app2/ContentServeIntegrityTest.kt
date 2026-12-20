/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * 2026-12-11 — المحتوى اللى بيتقدّم للقارئ.
 * الفحص الخفيف عند الإقلاع بيقارن الحجم ووقت التعديل بس (Guard.kt:125)، فالملف اللى اتغيّر بنفس الطول
 * ونفس الوقت كان بيتقدّم من غير ما يتقاس أبدًا. دلوقتى `DataStore.read` بيبصم الملف المثبّت مرة واحدة
 * فى العملية قبل ما يقدّمه، ولو ما طابقش بيرجّعه من الأصل أو يوقف بخطأ ظاهر — مش نص متغيّر.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ContentServeIntegrityTest {
    @Test fun aFileChangedAtTheSameSizeAndMtimeIsNotServed() {
        val app = RuntimeEnvironment.getApplication()
        DataStore.init(app, force = true)
        val name = Integrity.FILES.keys.firstOrNull { n ->
            !n.endsWith(".pack") && n !in DataStore.report.servedFromOriginal && File(DataStore.dir, n).isFile
        }
        if (name == null) { println("SERVE skipped=no_plain_content_file (assets absent from this tree)"); return }
        val f = File(DataStore.dir, name)
        val original = f.readText()
        val size = f.length()
        val mtime = f.lastModified()
        if (original.isEmpty()) { println("SERVE skipped=empty_file $name"); return }
        val tampered = (if (original[0] == 'x') 'y' else 'x') + original.substring(1)
        f.writeText(tampered)
        f.setLastModified(mtime)
        assertEquals("العبث لازم يحافظ على الطول", size, f.length())
        assertEquals("العبث لازم يحافظ على وقت التعديل", mtime, f.lastModified())
        // مفيش init تانى: ده مسار القراءة نفسه (verifyServed)، مش الفحص الكامل.
        val served = try { DataStore.read(name) } catch (e: java.io.IOException) { null }
        assertNotEquals("محتوى متغيّر بنفس الطول والوقت ما يتقدّمش للقارئ", tampered, served)
        if (served != null) assertEquals("لازم يترجّع الأصل من الـassets", original, served)
        println("SERVE name=$name served=" + (served != null))
    }
}
