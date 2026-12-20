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
     * الألف الخنجرية (U+0670) في الرسم العثماني: كانت `ArabicNorm` بتشيلها (إِبۡرَٰهِيمَ ⇒ ابرهيم)
     * و`SearchNorm` بيحوّلها ألف (⇒ ابراهيم)، فالكلمة الواحدة ليها شكلين حسب التبويب اللي بتدور فيه.
     * 2026-12-14 (G620): اتوحّدوا على **الألف** — المقاس على ١٠٥٬٧١١ كلمة من الكوربس المشحون
     * (`tools/norm_parity_measure.py`): ١٠٢٬٧٣٠ مطابقة و٢٬٩٨١ مختلفة، وكل الـ٢٬٩٨١ ألف خنجرية.
     */
    @Test fun theDaggerAlifIsAnAlifInBoth() {
        assertEquals("ابراهيم", SearchNorm.norm("إِبۡرَٰهِيمَ"))
        assertEquals("ابراهيم", ArabicNorm.normalize("إِبۡرَٰهِيمَ"))
    }
}
