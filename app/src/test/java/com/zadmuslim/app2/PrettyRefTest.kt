/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/** المصدر بيتعرض للناس: بلا `https://` وبلا `_` وبلا سطر مكسور على تلاتة. */
class PrettyRefTest {

    @Test fun aWikipediaLinkBecomesAReadableName() {
        assertEquals(
            "ويكيبيديا العربية — معركة نينوى",
            prettyRef("https://ar.wikipedia.org/wiki/معركة_نينوى")
        )
    }

    @Test fun anyOtherHostKeepsItsHostAndItsLastSegment() {
        assertEquals("example.org — b", prettyRef("https://example.org/a/b"))
        assertEquals("example.org", prettyRef("http://example.org"))
    }

    @Test fun plainTextIsLeftAlone() {
        assertEquals("صفحة مناسبات ويكيبيديا ١٢ ديسمبر", prettyRef("صفحة مناسبات ويكيبيديا ١٢ ديسمبر"))
        assertEquals("", prettyRef(""))
    }

    @Test fun noSchemeEverReachesTheScreen() {
        for (r in listOf("https://ar.wikipedia.org/wiki/أ", "http://x.org/y", "https://x.org")) {
            val out = prettyRef(r)
            assert(!out.contains("http")) { "الرابط الخام طلع: $out" }
            assert(!out.contains("_")) { "الشرطة السفلية طلعت: $out" }
        }
    }
}
