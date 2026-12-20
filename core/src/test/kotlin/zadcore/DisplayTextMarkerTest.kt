package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DisplayTextMarkerTest {
    @Test fun removesKnownStructuralMarkersWithoutChangingSurroundingText() {
        val cases = listOf(
            "بابms01كتاب" to "باب كتاب",
            "بابPageV01P123كتاب" to "باب كتاب",
            "### ${'$'}BIO_MAN${'$'}باب" to "باب",
            "${'$'}BIO_MAN${'$'}باب" to "باب",
            "\uFEFF######OpenITI#\nباب" to "\nباب",
            "باب\n###ENDNOTES###\nكتاب" to "باب\n\nكتاب",
            "باب----NO PAGE NO------كتاب" to "باب كتاب",
            "باب<\\n>كتاب" to "باب كتاب",
            "باب {{شرح}} كتاب" to "باب شرح كتاب",
            // F5b (BEHAVIOR_CHANGE): مسافتين جوّه نص عادي بقوا واحدة — الضم مش مشروط بعلامة.
            "قال: «عِلْمٌ»  وكتاب." to "قال: «عِلْمٌ» وكتاب.",
            // F5b: الحالتان اللي العيب اتقيس بيهم — لوحدهم و مع علامة.
            "أ    ب" to "أ ب",
            "أ  ms07  ب" to "أ ب",
            // 2026-12-14: `$` العاري — علامة صفحة/مدخل من المسح بتوصل للمستخدم في 104 كتب من 729.
            "باب ${'$'} كتاب" to "باب كتاب",
            "### ${'$'} طلحة بن مصرف" to "طلحة بن مصرف",
            // 2026-12-14: كاناري على trim() — المسافة البادئة/اللاحقة مش محتوى.
            // قبل الإصلاح: LINE_MARK بيشيل "### " وBARE_DOLLAR بيشيل "$" فيفضل " طلحة…" بمسافة.
            "### ${'$'} طلحة بن مصرف   " to "طلحة بن مصرف",
            "   باب الصبر   " to "باب الصبر",
            // ماركداون صور/روابط من مصدر مساحة حرة: الصورة بتتشال، والرابط بيفضل نصه.
            "جميع الحقوق محفوظة [![](../Images/logo4.png)](http://www.masaha.org) لفريق مساحة حرة" to "جميع الحقوق محفوظة لفريق مساحة حرة",
            "انظر [المصدر](http://www.masaha.org) هنا" to "انظر المصدر هنا",
            // كاناري: الأسطر الجديدة مش مسافات أفقية، فبتفضل زي ما هي.
            "أ\n\nب" to "أ\n\nب",
        )
        for ((src, want) in cases) {
            val shown = DisplayText.of(src)
            // 2026-12-13: الرسالة كانت `src` بس، والـComparisonFailure بيطلع مقطوع في لوج CI.
            // دلوقتي الحالتين في السطر: المتوقع واللي طلع فعلًا.
            assertEquals("input=[$src] expected=[$want] actual=[$shown]", want, shown)
            assertFalse(src, DisplayText.has(shown))
        }
    }
}
