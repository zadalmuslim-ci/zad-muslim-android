/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/**
 * الورد اليومي لخطة الختمة: عدد صفحات ودقايق، محسوبين من مكان المستخدم ومن الأيام المتبقية للهدف.
 *
 * القاعدة: الورد = باقي الصفحات ÷ الأيام المتبقية (بتقريب لفوق، عشان ما يفضلش عليه صفحات فى الآخر).
 * لو فات أيام، الأيام المتبقية بتقل فالورد بيكبر لوحده — مفيش خطة تانية ومفيش لوم: نفس المعادلة
 * بتشتغل على «النهاردة» الجديد. ولو الهدف فات خلاص، الأيام بتتحسب يوم واحد والورد بيبقى باقي الصفحات
 * كلها، فالشاشة تقدر تقول «الهدف فات» وتقترح تاريخ جديد.
 *
 * الدقايق: الورد × وقت الصفحة، وبتتقرب لفوق. `tenthsPerPage` بعُشر الدقيقة (١٥ = دقيقة ونص) عشان
 * الأرقام تفضل صحيحة ومايبقاش فيه كسور عشرية بتتخزن.
 */
object KhatmaWard {

    /** صفحات مصحف المدينة. */
    const val PAGES = 604

    /** أطول هدف بنحسبه: عشر سنين. */
    const val MAX_DAYS_AHEAD = 3650L

    /** وقت الصفحة الافتراضي: دقيقة ونص، بعُشر الدقيقة. */
    const val DEFAULT_TENTHS_PER_PAGE = 15

    /** أقل وقت للصفحة وأكتره، عشان قسمة غلط ما تطلعش أرقام خرافية. */
    const val MIN_TENTHS_PER_PAGE = 1
    const val MAX_TENTHS_PER_PAGE = 600

    /** خطة محسوبة: ورد بالصفحات، ورد بالدقايق، والأيام المتبقية، وهل الهدف لسه ممكن. */
    data class Plan(val pagesPerDay: Int, val minutesPerDay: Int, val daysLeft: Int, val leftPages: Int, val done: Boolean)

    /** الأيام المتبقية للهدف، على الأقل يوم واحد. */
    fun daysLeft(targetDay: Long, today: Long): Int = (targetDay - today).coerceIn(1L, MAX_DAYS_AHEAD).toInt()

    /** الورد بالصفحات: باقي الصفحات ÷ الأيام، بتقريب لفوق، وصفحة واحدة على الأقل لو فيه باقي. */
    fun pagesPerDay(page: Int, daysLeft: Int): Int {
        val left = (PAGES - page.coerceIn(0, PAGES))
        if (left <= 0) return 0
        val days = daysLeft.coerceIn(1, MAX_DAYS_AHEAD.toInt())
        return ((left + days - 1) / days).coerceAtLeast(1)
    }

    /** الدقايق من الصفحات: صفحات × وقت الصفحة، بتقريب لفوق. */
    fun minutesFor(pages: Int, tenthsPerPage: Int = DEFAULT_TENTHS_PER_PAGE): Int {
        if (pages <= 0) return 0
        val t = tenthsPerPage.coerceIn(MIN_TENTHS_PER_PAGE, MAX_TENTHS_PER_PAGE)
        return ((pages.toLong() * t + 9) / 10).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    }

    /** الخطة كاملة من مكانه وتاريخ هدفه. */
    fun plan(page: Int, targetDay: Long, today: Long, tenthsPerPage: Int = DEFAULT_TENTHS_PER_PAGE): Plan {
        val p = page.coerceIn(0, PAGES)
        val days = daysLeft(targetDay, today)
        val ward = pagesPerDay(p, days)
        return Plan(ward, minutesFor(ward, tenthsPerPage), days, PAGES - p, p >= PAGES)
    }

    /**
     * نفس الخطة بعد [missed] يوم من غير قراءة: الأيام المتبقية بتقل بنفس العدد، والصفحات زي ما هي،
     * فالورد بيكبر. الهدف ما بيتغيّرش — ده قرار المستخدم، والحساب بيوصفه مش بيغيّره.
     */
    fun afterMissedDays(page: Int, targetDay: Long, today: Long, missed: Int, tenthsPerPage: Int = DEFAULT_TENTHS_PER_PAGE): Plan =
        plan(page, targetDay - missed.coerceAtLeast(0), today, tenthsPerPage)

    /**
     * تاريخ الختام لو مشي على ورد معيّن ([wardPages])، كيوم من الـepoch. الورد هنا بيتبعت صريحًا
     * لأن الحالة اللي بتهم هي الورد المسقوف بالوقت المتاح، مش الورد المحسوب من الهدف.
     */
    fun finishDay(page: Int, wardPages: Int, today: Long): Long {
        val left = (PAGES - page.coerceIn(0, PAGES)).coerceAtLeast(0)
        if (left <= 0) return today
        val ward = wardPages.coerceAtLeast(1)
        return today + ((left + ward - 1) / ward)
    }
}
