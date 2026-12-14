/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * الحارس على الحلقة اللي وقفت الشجرة (2026-12-14).
 *
 * العطل: `TopicIndex.BYTES`/`SHA256` كانوا مكتوبين بالإيد وقديمين، و`load()` بعد كل فشل بيسيب `model = null`.
 * و`ScreenDef("topics")` الـlabel بتنادي `load()` في **كل پروب** — يعني قراءة ٢٦٠ كيلو + SHA-256 مع كل دورة
 * recomposition، فالشجرة ما بتهداش (`Compose did not get idle`) و١٤ تست وقع على ٦ كلاسات مش مترابطة.
 *
 * القياس هنا **بلا جهاز وبلا Robolectric**: `load()` بتاخد دالة قراءة، فبنمرّر عدّاد مكان الأصل ونقيس
 * كام مرة الملف بيتقرا فعلاً. المتوقع: **قراءة واحدة** مهما نادينا. قبل الإصلاح كان العدد = عدد النداءات.
 */
class TopicIndexReadsTest {

    private fun assetText(): String {
        val candidates = listOf(
            File("src/main/assets/topic_index.js"),
            File("app/src/main/assets/topic_index.js"),
        )
        val f = candidates.firstOrNull { it.isFile }
        assertTrue("أصل الفهرس مش موجود في أي مسار متوقع: " + candidates.joinToString { it.absolutePath }, f != null)
        return f!!.readText()
    }

    @Test
    fun theLabelNeverReadsTheAssetTwice() {
        val text = assetText()
        var reads = 0
        val counting: (String) -> String? = { reads++; text }

        // نفس اللي الـlabel بتعمله في كل پروب.
        repeat(50) {
            if (!TopicIndex.isLoaded()) TopicIndex.load(counting)
        }

        assertTrue(
            "القراءة اتكررت $reads مرة — الملف المفروض يتقرا مرة واحدة؛ التكرار ده هو الحلقة اللي بتمنع الشجرة تهدى",
            reads <= 1,
        )
        assertEquals("التحميل لازم ينجح بالأصل المشحون (الثوابت مولّدة منه)", true, TopicIndex.isLoaded())
    }
}
