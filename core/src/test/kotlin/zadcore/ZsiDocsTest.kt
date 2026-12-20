/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قرار الـresolver: (مفتاح الحزمة، رقم القسم) ⇒ نفس النص اللي الفهرس اتبنى عليه.
 *
 * الدليل الكبير مش هنا: على الكوربس المشحون (١٠٣٬٩٩٦ قسمًا) إعادة البناء بالقاعدة دي طابقت `docs.tsv`
 * في العنوان والنص ١٠٣٬٩٩٦/١٠٣٬٩٩٦. التستات دي بتمسك الانحراف في الحالات الحدّية قبل ما يوصل للكوربس.
 */
class ZsiDocsTest {

    @Test fun aPlainBookIsOneDocumentPerPair() {
        val pairs = listOf(Pair("197 - ع: عبد الله بن يزيد", "مولى الأسود المدني"))
        assertEquals(listOf("197 - ع: عبد الله بن يزيد مولى الأسود المدني"), ZsiDocs.pick("olr5", 0, pairs))
        assertNull("رقم بره الحزمة مش بيرجّع نص مقطوع", ZsiDocs.pick("olr5", 1, pairs))
        assertNull(ZsiDocs.pick("olr5", -1, pairs))
    }

    @Test fun theStoredTitleIsTheHeadingWithoutItsMarkers() {
        val pairs = listOf(Pair("197 - ع: عبد الله بن يزيد، مولى", "مولى الأسود المدني"))
        // علامة الترجمة `- 197 -` بتبدأ بـ«-»؛ اللي بيبدأ برقم عادي («197 - …») بيفضل عنوان كامل —
        // وده اللي في الكوربس فعلًا: العنوان المخزّن في الفهرس لـolr5#32 هو «197 - ع: عبد الله بن يزيد، مولى».
        assertEquals("197 - ع: عبد الله بن يزيد، مولى", ZsiDocs.title("olr5", pairs[0].first, pairs[0].second))
        assertEquals("عبد الله بن يزيد", ZsiDocs.title("olr5", "- 197 - عبد الله بن يزيد", "x"))
        assertEquals("باب الصلاة", ZsiDocs.title("ry12014", "باب الصلاة", "الصلاة عمود الدين"))
    }

    @Test fun aTarajimVolumeIsSplitOnItsEntryMarkers() {
        val long = "ع: عبد الله بن يزيد، مولى الأسود المدني، ثقة، روى عنه جماعة من أهل المدينة"
        val pairs = listOf(Pair("\$ 1 [ 0 ] صدر", "\$ 2 [ 0 ] $long \$ 3 [ 0 ] $long"))
        val out = ZsiDocs.pick("mizan", 0, pairs)
        assertTrue(out != null && out.size == 1)
        assertTrue("القطعة لازم تبدأ من علامة الترجمة", out!![0].startsWith("\$ 2"))
        assertEquals(2, ZsiDocs.count("mizan", pairs))
        assertNull(ZsiDocs.pick("mizan", 2, pairs))
    }

    @Test fun shortFragmentsBetweenMarkersAreNotSections() {
        val pairs = listOf(Pair("\$ 1 [ 0 ] قصير", "\$ 2 [ 0 ] قصير جدًا"))
        assertEquals(0, ZsiDocs.count("mizan", pairs))
        assertNull(ZsiDocs.pick("mizan", 0, pairs))
    }
}
