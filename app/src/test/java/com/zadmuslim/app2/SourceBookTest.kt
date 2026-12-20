/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * «المصدر يفتح الكتاب» و«المحتوى يدخل فهرس البحث» — الشاشتين اللي محمد هيجرّبهم:
 * «حدث في مثل هذا اليوم» و«حقائق إسلامية وتاريخية».
 *
 * اللي بيتقاس هنا حاجة واحدة بس: **الوصلة موجودة ومفيش رابط ميت**. المطابقة نفسها بتتقاس على قايمة
 * عناوين مزيّفة (نقية، بلا أندرويد). واللي **مش** بيتقاس هنا: عدد المداخل اللي مصدرها بيلاقي كتاب —
 * ده محتاج `onthisday.json` و`facts.json` من الأصول، وهم مش في الشجرة اللي وصلتني.
 */
class SourceBookTest {

    private val titles = listOf(
        // 2026-12-12: كان `"bidaya" to "البداية والنهاية"` — معرّف شاشة **مش مسجّلة** (Screens.kt:214-216)
        // وعنوان كتاب في الكتالوج، مش عنوان شاشة. الاختبار كان بيعدّي على زوج مش موجود في التطبيق:
        // `ZadIndex.titleRoutes()` بيرجّع عناوين الشاشات المسجّلة بس، فـroute("البداية والنهاية") = null
        // والزر ما بيظهرش. الزوج الحقيقي هو اللي بيتقاس من هنا ورايح.
        "asd" to "أسد الغابة",
        "bukhari" to "صحيح البخاري",
        "sources" to "المراجع والمصادر",
    )

    @Test fun exactTitleMatches() {
        assertEquals("bukhari", SourceBook.route("صحيح البخاري", titles))
    }

    @Test fun diacriticsAndHamzaDoNotBreakTheMatch() {
        assertEquals("bukhari", SourceBook.route("صَحِيح البُخَارِي", titles))
        assertEquals("asd", SourceBook.route("اسد الغابه", titles))
    }

    @Test fun longerSourceContainingTheTitleMatches() {
        assertEquals("bukhari", SourceBook.route("صحيح البخاري — ج ١", titles))
    }

    @Test fun shortSourceContainedInTheTitleMatches() {
        assertEquals("bukhari", SourceBook.route("البخاري", titles))
    }

    @Test fun longestTitleWins() {
        // «المصادر» موجودة جوه «المراجع والمصادر» — لازم تفتح الشاشة الصح مش أول مطابقة.
        assertEquals("sources", SourceBook.route("المراجع والمصادر", titles))
    }

    @Test fun unknownSourceGivesNoRoute() {
        assertNull(SourceBook.route("ديوان المتنبي", titles))
        assertNull(SourceBook.route("", titles))
        assertNull(SourceBook.route("   ", titles))
        assertNull(SourceBook.route("ديو", titles))            // أقصر من ٤ حروف
        assertNull(SourceBook.route("صحيح البخاري", emptyList()))
    }

    @Test fun everyRouteIsARealScreenId() {
        val ids = titles.map { it.first }.toSet()
        for (s in listOf("أسد الغابة", "صحيح البخاري", "المراجع والمصادر")) {
            // route() بترجّع String? — بنحوّلها لنص غير فاضي قبل `in` عشان مفيش smart-cast مطلوب.
            val r = SourceBook.route(s, titles) ?: ""
            assertNotEquals("مفيش مسار لـ" + s, "", r)
            assertTrue("مسار مش في القايمة: " + r, r in ids)
        }
    }

    /** الشاشتين بيعلنوا مصدرهم في السجل — من غير السطر ده المحتوى مايدخلش الفهرس (المصدر الوحيد: Registry). */
    @Test fun dailyScreensDeclareTheirSearchSource() {
        val src = File("src/main/java/com/zadmuslim/app2/Screens.kt").readText()
        assertTrue("onthisday بلا search",
            Regex("ScreenDef\\(\"onthisday\"[^\\n]*search = ScreenSearch\\(\"onthisday\"").containsMatchIn(src))
        assertTrue("facts بلا search",
            Regex("ScreenDef\\(\"facts\"[^\\n]*search = ScreenSearch\\(\"facts\"").containsMatchIn(src))
    }

    /** الفهرس عنده حالة لكل مصدر من الاتنين — الشاشة بتعلن المصدر، والفهرس لازم يعرف يقراه. */
    @Test fun indexReadsBothDailySources() {
        val idx = File("src/main/java/com/zadmuslim/app2/ZadIndex.kt").readText()
        assertTrue(Regex("\"onthisday\" ->").containsMatchIn(idx))
        assertTrue(Regex("\"facts\" ->").containsMatchIn(idx))
    }
}
