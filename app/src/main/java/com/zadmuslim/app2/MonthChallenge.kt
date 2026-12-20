/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.deeds

/** تقدّم تحدّي الشهر: أرقام فقط، محسوبة من السجل. */
data class ChallengeProgress(
    val year: Int,
    val month: Int,
    /** الهدف: عدد أيام الشهر اللي فيها الأعمال الأربعة كاملة. */
    val goal: Int,
    /** المنجز منها لحد النهارده. */
    val done: Int,
    /** الأيام الباقية في الشهر (شاملة النهارده). */
    val daysLeft: Int,
    /** أيام الشهر اللي فيها عمل واحد على الأقل. */
    val recordedDays: Int,
) {
    val percent: Int get() = if (goal <= 0) 0 else ((done * 100) / goal).coerceIn(0, 100)
    val met: Boolean get() = goal > 0 && done >= goal

    /** الهدف لسه ممكن؟ لو المنجز + الباقي أقل من الهدف، الشهر خلص والهدف ما اتوصلش. */
    val reachable: Boolean get() = done + daysLeft >= goal
}

/**
 * تحدّي الشهر: هدف شهري لعدد الأيام الكاملة (الأربعة أعمال)، ومتابعته من السجل.
 *
 * منطق نقي: صفر أندرويد وصفر تخزين — الهدف نفسه بيتخزّن في الشاشة، والحساب هنا.
 * «اليوم الكامل» = قناعه ١٥ (الأربعة). اليوم اللي فيه عمل واحد مش يوم كامل، ومش بيتحسب.
 */
// @feature monthChallenge | تحدّي الشهر | app/src/main/java/com/zadmuslim/app2/MonthChallenge.kt::object MonthChallenge | app/src/main/java/com/zadmuslim/app2/Screens.kt::ScreenDef("challenge" | wired | هدف شهري لأيام كاملة + تقدّم محسوب من السجل
object MonthChallenge {
    const val MIN_GOAL = 1
    const val MAX_GOAL = 31
    const val DEFAULT_GOAL = 20

    /** الأهداف المعروضة على الشاشة. الاختيار محصور فيها، والهدف المخزّن بره المدى بيرجع للافتراضي. */
    val GOALS: List<Int> = listOf(10, 15, 20, 25)

    private val MONTHS: List<String> = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر",
    )

    fun monthName(month: Int): String = MONTHS.getOrNull(month - 1) ?: ("شهر " + month)

    /** هدف صالح: أي رقم بره المدى بيرجع للافتراضي، مش بيرمي ومش بيقصّ. */
    fun goalOr(raw: Int): Int = if (raw in MIN_GOAL..MAX_GOAL) raw else DEFAULT_GOAL

    /** الأيام الباقية في الشهر من يوم معيّن، شاملة النهارده. صفر لو اليوم بره الشهر. */
    fun daysLeft(year: Int, month: Int, today: Int): Int {
        val last = DeedCalendar.epochDayOf(year, month, DeedCalendar.daysInMonth(year, month))
        return (last - today + 1).coerceAtLeast(0)
    }

    fun progress(log: DeedLog, year: Int, month: Int, goal: Int, today: Int): ChallengeProgress {
        val s = log.summary(year, month)
        return ChallengeProgress(year, month, goalOr(goal), s.fullDays, daysLeft(year, month, today), s.recordedDays)
    }
}
