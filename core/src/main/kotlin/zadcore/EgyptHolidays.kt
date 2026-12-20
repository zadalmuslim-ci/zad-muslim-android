/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * العطلات الرسمية المصرية على مستويين، وممنوع يخلطوا:
 *
 * ١) **ثابتة** — تاريخها الميلادي واحد كل سنة، فبتتحسب لأي سنة من غير إعلان. مصدرها مكتوب مع كل بند.
 * ٢) **متحركة** — بتتعلن بالرؤية سنة بسنة (الفطر والأضحى ورأس السنة الهجرية والمولد). التطبيق بيعرضها من
 *    `holidays_declared.js` المعلن، والجدول اللي تحت **مدمج للمقارنة** بس: بيقيس الجدول الفلكي على الإعلان
 *    الرسمي ويطلّع الفرق، ومش بيستخدم لعرض عطلة مكان الإعلان.
 *
 * المصادر الثابتة:
 *  · قانون العمل رقم ١٤ لسنة ٢٠٢٥ + قرار وزير العمل رقم ٢٩٤ لسنة ٢٠٢٥ (قائمة العطلات الرسمية بأجر كامل)
 *    — sis.gov.eg، وموقع رئاسة الجمهورية «العطلات الرسمية» (قرئ ٢٠٢٦-١٢-٠٦).
 *  · شم النسيم: الإثنين اللي بعد عيد القيامة القبطي (الأرثوذكسي). مقيس: ٦ مايو ٢٠٢٤ (قرار رئيس الوزراء،
 *    cabinet.gov.eg/news/75707) · ٢١ أبريل ٢٠٢٥ · ١٣ أبريل ٢٠٢٦ (صفحة العطلات الرسمية).
 */
object EgyptHolidays {

    /** عطلة ثابتة: [month]/[day] ميلادي، والاسم، ومصدره كما هو مكتوب في القانون أو صفحة الرئاسة. */
    class Fixed(val month: Int, val day: Int, val name: String, val source: String)

    private const val SRC_LAW = "قانون العمل ١٤/٢٠٢٥ + قرار وزير العمل ٢٩٤/٢٠٢٥ · presidency.eg العطلات الرسمية"

    /** العطلات الثابتة بالتاريخ الميلادي، بترتيب السنة. */
    val FIXED: List<Fixed> = listOf(
        Fixed(1, 7, "عيد الميلاد المجيد", SRC_LAW),
        Fixed(1, 25, "ثورة ٢٥ يناير وعيد الشرطة", SRC_LAW),
        Fixed(4, 25, "عيد تحرير سيناء", SRC_LAW),
        Fixed(5, 1, "عيد العمال", SRC_LAW),
        Fixed(6, 30, "ثورة ٣٠ يونيو", SRC_LAW),
        Fixed(7, 23, "ثورة ٢٣ يوليو", SRC_LAW),
        Fixed(10, 6, "عيد القوات المسلحة", SRC_LAW)
    )

    /** تاريخ العطلة الثابتة في سنة معيّنة. */
    fun fixedDate(f: Fixed, year: Int): LocalDate = LocalDate.of(year, f.month, f.day)

    /** العطلات الثابتة في سنة، مرتّبة بالتاريخ. */
    fun fixedOf(year: Int): List<Pair<LocalDate, Fixed>> =
        FIXED.map { fixedDate(it, year) to it }.sortedBy { it.first }

    /**
     * عيد القيامة القبطي (الأرثوذكسي) — حساب Meeus للتقويم اليولياني ثم تحويله لميلادي.
     * مقيس: ٥ مايو ٢٠٢٤ · ٢٠ أبريل ٢٠٢٥ · ١٢ أبريل ٢٠٢٦ (شوف CalendarReferenceTest).
     */
    fun copticEaster(year: Int): LocalDate {
        val a = year % 4
        val b = year % 7
        val c = year % 19
        val d = (19 * c + 15) % 30
        val e = (2 * a + 4 * b - d + 34) % 7
        val month = (d + e + 114) / 31
        val day = (d + e + 114) % 31 + 1
        return julianToGregorian(year, month, day)
    }

    /** شم النسيم: الإثنين اللي بعد عيد القيامة القبطي. */
    fun shamElNessim(year: Int): LocalDate {
        val easter = copticEaster(year)
        val shift = (DayOfWeek.MONDAY.value - easter.dayOfWeek.value + 7) % 7
        return easter.plusDays((if (shift == 0) 7 else shift).toLong())
    }

