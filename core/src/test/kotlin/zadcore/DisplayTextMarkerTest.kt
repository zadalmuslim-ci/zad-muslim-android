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
