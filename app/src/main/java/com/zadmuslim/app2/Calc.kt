/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.time.LocalDate
import java.time.Period
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/**
 * محرّك الحاسبات: **حساب بحت، بلا أندرويد وبلا كومبوز** — عشان يتست من JVM مباشرة.
 *
 * القاعدة الحاكمة (محمد، أكثر من مرة): مفيش رقم من غير مصدر مكتوب يظهر للمستخدم. كل [CalcLine] معاها
 * [CalcLine.src]، والشاشة بتعرضها تحت الرقم. الحاسبة اللي معادلتها مش موثقة بترجع `null`، والشاشة
 * بتقول إنها محتاجة مصدر — مش بتحسب.
 *
 * ولا حاسبة هنا بتخترع ثابتًا: الأرقام إما نص شرعي (آية/حديث برقمه) أو معادلة رياضية منسوبة لصاحبها.
 */
data class CalcSrc(
    /** المرجع كما يظهر للمستخدم: كتاب + باب/رقم، أو فتوى + رقمها وتاريخها، أو بحث منشور. */
    val ref: String,
    /** قيد على المرجع: درجة الحديث، أو «متن فقهي لا حديث مرفوع»، أو تحفّظ. */
    val note: String = "",
    val url: String = "",
)

/** سطر نتيجة: [tag] ثابت للاختبار، و[value] نص جاهز للعرض. */
data class CalcLine(
    val tag: String,
    val label: String,
    val value: String,
    val src: List<CalcSrc> = emptyList(),
)

/**
 * نتيجة حاسبة. [gate] مش فاضي = الحالة **مقفولة بقصد** ومفيش حساب: النص بيقول السبب والباب المسمّى.
 * ده مش خطأ — ده الامتناع المقصود اللي أمر بيه محمد: «لو مش لاقي مصدر، الشاشة تفضل مقفولة».
 */
data class CalcOut(
    val lines: List<CalcLine>,
    val gate: String = "",
)

object Calc {

    // ————— ثوابت التقويم الهجري الحسابي (منسوبة، مش مقدرة) —————

    /**
     * دورة ٣٠ سنة هجرية = ١٠٦٣١ يومًا: (١٩ × ٣٥٤) + (١١ × ٣٥٥).
     * المصدر: Robert van Gent (Utrecht University), "Origin and Mathematics of the 30-Year Cycle":
     * «A complete 30-year cycle contains (19 × 354) + (11 × 355) = 10 631 days».
     */
    const val HIJRI_CYCLE_DAYS = 10631L
    const val HIJRI_CYCLE_YEARS = 30L

    /** عدد الأشهر القمرية في ٣٠ سنة = ٣٦٠ شهرًا. منه متوسط الشهر = ١٠٦٣١ ÷ ٣٦٠ = ٢٩٫٥٣٠٥٥٥ يومًا (نفس المرجع). */
    const val HIJRI_CYCLE_MONTHS = 360L

    /** متوسط السنة الهجرية بالأيام = ١٠٦٣١ ÷ ٣٠ = ٣٥٤٫٣٦٦٦٦٦… (قسمة على الثابت الموثق، لا تقدير). */
    fun meanHijriYear(): Double = HIJRI_CYCLE_DAYS.toDouble() / HIJRI_CYCLE_YEARS.toDouble()

    /** متوسط الشهر القمري = ١٠٦٣١ ÷ ٣٦٠ = ٢٩٫٥٣٠٥٥٥… يومًا. */
    fun meanLunation(): Double = HIJRI_CYCLE_DAYS.toDouble() / HIJRI_CYCLE_MONTHS.toDouble()

    val SRC_CYCLE = CalcSrc(
        ref = "Robert van Gent (جامعة أوتريخت)، بحث «Origin and Mathematics of the 30-Year Cycle»: دورة ٣٠ سنة = ١٠٦٣١ يومًا",
        note = "بحث منشور على موقع الجامعة",
        url = "https://webspace.science.uu.nl/~gent0113/islam/islam_tabcal_origin.htm",
    )
    val SRC_LUNATION = CalcSrc(
        ref = "نفس البحث: متوسط الشهر القمري = ١٠٦٣١ ÷ ٣٦٠ = ٢٩٫٥٣٠٥٥٥ يومًا",
        note = "",
        url = "https://webspace.science.uu.nl/~gent0113/islam/islam_tabcal_origin.htm",
    )
    val SRC_TABULAR_NOTE = CalcSrc(
        ref = "تنبيه: التقويم الهجري الحسابي (دورة ٣٠ سنة) قد يختلف يومًا واحدًا عن التقويم الرسمي المعتمد على الرؤية أو جدول أم القرى",
        note = "إفصاح مطلوب، ليس ثابتًا",
    )

    // ————— ٦) عمرك بالهجري —————