    /**
     * الجدول المدمج للمتحركة: التواريخ اللي **أعلنتها دار الإفتاء المصرية** فعلًا، بالهجري وبالميلادي.
     * الغرض: مقارنة الجدول الفلكي (أم القرى) بالإعلان، مش توليد عطلة.
     * المصادر: بيان شوال ١٤٤٦ (٢٩ مارس ٢٠٢٥) · بيان ذي الحجة ١٤٤٦ · بيان شوال ١٤٤٧ (١٩ مارس ٢٠٢٦) ·
     * بيان ذي الحجة ١٤٤٧ (١٧ مايو ٢٠٢٦) · بيان المحرم ١٤٤٨ (١٥ يونيو ٢٠٢٦) — dar-alifta.org.
     */
    class Official(
        val hijriYear: Int,
        val muharram: LocalDate?,
        val fitr: LocalDate?,
        val arafat: LocalDate?,
        val adha: LocalDate?,
        val mawlid: LocalDate?,
        val source: String
    )

    val OFFICIAL: List<Official> = listOf(
        Official(1446, null, LocalDate.of(2025, 3, 31), LocalDate.of(2025, 6, 5), LocalDate.of(2025, 6, 6), null,
            "دار الإفتاء: عيد الفطر الاثنين ٣١ مارس ٢٠٢٥ (بيان ٢٩ مارس) · وقفة عرفة الخميس ٥ يونيو · الأضحى الجمعة ٦ يونيو (صفحة الرئاسة ٢٠٢٥)"),
        Official(1447, LocalDate.of(2025, 6, 26), LocalDate.of(2026, 3, 20), LocalDate.of(2026, 5, 26), LocalDate.of(2026, 5, 27), LocalDate.of(2025, 9, 4),
            "دار الإفتاء: شوال ١٤٤٧ الجمعة ٢٠ مارس ٢٠٢٦ (بيان ١٩ مارس) · وقفة عرفة الثلاثاء ٢٦ مايو · الأضحى الأربعاء ٢٧ مايو (بيان ١٧ مايو) · رأس السنة ١٤٤٧ الخميس ٢٦ يونيو ٢٠٢٥ والمولد الخميس ٤ سبتمبر ٢٠٢٥ (صفحة الرئاسة ٢٠٢٥)"),
        Official(1448, LocalDate.of(2026, 6, 16), null, null, null, null,
            "دار الإفتاء: المحرم ١٤٤٨ الثلاثاء ١٦ يونيو ٢٠٢٦ (بيان ١٥ يونيو)")
    )

    /** سطر مقارنة واحد: المناسبة، تاريخ الإعلان، تاريخ الجدول، والفرق بالأيام. */
    class Delta(val what: String, val official: LocalDate, val computed: LocalDate?, val days: Long?)

    /**
     * يقارن الجدول المدمج بالجدول الفلكي [table] عند [offset] يوم. بيرجّع صفوف للمقارنة والاختبار،
     * ومش بيغيّر أي حاجة في العرض.
     */
    fun compare(table: Hijri.Table, offset: Int = 0): List<Delta> {
        val out = ArrayList<Delta>()
        for (o in OFFICIAL) {
            fun add(what: String, hm: Int, hd: Int, announced: LocalDate?) {
                if (announced == null) return
                val c = fromHijri(table, o.hijriYear, hm, hd)?.plusDays(offset.toLong())
                out.add(Delta("${o.hijriYear} $what", announced, c, if (c == null) null else c.toEpochDay() - announced.toEpochDay()))
            }
            add("محرم ١", 1, 1, o.muharram)
            add("شوال ١", 10, 1, o.fitr)
            add("ذي الحجة ٩", 12, 9, o.arafat)
            add("ذي الحجة ١٠", 12, 10, o.adha)
            add("ربيع الأول ١٢", 3, 12, o.mawlid)
        }
        return out
    }

    /** هجري ← ميلادي من أطوال شهور الجدول نفسه، مع تحقّق عكسي (لو الجدول مش متسق يرجع null). */
    fun fromHijri(t: Hijri.Table, hy: Int, hm: Int, hd: Int): LocalDate? {
        val idx = (hy - t.baseYear) * 12 + (hm - 1)
        if (idx < 0 || idx >= t.months.size) return null
        if (hd < 1 || hd > t.months[idx]) return null
        var days = 0L
        for (i in 0 until idx) days += t.months[i]
        val d = LocalDate.ofEpochDay(t.anchor / 86_400_000L + days + (hd - 1))
        val back = Hijri.g2h(t, d.year, d.monthValue, d.dayOfMonth) ?: return null
        return if (back[0] == hy && back[1] == hm && back[2] == hd) d else null
    }

    /** ميلادي ليولياني ← ميلادي جريجوري (التقويم اليولياني ثابت الطول في حساب القيامة). */
    private fun julianToGregorian(y: Int, m: Int, d: Int): LocalDate {
        // JDN للتقويم اليولياني (نفس المعادلة المستخدمة في اختبار التقويم المصري القديم).
        val a = (14 - m) / 12
        val y2 = y + 4800 - a
        val m2 = m + 12 * a - 3
        val jdn = d + (153 * m2 + 2) / 5 + 365 * y2 + y2 / 4 - 32083
        return LocalDate.ofEpochDay(jdn - 2_440_588L)
    }
}
