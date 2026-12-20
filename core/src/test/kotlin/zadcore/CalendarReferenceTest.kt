/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * جدول التواريخ المرجعية للتقويمات الأربعة — «تاريخ معروف ← ناتج الكود ← المصدر»، مش أرقام محفوظة من الكود.
 * كل صف هنا مصدره مكتوب جنبه، والصفوف اللي مش متحققة من مصدر منشور مش موجودة.
 */
class CalendarReferenceTest {

    /** صف مرجعي: تاريخ ميلادي، المتوقع، والمصدر. */
    private class CopticRow(val date: LocalDate, val y: Int, val m: Int, val d: Int, val source: String)

    private val copticRows = listOf(
        // عيد الميلاد المجيد ٢٩ كيهك — صفحة العطلات الرسمية في موقع رئاسة الجمهورية (٢٠٢٥ و٢٠٢٦ مقروءة).
        CopticRow(LocalDate.of(2024, 1, 7), 1740, 4, 29, "presidency.eg 2024: 7 Jan عيد الميلاد المجيد"),
        CopticRow(LocalDate.of(2025, 1, 7), 1741, 4, 29, "presidency.eg 2025: الثلاثاء ٧ يناير عيد الميلاد المجيد"),
        CopticRow(LocalDate.of(2026, 1, 7), 1742, 4, 29, "presidency.eg 2026: الأربعاء ٧ يناير عيد الميلاد المجيد"),
        // النيروز ١ توت = ١١ سبتمبر (١٩٠٠–٢٠٩٩).
        CopticRow(LocalDate.of(2023, 9, 11), 1740, 1, 1, "النيروز ١١ سبتمبر"),
        CopticRow(LocalDate.of(2024, 9, 11), 1741, 1, 1, "النيروز ١١ سبتمبر"),
        CopticRow(LocalDate.of(2025, 9, 11), 1742, 1, 1, "النيروز ١١ سبتمبر"),
        CopticRow(LocalDate.of(2026, 9, 11), 1743, 1, 1, "النيروز ١١ سبتمبر"),
        // صندوق «today» في مقال التقويم القبطي، الصفحة مقروءة ٢٠٢٦-١١-١٠.
        CopticRow(LocalDate.of(2026, 11, 10), 1743, 3, 1, "ويكيبيديا: ١٠ نوفمبر ٢٠٢٦ = ١ هاتور ١٧٤٣"),
        // بدايات الشهور الثلاثة عشر لسنة ١٧٤٣ — جدول copticchurch.net (عمود Start Date).
        CopticRow(LocalDate.of(2026, 10, 11), 1743, 2, 1, "copticchurch.net: بابه ١١ أكتوبر"),
        CopticRow(LocalDate.of(2026, 11, 10), 1743, 3, 1, "copticchurch.net: هاتور ١٠ نوفمبر"),
        CopticRow(LocalDate.of(2026, 12, 10), 1743, 4, 1, "copticchurch.net: كيهك ١٠ ديسمبر"),
        CopticRow(LocalDate.of(2027, 1, 9), 1743, 5, 1, "copticchurch.net: طوبة ٩ يناير"),
        CopticRow(LocalDate.of(2027, 2, 8), 1743, 6, 1, "copticchurch.net: أمشير ٨ فبراير"),
        CopticRow(LocalDate.of(2027, 3, 10), 1743, 7, 1, "copticchurch.net: برمهات ١٠ مارس"),
        CopticRow(LocalDate.of(2027, 4, 9), 1743, 8, 1, "copticchurch.net: برمودة ٩ أبريل"),
        CopticRow(LocalDate.of(2027, 5, 9), 1743, 9, 1, "copticchurch.net: بشنس ٩ مايو"),
        CopticRow(LocalDate.of(2027, 6, 8), 1743, 10, 1, "copticchurch.net: بؤونة ٨ يونيو"),
        CopticRow(LocalDate.of(2027, 7, 8), 1743, 11, 1, "copticchurch.net: أبيب ٨ يوليو"),
        CopticRow(LocalDate.of(2027, 8, 7), 1743, 12, 1, "copticchurch.net: مسرى ٧ أغسطس"),
        CopticRow(LocalDate.of(2027, 9, 6), 1743, 13, 1, "copticchurch.net: النسئ ٦ سبتمبر")
    )

