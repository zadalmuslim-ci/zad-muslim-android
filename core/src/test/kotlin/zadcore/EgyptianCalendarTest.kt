/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * التقويم المصري القديم (المدني). التستات هنا بتتحقق من الحدساب نفسه ومن مرساة مستقلة، مش من أرقام محفوظة:
 *  - نقش إدفو ٢٣ أغسطس ٢٣٧ ق.م = III شيمو ٧، وهو اللي بيطلعه MontuPython من حسابه المستقل بنفس الـepoch.
 *  - السنة ٣٦٥ يومًا بلا كبيسة، فبعد ٤ سنين ميلادية (١٤٦١ يومًا) التاريخ المصري بيتقدم يوم واحد بالظبط.
 *  - كل يوم ليه تاريخ مصري واحد: ٣٠٠٠ يوم متتالية، مفيش تكرار ومفيش فجوة.
 */
class EgyptianCalendarTest {

    @Test fun edfuInscriptionMatchesTheIndependentImplementation() {
        // ١ توت سنة ١ = JDN 705498 (٢٠ يوليو ٢٧٨٢ ق.م يولياني). ٢٣ أغسطس ٢٣٧ ق.م (يولياني) = JDN 1635094،
        // أي بعد ٢٥٤٦ سنة و٣٠٦ يومًا من الـepoch — وده بالظبط اللي بيدّى III شيمو ٧.
        val edfu = 1_635_094L
        assertEquals("Edfu is 2546 Egyptian years + 306 days after the epoch", 306L, (edfu - Egyptian.EPOCH_JDN) % 365L)
        val e = Egyptian.fromJdn(edfu)
        assertEquals("Edfu year", 2547, e[0])
        assertEquals("Edfu month (III Shemu = 11)", 11, e[1])
        assertEquals("Edfu day", 7, e[2])
        assertEquals("Edfu month name", "إبيفى", Egyptian.monthName(e[1]))
        assertEquals("Edfu season", "شيمو", Egyptian.season(e[1]))
    }

    @Test fun theAlternativeEpochWouldBeOneDayOff() {
        // يوم واحد بعد النقش لازم يطلّع III شيمو ٨، مش ٧: الـepoch مش ثابت على يومين، والتاريخ بيتحرك يوم كامل.
        val alt = Egyptian.fromJdn(1_635_095L)
        assertEquals("alternative epoch day", 8, alt[2])
        assertNotEquals("the two epochs must differ", 7, alt[2])
    }

    @Test fun noLeapYearSoTheYearWanders() {
        // ٤ سنين ميلادية = ١٤٦١ يومًا؛ ١٤٦١ mod ٣٦٥ = ١ ⇒ التاريخ المصري يتقدم يوم واحد.
        val a = LocalDate.of(2024, 1, 1)
        val b = LocalDate.of(2028, 1, 1)
        assertEquals("Gregorian four years", 1461L, b.toEpochDay() - a.toEpochDay())
        val ea = Egyptian.fromGregorian(a)
        val eb = Egyptian.fromGregorian(b)
        val idxA = (ea[1] - 1) * 30 + ea[2]
        val idxB = (eb[1] - 1) * 30 + eb[2]
        assertEquals("2024-01-01 is 4808-09-19", "4808-9-19", "${ea[0]}-${ea[1]}-${ea[2]}")
        assertEquals("Egyptian date shifts by exactly one day in four Gregorian years", 1, idxB - idxA)
        // كل سنة مصرية ٣٦٥ يومًا بالظبط، لكل السنين.
        for (y in 1..5000) assertEquals("year $y length", 365L, Egyptian.startOfYear(y + 1) - Egyptian.startOfYear(y))
    }

    @Test fun everyDayHasExactlyOneEgyptianDate() {
        val seen = HashSet<Int>()
        var d = LocalDate.of(2024, 1, 1)
        var epagomenal = 0
        repeat(3000) {
            val e = Egyptian.fromGregorian(d)
            assertTrue("month out of range at $d: ${e.toList()}", e[1] in 1..13)
            if (e[1] <= 12) assertTrue("day out of range at $d", e[2] in 1..30) else {
                assertTrue("epagomenal day out of range", e[2] in 1..5); epagomenal++
            }
            assertTrue("doubled day at $d", seen.add(((e[0] % 100) * 10_000) + e[1] * 100 + e[2]))  // FACTS-OK: معامل بناء مفتاح فريد لليوم (سنة*10000+شهر*100+يوم)، مش عتبة ولا قيمة مقارنة
            d = d.plusDays(1)
        }
        assertEquals("3000 distinct Egyptian days", 3000, seen.size)
        assertEquals("epagomenal days in 3000 days (5 per year, ~8 years)", 40, epagomenal)
    }

    @Test fun todayIsPinnedToTheValidatedAnchor() {
        // رقم محسوب من نفس الـepoch المتحقق منه فوق — مش مرجع خارجي، ومسجّل كـpin للانحدار.
        val e = Egyptian.fromGregorian(LocalDate.of(2026, 12, 6))
        assertEquals("year", 4811, e[0])
        assertEquals("month", 8, e[1])
        assertEquals("day", 24, e[2])
        assertEquals("label", "بيرِت · فارموثى 24 · سنة 4811", Egyptian.label(LocalDate.of(2026, 12, 6)))
    }
}