    /**
     * العمر بالهجري: عدد الأيام من الميلاد إلى اليوم، مقسومًا على متوسط السنة الهجرية الموثق.
     *
     * الحساب كله بأعداد صحيحة بمقام ٣٦٠ (عدد أشهر الدورة) عشان مفيش خطأ تقريب عائم:
     *   totalMonths = أيام × ٣٦٠ ÷ ١٠٦٣١
     *   years = totalMonths ÷ ١٢ · months = totalMonths % ١٢ · والباقي أيام
     *
     * مش بنستخدم جدول أم القرى هنا بقصد: الجدول المشحون يغطي ١٤٣٧–١٤٨١هـ فقط، وأي ميلاد قبل ٢٠١٥
     * خارج مداه — يعني أغلب المستخدمين. المعادلة المتوسطة تغطي أي تاريخ، ومصدرها منشور، والفرق
     * (±يوم) معلن على الشاشة.
     */
    fun hijriAge(birth: LocalDate, today: LocalDate): CalcOut {
        if (birth.isAfter(today)) {
            return CalcOut(emptyList(), gate = "تاريخ الميلاد بعد النهاردة — راجع التاريخ.")
        }
        val days = ChronoUnit.DAYS.between(birth, today)
        // أعداد صحيحة: كل وحدة = ١/٣٦٠ يوم
        val scaled = days * HIJRI_CYCLE_MONTHS              // أيام × ٣٦٠
        val totalMonths = scaled / HIJRI_CYCLE_DAYS         // أشهر قمرية كاملة
        val years = totalMonths / 12
        val months = totalMonths % 12
        val leftoverDays = (scaled - totalMonths * HIJRI_CYCLE_DAYS) / HIJRI_CYCLE_MONTHS
        val decimalYears = Math.round(days * 100.0 / meanHijriYear()) / 100.0
        val g = Period.between(birth, today)

        val lines = ArrayList<CalcLine>()
        lines.add(
            CalcLine(
                "hijri_age", "عمرك بالهجري",
                arNum(years) + " سنة و" + arNum(months) + " شهرًا و" + arNum(leftoverDays) + " يومًا",
                listOf(SRC_CYCLE, SRC_LUNATION),
            )
        )
        lines.add(
            CalcLine(
                "hijri_years", "بالسنين الهجرية العشرية",
                arNum2(decimalYears),
                listOf(CalcSrc(
                    ref = "عدد الأيام (" + arNum(days) + ") ÷ متوسط السنة الهجرية " + numEn(meanHijriYear(), 4),
                    note = "قسمة حسابية على الثابت الموثق",
                )),
            )
        )
        lines.add(
            CalcLine(
                "total_days", "عدد الأيام من الميلاد",
                arNum(days),
                emptyList(),
            )
        )
        lines.add(
            CalcLine(
                "greg_age", "للمقارنة: عمرك بالميلادي",
                arNum(g.years.toLong()) + " سنة و" + arNum(g.months.toLong()) + " شهرًا و" + arNum(g.days.toLong()) + " يومًا",
                emptyList(),
            )
        )
        lines.add(CalcLine("hijri_note", "ملاحظة", SRC_TABULAR_NOTE.ref, emptyList()))
        return CalcOut(lines)
    }

    /** بناء تاريخ من ثلاثة حقول. `null` = تاريخ غير موجود (٣١ فبراير مثلًا). */
    fun dateOf(year: Long, month: Long, day: Long): LocalDate? = try {
        LocalDate.of(year.toInt(), month.toInt(), day.toInt())
    } catch (e: DateTimeParseException) {
        null
    } catch (e: java.time.DateTimeException) {
        null
    }

    /**
     * نقطة الدخول الوحيدة للشاشة. `null` = الحاسبة معادلتها مش معلنة بعد (الشاشة بتقول كده).
     * [inputs] مفاتيحها نصوص الحقول زي ما هي في [UDSpec.fields].
     */
    fun compute(id: String, inputs: Map<String, Long>, today: LocalDate = LocalDate.now()): CalcOut? {
        when (id) {
            "hijriage" -> {
                val y = inputs[F_BIRTH_YEAR] ?: return CalcOut(emptyList(), gate = "اكتب سنة الميلاد والشهر واليوم.")
                val m = inputs[F_BIRTH_MONTH] ?: return CalcOut(emptyList(), gate = "اكتب الشهر (١–١٢).")
                val d = inputs[F_BIRTH_DAY] ?: return CalcOut(emptyList(), gate = "اكتب اليوم (١–٣١).")
                val birth = dateOf(y, m, d)
                    ?: return CalcOut(emptyList(), gate = "التاريخ ده مش موجود في التقويم — راجع السنة والشهر واليوم.")
                return hijriAge(birth, today)
            }
        }
        return null
    }

    // ————— حقول الحاسبات (مفاتيح التخزين = نصوص الحقول) —————
    const val F_BIRTH_YEAR = "سنة الميلاد"
    const val F_BIRTH_MONTH = "شهر الميلاد"
    const val F_BIRTH_DAY = "يوم الميلاد"

    // ————— تنسيق الأرقام: الشاشة عربية، فالأرقام عربية-هندية —————
    private const val AR = "٠١٢٣٤٥٦٧٨٩"

    fun arNum(n: Long): String = buildString {
        val s = Math.abs(n).toString()
        for (ch in s) append(if (ch in '0'..'9') AR[ch - '0'] else ch)
        if (n < 0) insert(0, '−')
    }

    fun arNum2(v: Double): String = arNum(Math.round(v * 100).toLong() / 100).let {
        // منزلتان عشريتان دائمًا: ٣٦٫٤٠ مش ٣٦٫٤
        val whole = Math.round(v * 100).toLong()
        val int = whole / 100
        val frac = Math.abs(whole % 100)
        arNum(int) + "٫" + (if (frac < 10) "٠" else "") + arNum(frac)
    }

    private fun numEn(v: Double, digits: Int): String = String.format("%." + digits + "f", v)
}