    @Test fun copticMatchesEveryPublishedReferenceDate() {
        var bad = 0
        for (r in copticRows) {
            val c = Coptic.fromGregorian(r.date)
            val got = "${c[2]}/${c[1]}/${c[0]}"
            val want = "${r.d}/${r.m}/${r.y}"
            if (got != want) {
                bad++
                println("COPTIC_FAIL ${r.date} want=$want got=$got | ${r.source}")
            }
        }
        println("COPTIC_REF rows=${copticRows.size} bad=$bad")
        assertEquals("صفوف قبطية غلط (التفاصيل فوق)", 0, bad)
        assertTrue("لازم ١٩ مرجع على الأقل", copticRows.size >= 19)
    }

    @Test fun copticLeapDaySitsInTheYearThatHoldsTheJulianFebruary29() {
        // ١٧٤٠ فيها ٢٩ فبراير ٢٠٢٤ ⇒ ٣٦٦ يومًا؛ والسنين اللي بعدها ٣٦٥ لحد ١٧٤٤ (فيها ٢٩ فبراير ٢٠٢٨).
        val y1740 = Coptic.toGregorian(1740, 1, 1)
        val y1741 = Coptic.toGregorian(1741, 1, 1)
        val y1744 = Coptic.toGregorian(1744, 1, 1)
        val y1745 = Coptic.toGregorian(1745, 1, 1)
        assertEquals("١ توت ١٧٤٠", LocalDate.of(2023, 9, 11), y1740)
        assertEquals("طول ١٧٤٠", 366L, y1741.toEpochDay() - y1740.toEpochDay())
        assertEquals("طول ١٧٤١", 365L, Coptic.toGregorian(1742, 1, 1).toEpochDay() - y1741.toEpochDay())
        assertEquals("طول ١٧٤٢", 365L, Coptic.toGregorian(1743, 1, 1).toEpochDay() - Coptic.toGregorian(1742, 1, 1).toEpochDay())
        assertEquals("طول ١٧٤٣", 365L, y1744.toEpochDay() - Coptic.toGregorian(1743, 1, 1).toEpochDay())
        assertEquals("١ توت ١٧٤٤", LocalDate.of(2027, 9, 11), y1744)
        assertEquals("طول ١٧٤٤", 366L, y1745.toEpochDay() - y1744.toEpochDay())
        assertEquals("٢٩ كيهك ١٧٤٠ هو ٧ يناير ٢٠٢٤", LocalDate.of(2024, 1, 7), Coptic.toGregorian(1740, 4, 29))
        assertEquals("٦ النسئ ١٧٤٠ = ١٠ سبتمبر ٢٠٢٤", LocalDate.of(2024, 9, 10), Coptic.toGregorian(1740, 13, 6))
    }

    /** صف مرجعي للتقويم المصري القديم: JDN المتوقع والمصدر. */
    private class EgyptRow(val jdn: Long, val y: Int, val m: Int, val d: Int, val source: String)

    private val egyptRows = listOf(
        EgyptRow(705_498L, 1, 1, 1, "MontuPython JED_APOKATASTASIS 705497.5 = ٢٠ يوليو ٢٧٨٢ ق.م ⇒ JDN ٧٠٥٤٩٨"),
        EgyptRow(1_772_028L, 2923, 1, 1, "Censorinus: ١ توت ٢٩٢٣ = ٢٠ يوليو ١٣٩م (يولياني) = JDN ١٧٧٢٠٢٨"),
        EgyptRow(1_649_920L, 2588, 6, 18, "حجر رشيد: سنة ٩، الشهر الثاني من برت، يوم ١٨ = ٢٧ مارس ١٩٦ ق.م"),
        EgyptRow(1_635_094L, 2547, 11, 7, "نقش إدفو: بطليموس الثالث سنة ١٠، III شيمو ٧ = ٢٣ أغسطس ٢٣٧ ق.م"),
        EgyptRow(2_460_311L, 4808, 9, 19, "مرساة الشجرة: ٢٠٢٤-٠١-٠١ = ٤٨٠٨/٩/١٩"),
        EgyptRow(2_461_381L, 4811, 8, 24, "مرساة الشجرة: ٢٠٢٦-١٢-٠٦ = ٤٨١١/٨/٢٤"),
        EgyptRow(2_461_385L, 4811, 8, 28, "اليوم: ٢٠٢٦-١٢-١٠ = ٤٨١١/٨/٢٨ (بعد ٢٦-١٢-٠٦ بأربعة أيام)")
    )

