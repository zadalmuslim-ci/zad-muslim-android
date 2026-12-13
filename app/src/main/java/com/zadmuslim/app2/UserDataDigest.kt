/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * قراءة واحدة لبيانات المستخدم المخزّنة في شاشات [UserDataSpecs].
 *
 * السبب: القوالب كانت بتحفظ ومحدش بيقرا. القاعدة اللي الملف ده بيخدمها:
 * **الشاشة اللي بتحفظ لازم فيه مكان تاني بيقرا.** أي معرّف بيتحسب «موصّل» لازم يكون له
 * نداء من ملف شاشة (مش من ملفات القوالب نفسها)، وبوابة [UserDataReadPathTest] بتمنع الرجوع.
 *
 * كل الدوال النقية ([onDay] · [streakOf] · [sinceDaysOf]) بتشتغل على قايمة صفوف، فبتتختبر
 * على الـJVM من غير أندرويد ومن غير مخزن.
 */
object UserDataDigest {

    /** يوم ميلادي برقم — نفس وحدة [UDRow.day]. صفر = «مش مختوم بتاريخ». */
    fun todayEpochDay(context: android.content.Context? = null): Long =
        AppClock.gregorianToday(context).toEpochDay()

    fun count(id: String): Int = UserData.rows(id).size

    fun today(id: String, context: android.content.Context? = null): Int =
        onDay(UserData.rows(id), todayEpochDay(context))

    fun last(id: String): UDRow? = UserData.rows(id).lastOrNull()

    /** مدخلات حاسبة محفوظة — قراءة حقيقية للمدخلات اللي المستخدم كتبها. */
    fun inputs(id: String): Map<String, Long> = UserData.inputs(id)

    /** عدد المفاتيح المفتوحة في شاشة إعدادات — قراءة حقيقية لعلامات المستخدم. */
    fun flagsOn(id: String): Int = UserData.flags(id).count { it.value }

    /** عدد المفاتيح كلها (المعروضة على الشاشة). */
    fun flagsAll(id: String): Int = UserData.flags(id).size

    fun streak(id: String, today: Long): Int = streakOf(UserData.rows(id), today)

    fun sinceDays(id: String, days: Int, today: Long): Int = sinceDaysOf(UserData.rows(id), days, today)

    /** أقرب قيد مختوم بتاريخه من النهاردة وطالع (مناسبات · مواعيد). */
    fun nextUpcoming(id: String, today: Long): UDRow? = nextUpcomingOf(UserData.rows(id), today)

    // ---------------------------------------------------------------- نقي (JVM)

    /** عدد القيود المختومة باليوم ده. اليوم صفر معناه «مش مختوم»، فمش بيتحسب يومًا. */
    fun onDay(rows: List<UDRow>, day: Long): Int =
        if (day <= 0L) 0 else rows.count { it.day == day }

    /**
     * سلسلة أيام متتالية تنتهي بالنهاردة أو بإمبارح — «سجّلت كل يوم» مش «مجموع الأيام».
     * صفر يعني مفيش سلسلة شغالة.
     */
    fun streakOf(rows: List<UDRow>, today: Long): Int {
        if (today <= 0L) return 0
        val days = rows.mapNotNull { if (it.day > 0L) it.day else null }.toHashSet()
        if (days.isEmpty()) return 0
        var start = when {
            days.contains(today) -> today
            days.contains(today - 1) -> today - 1
            else -> return 0
        }
        var n = 0
        while (days.contains(start)) { n++; start-- }
        return n
    }

    /** أقرب قيد يومه النهاردة أو بعده. صفر = مش مختوم، فمش بيتحسب موعدًا. */
    fun nextUpcomingOf(rows: List<UDRow>, today: Long): UDRow? {
        if (today <= 0L) return null
        return rows.filter { it.day >= today }.minByOrNull { it.day }
    }

    /** عدد الأيام اللي فيها قيد خلال آخر [days] يوم (شاملة النهاردة). */
    fun sinceDaysOf(rows: List<UDRow>, days: Int, today: Long): Int {
        if (days <= 0 || today <= 0L) return 0
        val from = today - days + 1
        return rows.count { it.day in from..today }
    }
}
