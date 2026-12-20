/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/**
 * خطة ختمة ذكية — منطق نقي: تاريخ هدف، موضع حالي، ورد يومي محسوب، وإعادة توزيع عند تفويت أيام.
 *
 * **الفكرة:** الخطة مش جدول أيام محفوظ؛ الخطة = (تاريخ الهدف، الصفحة الجاية، سقف الورد اليومي).
 * الورد بيتحسب **كل يوم** من اللي فاضل والأيام الباقية، فلو المستخدم فات أيام الورد بيكبر لوحده
 * والهدف بيفضل زي ما هو. مفيش «خطة اتكسرت» ومفيش إعادة بناء بالإيد.
 *
 * **الصدق قبل الجمال:** لو الحساب مش ممكن (الهدف فات، أو الورد المطلوب أكبر من السقف اللي المستخدم
 * حدده)، الدالة بترجع [State.Impossible] بحالة صريحة وأقل عدد أيام ممكن — مش خطة كاذبة بتوعد بتاريخ
 * مستحيل. والأقل ده محسوب من السقف: `ceil(المتبقي / السقف)`.
 *
 * **التواريخ أرقام:** نفس عقد [Hifz] — يوم مدني (epoch day). الحساب المدني هنا مستقل تمامًا
 * (خوارزمية days_from_civil/civil_from_days المعروفة) فمش بيعتمد على `java.time` ولا على منطقة زمنية،
 * والاختبار بيقارن نتايجه بـ`java.time.LocalDate` على مدى آلاف الأيام كمرجع.
 */
object Khatma {

    /** عدد صفحات المصحف — نفس الرقم المثبّت في جدول الصفحات المشحون (٦٠٤). */
    const val TOTAL_PAGES = 604

    /** الصفحة اللي بعد آخر صفحة = الختمة خلصت. */
    const val FINISHED_PAGE = TOTAL_PAGES + 1

    /** أجزاء المصحف. */
    const val JUZ_COUNT = 30

    /** صفحات الجزء الواحد تقريبًا (٦٠٤ ÷ ٣٠). */
    const val PAGES_PER_JUZ = TOTAL_PAGES.toDouble() / JUZ_COUNT

    /**
     * سقف الورد اليومي الافتراضي: ٣٠ صفحة (جزء ونصف).
     * ليه ٣٠ مش ٢٠: ختمة الشهر محتاجة ٢١ صفحة في اليوم (⌈٦٠٤÷٣٠⌉)، فسقف الجزء الواحد كان بيقول
     * «مستحيل» لهدف هو أشهر هدف عند الناس. الـ٣٠ بتسمح بختمة شهر وتفضل وعدًا معقولًا.
     * السقف مش مخفي: المستخدم بيغيّره من الشاشة، ولو الهدف مش ممكن بالسقف ده التطبيق بيقولها صريحة.
     */
    const val DEFAULT_MAX_DAILY_PAGES = 30

    /** أقصى سقف ممكن: مصحف كامل في يوم (الحد الفيزيائي، مش تشجيع). */
    const val MAX_DAILY_PAGES = TOTAL_PAGES

    /**
     * الخطة. [nextPage] من ١ لـ[FINISHED_PAGE]: الصفحة اللي لسه ما اتقرأتش.
     * [maxDailyPages] سقف المستخدم اليومي — بيحدد امتى الخطة بتبقى مستحيلة.
     */
    data class Plan(
        val targetDay: Int,
        val nextPage: Int = 1,
        val maxDailyPages: Int = DEFAULT_MAX_DAILY_PAGES,
    ) {
        /** الصفحات اللي فاضلة لحد الختمة. */
        val remaining: Int get() = (FINISHED_PAGE - nextPage).coerceIn(0, TOTAL_PAGES)

        /** اللي اتقرأ من أول المصحف. */
        val done: Int get() = (nextPage - 1).coerceIn(0, TOTAL_PAGES)

        /** نسبة التقدم ٠–١٠٠ (عدد صحيح، مقصوص لتحت فما بيوعدش بنسبة مش حقيقية). */
        val progressPercent: Int get() = done * 100 / TOTAL_PAGES
    }

