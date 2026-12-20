/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * التخريج على نصوص مزروعة: المطابقة العالية بس، والضعيف بيتقال عليه ضعيف، ومفيش رقم حديث بيتولد.
 * كل الأرقام في النتيجة جاية من [TakhrijDoc] نفسه.
 */
class TakhrijTest {

    private val matnNiyya = "«إنما الأعمال بالنيات وإنما لكل امرئ ما نوى»"
    private val matnIman = "«من كان يؤمن بالله واليوم الآخر فليقل خيرًا أو ليصمت»"
    private val matnSalam = "«المسلم من سلم المسلمون من لسانه ويده»"

    private val docs = listOf(
        TakhrijDoc(
            "صحيح البخاري", "الإيمان", "باب بدء الوحي", 1,
            "حدثنا عبد الله بن يوسف قال أخبرنا مالك عن ابن شهاب عن محمد بن جبير بن مطعم عن أبيه قال سمعت رسول الله صلى الله عليه وسلم يقول: " + matnNiyya,
            matnNiyya,
        ),
        TakhrijDoc(
            "صحيح مسلم", "الإمارة", "باب قوله إنما الأعمال بالنيات", 1907,
            "حدثني محمد بن المثنى حدثنا عبد الوهاب حدثنا أيوب عن أبي قلابة عن أنس عن النبي صلى الله عليه وسلم قال: " + matnNiyya,
            matnNiyya,
        ),
        TakhrijDoc(
            "سنن الترمذي", "الفتن", "باب ما جاء في حفظ اللسان", 2517,
            "حدثنا قتيبة حدثنا الليث عن يزيد بن أبي حبيب عن أبي الخير عن عقبة بن عامر أن رسول الله صلى الله عليه وسلم قال: " + matnIman,
            matnIman,
        ),
        TakhrijDoc(
            "صحيح البخاري", "الأدب", "باب المسلم من سلم المسلمون", 6011,
            "حدثنا آدم حدثنا شعبة عن عبد الله بن أبي السفر عن الشعبي عن عبد الله بن عمرو قال: قال رسول الله صلى الله عليه وسلم: " + matnSalam,
            matnSalam,
        ),
    )

    @Test fun fullMatnFindsBothBooks() {
        val r = Takhrij.find("إنما الأعمال بالنيات وإنما لكل امرئ ما نوى", docs)
        assertTrue(r.reason, r.reliable)
        assertEquals(2, r.hits.size)
        assertEquals(2, r.bookCount)
        assertEquals(setOf("صحيح البخاري", "صحيح مسلم"), r.hits.map { it.book }.toSet())
        assertEquals(setOf(1, 1907), r.hits.map { it.num }.toSet())
        assertTrue("المطابقة كانت على المتن", r.hits.all { it.onMatn })
    }

    @Test fun queryWithIsnadUsesTheMatn() {
        // نفس الحديث بسنده كما في البخاري: السند مختلف بين الكتب، فالمطابقة على المتن.
        val q = docs[0].text
        val r = Takhrij.find(q, docs)
        assertTrue(r.reason, r.reliable)
        assertEquals(2, r.bookCount)
    }

    @Test fun shortFragmentFromLongMatnIsNotReliable() {
        val r = Takhrij.find("من كان يؤمن بالله", docs)
        assertFalse(r.reliable)
        assertTrue(r.weak >= 1)
        assertEquals("مفيش تطابق موثوق (" + r.weak + " تشابه ضعيف مش كفاية)", r.reason)
    }

    @Test fun shortWholeMatnIsReliable() {
        // سؤال ٧ كلمات بيغطي كل متن الحديث: دليل، مش مقطع من نص طويل.
        val r = Takhrij.find("المسلم من سلم المسلمون من لسانه ويده", docs)
        assertTrue(r.reason, r.reliable)
        assertEquals(1, r.hits.size)
        assertEquals(6011, r.hits[0].num)
    }

    @Test fun tinyQueryIsRefusedNotGuessed() {
        val r = Takhrij.find("قال رسول الله", docs)
        assertFalse(r.reliable)
        assertTrue(r.hits.isEmpty())
        assertTrue(r.reason.startsWith("الجزء المكتوب قصير"))
    }

    @Test fun noMatchSaysSo() {
        val r = Takhrij.find("لا إله إلا الله وحده لا شريك له له الملك", docs)
        assertFalse(r.reliable)
        assertEquals("مفيش تطابق موثوق", r.reason)
        assertTrue(r.hits.isEmpty())
    }

    @Test fun wordsAreNotMatchedInsideOtherWords() {
        assertFalse(Takhrij.phraseIn("الله", "بالله"))
        assertFalse(Takhrij.phraseIn("مالك", "مالكيه"))
        assertTrue(Takhrij.phraseIn("مالك", "عن مالك عن نافع"))
    }

    @Test fun numbersComeFromTheData() {
        val r = Takhrij.find("إنما الأعمال بالنيات وإنما لكل امرئ ما نوى", docs)
        val known = docs.map { it.num }.toSet()
        assertTrue("كل رقم في النتيجة موجود في البيانات", r.hits.all { known.contains(it.num) })
    }

    @Test fun normalizationIgnoresDiacriticsAndAlefForms() {
        val r = Takhrij.find("انما الاعمال بالنيات وانما لكل امرئ ما نوي", docs)
        assertTrue(r.reason, r.reliable)
        assertEquals(2, r.hits.size)
    }

    @Test fun matnKeyIsEightWordsOrNothing() {
        val k = Takhrij.matnKey("إنما الأعمال بالنيات وإنما لكل امرئ ما نوى وقال بعض الناس")
        assertEquals(8, Takhrij.words(k))
        assertEquals("", Takhrij.matnKey("كلمة قصيرة جدًا"))
    }

    @Test fun emptyQueryIsRefused() {
        val r = Takhrij.find("   ", docs)
        assertFalse(r.reliable)
        assertEquals("اكتب حديثًا أو جزءًا منه", r.reason)
    }
}