    @Test fun egyptianMatchesEveryPublishedReferenceDate() {
        var bad = 0
        for (r in egyptRows) {
            val e = Egyptian.fromJdn(r.jdn)
            val got = "${e[0]}/${e[1]}/${e[2]}"
            val want = "${r.y}/${r.m}/${r.d}"
            if (got != want) {
                bad++
                println("EGYPT_FAIL jdn=${r.jdn} want=$want got=$got | ${r.source}")
            }
        }
        println("EGYPT_REF rows=${egyptRows.size} bad=$bad")
        assertEquals("صفوف مصرية غلط (التفاصيل فوق)", 0, bad)
        assertEquals("Edfu is 2546 Egyptian years + 306 days after the epoch", 306L, (1_635_094L - Egyptian.EPOCH_JDN) % 365L)
    }

    @Test fun egyptianDatesMatchTheGregorianPins() {
        val a = Egyptian.fromGregorian(LocalDate.of(2024, 1, 1))
        val b = Egyptian.fromGregorian(LocalDate.of(2026, 12, 10))
        assertEquals("٢٠٢٤-٠١-٠١", "4808-9-19", "${a[0]}-${a[1]}-${a[2]}")
        assertEquals("٢٠٢٦-١٢-١٠", "4811-8-28", "${b[0]}-${b[1]}-${b[2]}")
        assertEquals("التقويم المصري القديم مالوش كبس", 365L, Egyptian.startOfYear(4812) - Egyptian.startOfYear(4811))
    }

    /** صف مرجعي للتوقيت الصيفي: السنة، أول يوم، آخر يوم. */
    private class DstRow(val year: Int, val start: LocalDate, val end: LocalDate)

    private val dstRows = listOf(
        DstRow(2024, LocalDate.of(2024, 4, 26), LocalDate.of(2024, 10, 31)),
        DstRow(2025, LocalDate.of(2025, 4, 25), LocalDate.of(2025, 10, 30)),
        DstRow(2026, LocalDate.of(2026, 4, 24), LocalDate.of(2026, 10, 29)),
        DstRow(2027, LocalDate.of(2027, 4, 30), LocalDate.of(2027, 10, 28)),
        DstRow(2028, LocalDate.of(2028, 4, 28), LocalDate.of(2028, 10, 26)),
        DstRow(2029, LocalDate.of(2029, 4, 27), LocalDate.of(2029, 10, 25)),
        DstRow(2030, LocalDate.of(2030, 4, 26), LocalDate.of(2030, 10, 31))
    )

    @Test fun daylightSavingFollowsLaw24Of2023() {
        for (r in dstRows) {
            assertEquals("بداية ${r.year}", r.start, EgyptDst.start(r.year))
            assertEquals("نهاية ${r.year}", r.end, EgyptDst.end(r.year))
            assertEquals("بداية ${r.year} لازم تكون جمعة", DayOfWeek.FRIDAY, EgyptDst.start(r.year).dayOfWeek)
            assertEquals("نهاية ${r.year} لازم تكون خميس", DayOfWeek.THURSDAY, EgyptDst.end(r.year).dayOfWeek)
            assertTrue("الفترة لازم تكون أطول من ٥ شهور", EgyptDst.end(r.year).toEpochDay() - EgyptDst.start(r.year).toEpochDay() > 150)
        }
        // إعلان الحكومة ٢٠٢٦: الجمعة ٢٤ أبريل ← الخميس ٢٩ أكتوبر (المركز الإعلامي لمجلس الوزراء، ٢٢ أبريل ٢٠٢٦).
        assertEquals("٢٠٢٦ يبدأ ٢٤ أبريل", LocalDate.of(2026, 4, 24), EgyptDst.start(2026))
        assertEquals("٢٠٢٦ ينتهي ٢٩ أكتوبر", LocalDate.of(2026, 10, 29), EgyptDst.end(2026))
        println("DST_REF rows=${dstRows.size}")
    }

