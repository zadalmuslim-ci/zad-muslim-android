/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * تقسيم الجُمل للعربي — كل حالة هنا سببها مخاطرة حقيقية في نص ديني، مش حالة نظرية.
 */
class SentenceSplitTest {

    @Test fun plainSentencesAreSplit() {
        // كل جملة هنا ٣ كلمات أو أكتر — جملة من كلمتين بتتدمج بالقاعدة، وده مقصود.
        val s = SentenceSplit.split("الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ. هَذَا كَلَامٌ تَامٌّ مُفِيدٌ. مَالِكِ يَوْمِ الدِّينِ.")
        assertEquals(3, s.size)
        assertTrue(s[0].endsWith("الْعَالَمِينَ."))
    }

    /** الكاناري: لقب في وسط الجملة مش نهاية جملة. */
    @Test fun anHonorificInsideASentenceDoesNotSplitIt() {
        val s = SentenceSplit.split("قال رسول الله ﷺ إنما الأعمال بالنيات وإنما لكل امرئ ما نوى")
        assertEquals(1, s.size)
    }

    @Test fun anAyahIsNeverSplitEvenWithADotInside() {
        // بلا نهاية جملة بعد الآية ⇒ وحدة واحدة، والآية جوّاها سليمة
        val one = SentenceSplit.split("قال الله تعالى ﴿ذَٰلِكَ الْكِتَابُ لَا رَيْبَ ۛ فِيهِ﴾ ثم أكمل الكلام هنا")
        assertEquals(1, one.size)
        assertTrue(one[0].contains("﴿"))
        assertTrue(one[0].contains("﴾"))
        // ومع نهاية جملة بعدها ⇒ بتتقسم، والآية بتفضل في الأولى كاملة
        val two = SentenceSplit.split("قال الله تعالى ﴿ذَٰلِكَ الْكِتَابُ لَا رَيْبَ ۛ فِيهِ﴾. ثم أكمل الكلام هنا بجملة تانية")
        assertEquals(2, two.size)
        assertTrue(two[0].contains("﴿") && two[0].contains("﴾"))
    }

    @Test fun aPageReferenceIsNotASentenceEnd() {
        // «ص ١٢٥.» اختصار مرجع، مش نهاية جملة
        val s = SentenceSplit.split("راجع ص ١٢٥. فقد ذكر المؤلف هذا المعنى في موضع آخر من الكتاب")
        assertEquals(1, s.size)
    }

    @Test fun aShortFragmentMergesWithThePreviousUnit() {
        // «قال.» لوحده مالوش معنى كوحدة تظليل
        val s = SentenceSplit.split("هذا كلام تام ومفيد للقارئ. قال. ثم أكمل الحديث بعد ذلك بكلام كثير")
        assertTrue("مفيش وحدة أقل من ٣ كلمات", s.all { it.trim().split(' ').size >= SentenceSplit.MIN_WORDS })
    }

    @Test fun emptyTextYieldsNoUnits() {
        assertEquals(emptyList<String>(), SentenceSplit.split("   "))
    }

    @Test fun textWithoutAnyTerminatorIsOneUnit() {
        assertEquals(1, SentenceSplit.split("نص من غير أي نقطة في آخره").size)
    }
}
