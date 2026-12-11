/* © زاد المسلم · 2026 */
package com.zadmuslim.app2


/**
 * ويدجت رمضان — **عدّادان: الإفطار والسحور**، من نفس حساب المواقيت اللي المنبّه بيستخدمه
 * ([PrayerAlarms.timesFor]) — مفيش حساب فلكي جديد ولا نسخة تانية من المواقيت.
 *
 * **صفر شبكة · صفر صلاحية جديدة · صفر منبّه دوري**: الودجت بيترسم عند إضافته وعند فتح التطبيق وعند
 * أذان أي صلاة (نفس `refresh` بتاع [ZadWidget])، والعدّاد بيتحسب من الساعة عند الرسم — مش مؤقّت شغّال.
 *
 * **المنطق كله في [RamadanCountdown] ودواله حسابية بحتة** (بتاخد الوقت كمعامل)، فبيتجرّب على الJVM
 * من غير شاشة ولا جهاز.
 */
object RamadanCountdown {

    /** المرحلة اللي إحنا فيها دلوقتي. */
    enum class Phase { SUHOOR, IFTAR, NIGHT }

    /**
     * المرحلة من الوقت الحالي: قبل الفجر ⇒ عدّاد السحور · بين الفجر والمغرب ⇒ عدّاد الإفطار ·
     * بعد المغرب ⇒ عدّاد سحور بكرة.
     */
    fun phase(now: Long, fajrToday: Long, maghribToday: Long): Phase = when {
        now < fajrToday -> Phase.SUHOOR
        now < maghribToday -> Phase.IFTAR
        else -> Phase.NIGHT
    }

    /** الهدف القادم: (اسم العدّاد، اللحظة). */
    fun target(now: Long, fajrToday: Long, maghribToday: Long, fajrTomorrow: Long): Pair<String, Long> =
        when (phase(now, fajrToday, maghribToday)) {
            Phase.SUHOOR -> "السحور" to fajrToday
            Phase.IFTAR -> "الإفطار" to maghribToday
            Phase.NIGHT -> "السحور" to fajrTomorrow
        }

    /** «٥:٣٠:٠٧» — ساعات:دقايق:ثواني، وبأرقام عربية. الوقت السالب بيرجع صفر. */
    fun remaining(ms: Long): String {
        val t = if (ms < 0) 0L else ms / 1000L
        return SkinC.num((t / 3600).toInt()) + ":" + pad((t % 3600) / 60) + ":" + pad(t % 60)
    }

    /** خانة بخانتين بأرقام عربية — «٠٧» مش «٧» (الساعات بتفضل بلا صفر). */
    private fun pad(v: Long): String {
        val s = if (v < 10) "0" + v else "" + v
        return s.map { c -> if (c in '0'..'9') "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669"[c - '0'] else c }.joinToString("")
    }

    /** «الإفطار ٢:٤١:٠٩» — السطر اللي الودجت بيعرضه. */
    fun line(now: Long, fajrToday: Long, maghribToday: Long, fajrTomorrow: Long): String {
        val (name, at) = target(now, fajrToday, maghribToday, fajrTomorrow)
        return name + " " + remaining(at - now)
    }

    /** بداية اليوم الميلادي للحظة [now] — بنفس تقويم الجهاز، بلا نسخة تانية من الحساب. */
    fun dayStart(now: Long): Long = java.util.Calendar.getInstance().apply {
        timeInMillis = now
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun nextDayStart(dayStart: Long): Long = java.util.Calendar.getInstance().apply {
        timeInMillis = dayStart; add(java.util.Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis

    /** رقم يوم رمضان من تاريخ هجري (شهر ٩)، أو `null` لو الشهر مش رمضان. */
    fun ramadanDay(hijriYear: Int, hijriMonth: Int, hijriDay: Int): Int? =
        if (hijriMonth == 9 && hijriDay in 1..30) hijriDay else null
}
