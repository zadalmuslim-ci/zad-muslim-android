/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * تناغم السجل والبحث — على JVM خالص (بلا Robolectric وبلا Compose وبلا أصول).
 *
 * اللي بيتقاس هنا هو الوعد اللي الشجرة بتقوله: **أي شاشة مسجّلة بترجع من السجل وبتظهر في البحث**،
 * والمصادر اللي البحث بيقراها بتشاور على شاشات مسجّلة فعلًا. الشاشة الجديدة بتتسجّل في [Screens.kt]
 * مرة واحدة، وبعدها بتظهر في البحث بعنوانها من غير أي سطر تاني — والتست ده هو اللي بيمنع الرجوع
 * لقايمة مصادر مكتوبة بالإيد.
 *
 * الأصول مش محتاجة: السجل بيتبني من الكود، والفهرس بيدخل عناوين الشاشات قبل أي بيانات.
 */
class RegistrySearchWiringTest {

    private val screens: List<ScreenDef> by lazy { Registry.all() }

    @Test fun registryReturnsEveryRegisteredScreenOnce() {
        assertTrue("registry is empty: " + screens.size, screens.size > 100)
        val ids = screens.map { it.id }
        assertEquals("duplicate screen id in the registry", ids.size, ids.toSet().size)
        for (d in screens) {
            assertTrue("screen with blank id: " + d.title, d.id.isNotBlank())
            assertTrue("screen with blank title: " + d.id, d.title.isNotBlank())
            assertTrue("screen " + d.id + " is not returned by the registry", screens.any { it.id == d.id })
        }
    }

    @Test fun everyRegisteredScreenIsInTheSearchIndex() {
        val titled = ZadIndex.titleRoutes().toMap()
        for (d in screens) {
            assertEquals("screen " + d.id + " is missing from the search index", d.title, titled[d.id])
            assertTrue("search cannot resolve screen " + d.id, ZadIndex.hasRoute(d.id))
        }
        assertEquals("search index and registry disagree on screen count", screens.size, titled.size)
        assertTrue("nothing was indexed at all", ZadIndex.ensure().size >= screens.size)
        assertEquals("screen count changed after indexing", screens.size, ZadIndex.screenCount())
    }

    @Test fun everyDeclaredSearchSourcePointsAtARegisteredScreen() {
        assertTrue("no search source is declared on any screen", ZadIndex.labels().isNotEmpty())
        for (route in ZadIndex.routes()) {
            assertTrue("search source routes to an unregistered screen: " + route, ZadIndex.hasRoute(route))
        }
        for (d in screens) {
            val s = d.search ?: continue
            assertTrue("screen " + d.id + " declares an empty search key", s.key.isNotBlank())
            assertTrue("screen " + d.id + " declares an empty search label", s.label.isNotBlank())
        }
        assertTrue("the screens group is missing from the index labels", ZadIndex.SCREENS in ZadIndex.labels())
    }

    @Test fun searchingAScreenTitleReturnsThatScreen() {
        val hit = ZadIndex.search("خطة الختمة")
        assertTrue("search found no group for a registered screen title", hit.isNotEmpty())
        assertTrue("search for a screen title did not route to the screen",
            hit.any { r -> r.hits.any { h -> h.route == "khatma" } })
    }

    @Test fun khatmaPlanCoversEveryPageExactlyOnce() {
        val days = KhatmaPlan.dayCount()
        val pages = KhatmaPlan.PAGES
        var seen = 0
        var next = 1
        for (day in 1..days) {
            val r = KhatmaPlan.pagesOf(day, days, pages)
            assertEquals("day " + day + " does not start where the previous day ended", next, r.first)
            assertTrue("day " + day + " is empty", r.last >= r.first)
            seen += r.last - r.first + 1
            next = r.last + 1
        }
        assertEquals("plan does not cover every page", pages, seen)
        assertEquals("last day does not end on the last page", pages + 1, next)
        assertEquals("plan does not start on page 1", 1, KhatmaPlan.firstPageOf(1, days, pages))
        assertEquals("day outside the plan must clamp to day 1", 1, KhatmaPlan.firstPageOf(0, days, pages))
        assertEquals("day outside the plan must clamp to the last day",
            KhatmaPlan.firstPageOf(days, days, pages), KhatmaPlan.firstPageOf(days + 5, days, pages))
        for (day in 1..days) {
            val p = KhatmaPlan.firstPageOf(day, days, pages)
            assertTrue("page out of the mushaf: " + p, p in 1..pages)
        }
    }

    @Test fun wirdPlanRotatesTheSavedPositionsWithoutRepeating() {
        assertEquals("empty saved list must give an empty ward", emptyList<Int>(), WirdPlan.pick(0, 7))
        val a = WirdPlan.pick(10, 0)
        assertEquals("ward size is not the daily count", WirdPlan.PER_DAY, a.size)
        assertEquals("ward does not start at the first saved position", listOf(0, 1, 2), a)
        assertEquals("ward did not move to the next day", listOf(1, 2, 3), WirdPlan.pick(10, 1))
        assertEquals("ward must wrap around", listOf(9, 0, 1), WirdPlan.pick(10, 9))
        assertEquals("negative day must not crash", listOf(0, 1, 2), WirdPlan.pick(10, -10))
        assertEquals("a ward cannot be longer than the saved list", 2, WirdPlan.pick(2, 0).size)
        val seen = HashSet<Int>()
        for (day in 0 until 10) seen.addAll(WirdPlan.pick(10, day.toLong()))
        assertEquals("rotating the ward must reach every saved position", 10, seen.size)
    }

    @Test fun aSavedPositionMapsToAPageInsideTheMushaf() {
        // بلا بيانات مشحونة الصفحة بترجع ١ (مش ٠ ولا استثناء) — الشاشة ما تفتحش على صفحة مش موجودة.
        for (s in intArrayOf(1, 2, 18, 114)) {
            val p = pageOfSavedPosition(s, 1)
            assertTrue("saved position " + s + " mapped to page " + p, p in 1..KhatmaPlan.PAGES)
        }
    }
}