    @Test fun daylightSavingBoundariesAndNextChange() {
        assertFalse("٢٣ أبريل ٢٠٢٦ شتاء", EgyptDst.isActive(LocalDate.of(2026, 4, 23)))
        assertTrue("٢٤ أبريل ٢٠٢٦ صيف", EgyptDst.isActive(LocalDate.of(2026, 4, 24)))
        assertTrue("٢٩ أكتوبر ٢٠٢٦ آخر يوم صيف", EgyptDst.isActive(LocalDate.of(2026, 10, 29)))
        assertFalse("٣٠ أكتوبر ٢٠٢٦ شتاء", EgyptDst.isActive(LocalDate.of(2026, 10, 30)))
        assertEquals("فرق الصيف", 60, EgyptDst.offsetMinutes(LocalDate.of(2026, 7, 1)))
        assertEquals("فرق الشتاء", 0, EgyptDst.offsetMinutes(LocalDate.of(2026, 12, 10)))
        val a = EgyptDst.nextChange(LocalDate.of(2026, 4, 1))
        assertEquals("التغيير الجاي من أبريل", LocalDate.of(2026, 4, 24), a.date)
        assertTrue("بيبدأ", a.active)
        val b = EgyptDst.nextChange(LocalDate.of(2026, 7, 1))
        assertEquals("التغيير الجاي من يوليو", LocalDate.of(2026, 10, 29), b.date)
        assertFalse("بينتهي", b.active)
        val c = EgyptDst.nextChange(LocalDate.of(2026, 12, 10))
        assertEquals("التغيير الجاي من ديسمبر", LocalDate.of(2027, 4, 30), c.date)
        assertTrue("بيبدأ", c.active)
        println("DST_CHANGE ${a.date}/${a.active} ${b.date}/${b.active} ${c.date}/${c.active}")
    }

    @Test fun copticEasterAndShamElNessimMatchTheOfficialHolidays() {
        // قرار رئيس الوزراء: الأحد ٥ مايو والإثنين ٦ مايو ٢٠٢٤ إجازة (cabinet.gov.eg/news/75707).
        assertEquals("عيد القيامة ٢٠٢٤", LocalDate.of(2024, 5, 5), EgyptHolidays.copticEaster(2024))
        assertEquals("شم النسيم ٢٠٢٤", LocalDate.of(2024, 5, 6), EgyptHolidays.shamElNessim(2024))
        // صفحة العطلات الرسمية: الإثنين ٢١ أبريل ٢٠٢٥ و الإثنين ١٣ أبريل ٢٠٢٦.
        assertEquals("عيد القيامة ٢٠٢٥", LocalDate.of(2025, 4, 20), EgyptHolidays.copticEaster(2025))
        assertEquals("شم النسيم ٢٠٢٥", LocalDate.of(2025, 4, 21), EgyptHolidays.shamElNessim(2025))
        assertEquals("عيد القيامة ٢٠٢٦", LocalDate.of(2026, 4, 12), EgyptHolidays.copticEaster(2026))
        assertEquals("شم النسيم ٢٠٢٦", LocalDate.of(2026, 4, 13), EgyptHolidays.shamElNessim(2026))
        // بنية الحساب لكل سنة في المدى: القيامة الأحد، وشم النسيم الإثنين اللي بعده.
        for (y in 2000..2060) {
            val e = EgyptHolidays.copticEaster(y)
            assertEquals("القيامة لازم تكون أحد $y", DayOfWeek.SUNDAY, e.dayOfWeek)
            assertTrue("القيامة بعد ٢٢ مارس $y", !e.isBefore(LocalDate.of(y, 4, 1)))
            assertTrue("القيامة قبل ١٠ مايو $y", !e.isAfter(LocalDate.of(y, 5, 10)))
            val s = EgyptHolidays.shamElNessim(y)
            assertEquals("شم النسيم لازم يكون إثنين $y", DayOfWeek.MONDAY, s.dayOfWeek)
            assertEquals("شم النسيم بعد القيامة بيوم $y", 1L, s.toEpochDay() - e.toEpochDay())
        }
        println("EASTER_REF 2024=${EgyptHolidays.copticEaster(2024)} 2025=${EgyptHolidays.copticEaster(2025)} 2026=${EgyptHolidays.copticEaster(2026)}")
    }

    @Test fun fixedHolidaysAreTheOnesTheOfficialListCarries() {
        // قائمة العطلات الثابتة الرسمية (قانون العمل ١٤/٢٠٢٥ + قرار ٢٩٤/٢٠٢٥، وصفحة الرئاسة ٢٠٢٦).
        val got = EgyptHolidays.FIXED.map { "${it.month}/${it.day}" }
        assertEquals("العطلات الثابتة", listOf("1/7", "1/25", "4/25", "5/1", "6/30", "7/23", "10/6"), got)
        assertTrue("كل بند له مصدر مكتوب", EgyptHolidays.FIXED.all { it.source.isNotBlank() })
        val y2026 = EgyptHolidays.fixedOf(2026).map { "${it.first.monthValue}/${it.first.dayOfMonth}" }
        assertEquals("٢٠٢٦ بالترتيب", listOf("1/7", "1/25", "4/25", "5/1", "6/30", "7/23", "10/6"), y2026)
        println("FIXED_HOLIDAYS=${EgyptHolidays.FIXED.size}")
    }
}