    /** سبب استحالة الخطة — بنص جاهز للعرض. */
    enum class Reason(val label: String) {
        DEADLINE_PASSED("الهدف فات قبل النهاردة"),
        PACE_ABOVE_CEILING("الورد المطلوب أكبر من سقفك اليومي"),
    }

    /** نتيجة الحساب: خطة ممكنة، أو مستحيلة بأرقامها، أو خلصت. */
    sealed class State {
        /** خطة ممكنة: [portion] ورد النهاردة، و[finishDay] اليوم اللي الختمة بتخلص فيه لو الورد اتقرأ كل يوم. */
        class Planned(
            val plan: Plan,
            val today: Int,
            val daysLeft: Int,
            val portion: Int,
            val finishDay: Int,
            val remaining: Int,
            val progressPercent: Int,
        ) : State()

        /** مش ممكن: [minDays] أقل عدد أيام ممكن بالسقف، و[earliestDay] أقرب يوم ختام. */
        class Impossible(
            val plan: Plan,
            val today: Int,
            val reason: Reason,
            val minDays: Int,
            val earliestDay: Int,
            val remaining: Int,
            val progressPercent: Int,
        ) : State()

        /** الختمة خلصت: مفيش ورد تاني. */
        class Done(val plan: Plan) : State()
    }

    /** خطة جديدة من تاريخ هدف وموضع حالي. */
    fun start(targetDay: Int, nextPage: Int = 1, maxDailyPages: Int = DEFAULT_MAX_DAILY_PAGES): Plan =
        Plan(
            targetDay = targetDay,
            nextPage = nextPage.coerceIn(1, FINISHED_PAGE),
            maxDailyPages = maxDailyPages.coerceIn(1, MAX_DAILY_PAGES),
        )

    /**
     * الحساب اللي بيتنادى كل يوم: الورد المطلوب النهاردة من اللي فاضل والأيام الباقية.
     * دالة نقية — نفس الخطة ونفس اليوم بيدّوا نفس النتيجة، والخطة نفسها مش بتتغيّر.
     */
    fun reschedule(plan: Plan, today: Int): State {
        val p = start(plan.targetDay, plan.nextPage, plan.maxDailyPages)
        val remaining = p.remaining
        if (remaining == 0) return State.Done(p)
        val maxDaily = p.maxDailyPages.coerceIn(1, MAX_DAILY_PAGES)
        val daysLeft = p.targetDay - today + 1
        val minDays = ceilDiv(remaining, maxDaily)
        if (daysLeft <= 0) {
            return State.Impossible(
                plan = p, today = today, reason = Reason.DEADLINE_PASSED,
                minDays = minDays, earliestDay = today + minDays - 1,
                remaining = remaining, progressPercent = p.progressPercent,
            )
        }
        // 2026-12-11: الحساب بقى من مكان واحد — نفس دالة KhatmaWard اللي عليها تستات الحالات الحدّية،
        // بدل نسختين من نفس القسمة (واحدة متستة والتانية اللي بتشتغل فعلًا).
        val portion = KhatmaWard.pagesPerDay(p.nextPage - 1, daysLeft)
        if (portion > maxDaily) {
            return State.Impossible(
                plan = p, today = today, reason = Reason.PACE_ABOVE_CEILING,
                minDays = minDays, earliestDay = today + minDays - 1,
                remaining = remaining, progressPercent = p.progressPercent,
            )
        }
        // لو الورد اتقرأ كل يوم بالظبط: الختام في اليوم ده. مضمون ≤ الهدف (اختبار الخطة بيثبت ده).
        val finishDay = today + ceilDiv(remaining, portion) - 1
        return State.Planned(
            plan = p, today = today, daysLeft = daysLeft, portion = portion,
            finishDay = finishDay, remaining = remaining, progressPercent = p.progressPercent,
        )
    }

    /** سجّل قراءة [pages]: الموضع بيتقدّم بس، ومش بيعدّي الختمة. */
    fun advance(plan: Plan, pages: Int): Plan {
        if (pages <= 0) return plan
        val next = (plan.nextPage + pages).coerceIn(1, FINISHED_PAGE)
        return plan.copy(nextPage = next)
    }

    /** غيّر الموضع الحالي (المستخدم بيقول هو واقف فين). */
    fun moveTo(plan: Plan, page: Int): Plan = plan.copy(nextPage = page.coerceIn(1, FINISHED_PAGE))

