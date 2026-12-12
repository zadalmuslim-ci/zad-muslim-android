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
            "قال: «عِلْمٌ»  وكتاب." to "قال: «عِلْمٌ»  وكتاب.",
        )
        for ((src, want) in cases) {
            val shown = DisplayText.of(src)
            assertEquals(src, want, shown)
            assertFalse(src, DisplayText.has(shown))
        }
    }
}
