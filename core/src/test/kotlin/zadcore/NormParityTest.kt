/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Test
import zadcore.search.ArabicNorm

/**
 * تطبيع واحد للتطبيق: كلمة المستخدم لازم تتقابل بنفس الشكل في بحث المكتبة (`SearchNorm`) وفي
 * بحث الحزمة (`ArabicNorm`) — وإلا نفس الكلمة بتلاقي نتيجة في تبويب وما تلاقاهاش في التاني.
 *
 * 2026-12-12: كان `SearchNorm` بيحوّل «ؤ» ⇒ «ي» و`ArabicNorm` بيحوّلها «و»، فـ«مسؤول» كانت
 * «مسييل» في المكتبة و«مسوول» في الحزمة. اتوحّدوا على الواو.
 */
class NormParityTest {

    private val same = listOf(
        "مسؤول", "مسئول", "مؤمن", "يؤمن", "قائد", "عائشة", "فائدة", "مسألة",
        "إبراهيم", "ابراهيم", "صلاة", "صلاه", "الرحمن", "التوبة", "القرآن"
    )

    @Test fun theTwoNormalisersAgreeOnTheWordsThatBrokeSearch() {
        for (w in same) {
            assertEquals("«" + w + "» لازم تتطبّع بنفس الشكل في المسارين", ArabicNorm.normalize(w), SearchNorm.norm(w))
        }
    }

    /**
     * الألف الخنجرية (U+0670) في الرسم العثماني: `SearchNorm` بيحوّلها ألف (إِبۡرَٰهِيمَ ⇒ ابراهيم)،
     * و`ArabicNorm` بيشيلها (⇒ ابرهيم) فتضيع الألف وما تتطابقش مع الإملاء الحديث.
     * التست ده بيثبت الفرق — والقرار: يتحوّل `ArabicNorm` لألف، مش العكس.
     */
    @Test fun theDaggerAlifIsAnAlifNotNothing() {
        assertEquals("ابراهيم", SearchNorm.norm("إِبۡرَٰهِيمَ"))
        assertEquals("ابرهيم", ArabicNorm.normalize("إِبۡرَٰهِيمَ"))
    }
}