    /** الورد بالأجزاء (للعرض لما المستخدم بيفكّر بالأجزاء). */
    fun juzOf(pages: Int): Double = pages / PAGES_PER_JUZ

    /** الورد بالأجزاء كنص عربي بمنزلة عشرية واحدة: ٢١ صفحة ⇒ «١٫٠». */
    fun juzText(pages: Int): String {
        val v = juzOf(pages)
        val tenths = Math.round(v * 10.0).toInt()
        return arDigits((tenths / 10).toString() + "." + (tenths % 10).toString()).replace('.', '٫')
    }

    /** قسمة بتقرّب لفوق على أعداد صحيحة موجبة. */
    fun ceilDiv(a: Int, b: Int): Int = if (b <= 0) 0 else (a + b - 1) / b

    // ------------------------------------------------------------------ التواريخ المدنية

    private val AR_DIGITS = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    /** أرقام عربية-هندية من أى نص (٦٠٤ ← ٦٠٤). */
    fun arDigits(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(if (c in '0'..'9') AR_DIGITS[c - '0'] else c)
        return sb.toString()
    }

    /** أرقام لاتينية من نص فيه أرقام عربية-هندية أو فارسية (مدخل المستخدم). */
    fun latinDigits(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(
            when (c) {
                in '٠'..'٩' -> ('0' + (c - '٠'))
                in '۰'..'۹' -> ('0' + (c - '۰'))
                else -> c
            }
        )
        return sb.toString()
    }

    fun isLeap(y: Int): Boolean = (y % 4 == 0 && y % 100 != 0) || y % 400 == 0

    fun daysInMonth(y: Int, m: Int): Int = when (m) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeap(y)) 29 else 28
        else -> 0
    }

    /** تاريخ مدني ⇒ يوم مدني. بيفترض تاريخًا صحيحًا (التحقق في [parseDate]). */
    fun toEpochDay(y0: Int, m: Int, d: Int): Int {
        val y = if (m <= 2) y0 - 1 else y0
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val mp = if (m > 2) m - 3 else m + 9
        val doy = (153 * mp + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    /** يوم مدني ⇒ [سنة، شهر، يوم]. */
    fun civil(day: Int): IntArray {
        val z = day + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y0 = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        return intArrayOf(if (m <= 2) y0 + 1 else y0, m, d)
    }

    /**
     * تاريخ من نص المستخدم: `٢٠٢٦-٠١-٠٩` أو `2026/1/9` أو بنقط. بيرجع يوم مدني أو null.
     * التاريخ المستحيل (٣٠ فبراير) بيرجع null — مش بيتقرّب.
     */
    fun parseDate(text: String?): Int? {
        if (text == null) return null
        val t = latinDigits(text.trim())
        if (t.isEmpty()) return null
        val parts = t.split('-', '/', '.')
        if (parts.size != 3) return null
        val y = parts[0].trim().toIntOrNull() ?: return null
        val m = parts[1].trim().toIntOrNull() ?: return null
        val d = parts[2].trim().toIntOrNull() ?: return null
        if (y < 1900 || y > 2200) return null
        if (m < 1 || m > 12) return null
        if (d < 1 || d > daysInMonth(y, m)) return null
        return toEpochDay(y, m, d)
    }

    /** يوم مدني ⇒ `٢٠٢٦-٠١-٠٩` بأرقام عربية-هندية. */
    fun formatDate(day: Int): String {
        val c = civil(day)
        return arDigits(pad4(c[0]) + "-" + pad2(c[1]) + "-" + pad2(c[2]))
    }

    /** يوم مدني ⇒ `٩ يناير` (قصير، للأزرار والملخصات). */
    fun formatDayMonth(day: Int): String {
        val c = civil(day)
        return arDigits(c[2].toString()) + " " + MONTHS[c[1] - 1]
    }

    private val MONTHS = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر",
    )

    private fun pad2(n: Int): String = if (n < 10) "0" + n else "" + n

    private fun pad4(n: Int): String = when {
        n >= 1000 -> "" + n
        n >= 100 -> "0" + n
        n >= 10 -> "00" + n
        else -> "000" + n
    }
}
