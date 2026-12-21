/* © زاد المسلم · 2026 */
package zadcore

import java.time.LocalDate

/**
 * The Coptic (Alexandrian) calendar: twelve months of thirty days plus a short month of five days, six in a
 * leap year. Year 1 begins 29 August 284 (Julian).
 *
 * Leap placement — measured, not assumed. The sixth epagomenal day belongs to the Coptic year that contains
 * the Julian 29 February, which keeps 1 Thout on 29 August (Julian) every year: 11 September in the Gregorian
 * calendar for 1900–2099. So the leap years are the years with `y % 4 == 0`, and the number of leap days
 * before year y is `(y - 1) / 4`. The "12 September before a leap year" line that several Coptic pages carry
 * cannot be right: it puts 29 Koiak on 8 January, and the Coptic Christmas is 7 January every year. See the
 * reference table in CalendarReferenceTest, which measures this date by date.
 *
 * Reference table (date → Coptic date → source), every row measured by CalendarReferenceTest:
 *  · 29 Koiak = 7 Jan 2024 / 2025 / 2026 — عيد الميلاد المجيد, presidency.eg official holiday pages.
 *  · 1 Thout  = 11 Sep 2023 / 2024 / 2025 / 2026 — Nayrouz, 11 September for 1900–2099.
 *  · 1 Hathor 1743 = 10 Nov 2026 — the "today" box of the Coptic-calendar article, page read 2026-11-10.
 *  · The thirteen month starts of AM 1743 — copticchurch.net month table: Baba 11 Oct, Hator 10 Nov,
 *    Kiahk 10 Dec, Toba 9 Jan, Amshir 8 Feb, Baramhat 10 Mar, Baramouda 9 Apr, Bashans 9 May, Paona 8 Jun,
 *    Epep 8 Jul, Mesra 7 Aug, Nasie 6 Sep.
 */
object Coptic {
    val MONTHS = arrayOf("توت", "بابه", "هاتور", "كيهك", "طوبة", "أمشير", "برمهات", "برمودة", "بشنس", "بؤونة", "أبيب", "مسرى", "النسئ")
    val SEASONS = arrayOf("أخت", "برت", "شمو")

    /** 1 Thout 1743 = 11 September 2026, the anchor the arithmetic is pinned to. */
    private val EPOCH: LocalDate = LocalDate.of(2026, 9, 11)
    private const val BASE_YEAR = 1743

    /**
     * Days from 1 Thout 1 A.M. to 1 Thout [y]: 365 per year plus one for every leap year before y.
     *
     * 2026-12-21 (عيب مقيس ومصحَّح — كان `y / 4` من 2026-12-14): العدّاد لازم يعدّ الكبائس اللي
     * **قبل** y، مش اللي فيها y. `y / 4` كان بيضم يوم الكبيسة بتاع السنة y نفسها كإنه عدّى قبل
     * ١ توت y — فكل سنة كبيسة بتزحزح كل تواريخها يوم: ٢٩ كيهك ١٧٤٠ طلع ٨ يناير ٢٠٢٤ بدل ٧ يناير،
     * و٢٩ كيهك ١٧٤٤ طلع ٨ يناير ٢٠٢٨ بدل ٧ يناير. وده مش تفصيل رياضي: عيد الميلاد المجيد في مصر
     * يوم ٧ يناير كل سنة (presidency.eg: ٢٠٢٤ · ٢٠٢٥ · ٢٠٢٦).
     * الحساب: ١ توت = ٢٩ أغسطس يولياني دايماً، وفرق يولياني–جريجوري ثابت ١٣ يوم في كل المدى
     * ١٩٠٠–٢١٠٠ (بيتحرك عند حدود القرون، مش مع الكبيسة) ⇒ ١ توت = ١١ سبتمبر كل سنة.
     * الكبيسة القبطية هي اللي فيها ٢٩ فبراير (يولياني) في نصها، فتقع في السنوات `y % 4 == 0`،
     * وعدد الكبائس قبل y هو `(y - 1) / 4`.
     * التحقق: CalendarReferenceTest (٢٠ صف بمصادرها) + CalendarTest.leapBoundaryAndNayrouz.
     */
    fun daysOfYear(y: Int): Long = 365L * (y - 1) + (y - 1) / 4

    private val baseDays: Long = daysOfYear(BASE_YEAR)

    /** Coptic [year, month, day] for a Gregorian date. */
    fun fromGregorian(d: LocalDate): IntArray {
        val dd = baseDays + d.toEpochDay() - EPOCH.toEpochDay()
        var y = maxOf(1L, dd * 4 / 1461 + 1).toInt()
        while (daysOfYear(y) > dd) y--
        while (daysOfYear(y + 1) <= dd) y++
        val rem = (dd - daysOfYear(y)).toInt()
        return intArrayOf(y, rem / 30 + 1, rem % 30 + 1)
    }

    /** Gregorian date of a Coptic [year, month, day]. */
    fun toGregorian(y: Int, m: Int, d: Int): LocalDate =
        EPOCH.plusDays(daysOfYear(y) + (m - 1) * 30L + (d - 1) - baseDays)

    fun monthName(m: Int): String = MONTHS[m - 1]

    /** أخت · برت · شمو — four months each, the short month closing شمو. */
    fun season(m: Int): String = SEASONS[if (m <= 4) 0 else if (m <= 8) 1 else 2]

    /** «٢٦ هاتور ١٧٤٣» with the year and numbers written as the app writes them. */
    fun label(d: LocalDate): String {
        val c = fromGregorian(d)
        return "${c[2]} ${monthName(c[1])} ${c[0]}"
    }
}
