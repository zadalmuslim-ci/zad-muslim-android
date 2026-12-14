/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * الحارس على الحلقة اللي وقفت الشجرة (2026-12-14)، وعلى الفرق بين فشل عابر وفشل حتمي.
 *
 * العطل الأصلي: `TopicIndex.BYTES`/`SHA256` مكتوبين بالإيد وقديمين، و`load()` بعد الفشل بيسيب
 * `model = null`. و`ScreenDef("topics")` الـlabel بتنادي `load()` في **كل پروب** ⇒ قراءة ٢٦٠ كيلو +
 * SHA-256 مع كل recomposition ⇒ الشجرة ما بتهداش (`Compose did not get idle`) و١٤ تست واقع.
 *
 * والعيب التاني اللي التست ده بيمنعه: قفل الفشل الأعمى. فشل **عابر** واحد (الأصول لسه مش متجهزة)
 * كان بيقتل الفهرس للجلسة كلها. فالمطلوب الاتنين مع بعض: الحلقة تموت، والفشل العابر ما يقتلش.
 *
 * بلا Robolectric وبلا AssetManager: `load()` بتاخد دالة قراءة، فبنمرّر عدّاد مكان الأصل.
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

    /** (٣) بعد النجاح: ٥٠ پروب ⇒ قراءة واحدة بس. ده اللي بيقتل الحلقة. */
    @Test
    fun noReadsAfterSuccess() {
        TopicIndex.resetForTest()
        val text = assetText()
        var reads = 0
        val counting: (String) -> String? = { reads++; text }

        repeat(50) { if (!TopicIndex.isLoaded()) TopicIndex.load(counting) }

        assertTrue("القراءة اتكررت $reads مرة — المفروض مرة واحدة؛ التكرار هو الحلقة اللي بتمنع الشجرة تهدى", reads <= 1)
        assertTrue("التحميل لازم ينجح بالأصل المشحون (الثوابت مولّدة منه)", TopicIndex.isLoaded())
    }

    /** (١) فشل عابر بعدين نجاح ⇒ الفهرس بيشتغل في ≤ ٣ محاولات. */
    @Test
    fun transientFailureDoesNotKillTheIndex() {
        TopicIndex.resetForTest()
        val text = assetText()
        var reads = 0

        // أول محاولة: الأصل لسه مش متاح (ترتيب بدء التشغيل).
        assertFalse("محاولة بلا أصول لازم ترجّع false", TopicIndex.load { reads++; null })
        assertFalse("لسه مش متاح", TopicIndex.isLoaded())

        // الأصل جه: لازم يشتغل، ومش مسموح إن الفشل العابر يكون قفله.
        val ok = TopicIndex.load { reads++; text }
        assertTrue("فشل عابر واحد قتل الفهرس — ده العيب اللي التست ده بيمنعه", ok)
        assertTrue("الفهرس لازم يكون محمّل بعد ما الأصل جه", TopicIndex.isLoaded())
        assertEquals("قراءتين: واحدة فاشلة وواحدة ناجحة", 2, reads)
    }

    /** (٢) بصمة/بايتات غلط = فشل حتمي ⇒ قفل فوري وصفر إعادة محاولة. */
    @Test
    fun deterministicFailureLatchesImmediately() {
        TopicIndex.resetForTest()
        val text = assetText()
        var reads = 0

        // بايت زيادة = حجم مختلف ⇒ حتمي، مش عابر.
        assertFalse("حجم غلط لازم يفشل", TopicIndex.load { reads++; text + " " })
        assertEquals("قراءة واحدة", 1, reads)

        // أي نداء بعد كده: مفيش قراءة خالص — لا للأصل الحقيقي ولا لأي حاجة.
        repeat(5) { assertFalse("مقفول: مفيش محاولة تانية", TopicIndex.load { reads++; text }) }
        assertEquals("القفل الحتمي لازم يمنع أي قراءة بعد الفشل", 1, reads)
        assertFalse("لسه مش محمّل", TopicIndex.isLoaded())
    }

    /** الفشل العابر المتكرر بيقفل بعد الحد — الحلقة تموت حتى لو الأصل مش هييجي أبدًا. */
    @Test
    fun absentAssetStopsAfterTheCap() {
        TopicIndex.resetForTest()
        var reads = 0
        val missing: (String) -> String? = { reads++; null }

        repeat(50) { if (!TopicIndex.isLoaded()) TopicIndex.load(missing) }

        assertEquals(
            "لازم يقرا ${TopicIndex.MAX_ABSENT_ATTEMPTS} مرات بالظبط وبعدها يقفل — مش ٥٠",
            TopicIndex.MAX_ABSENT_ATTEMPTS,
            reads,
        )
    }
}
