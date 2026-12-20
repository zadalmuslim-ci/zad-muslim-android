/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.deeds

/**
 * خزنة الأعمال — المنطق النقي.
 *
 * قيود مقصودة: صفر اعتماديات أندرويد، صفر شبكة، صفر صلاحيات، صفر ملفات.
 * كل التاريخ بـ«يوم من الحقبة» (epoch day) = عدد الأيام من ١٩٧٠-٠١-٠١، رقم صحيح واحد.
 * مش مستخدم java.time ولا java.util: عشان الكود يشتغل بنفس النتيجة على أي minSdk وعلى JVM في التستات،
 * وعشان مفيش منطقة زمنية تدخل في الحساب — المنطقة بتتحوّل ليوم واحد مرة واحدة في الطبقة اللي فوق.
 *
 * مفيش أي نص وعظ أو تحفيز في الملف ده: أسماء الأعمال وأرقام وبس.
 */

/** الأعمال الأربعة. البت هو التمثيل الوحيد — التخزين والمقارنة والدمج كلهم على البت. */
enum class Deed(val bit: Int, val label: String) {
    WIRD(1, "ورد القرآن"),
    HIFZ(2, "الحفظ"),
    SAWM(4, "الصيام"),
    SADAQA(8, "الصدقة");

    companion object {
        val ALL: List<Deed> = values().toList()
        fun of(mask: Int): List<Deed> = ALL.filter { mask and it.bit != 0 }
    }
}

/** تاريخ مدني: سنة وشهر ويوم. */
data class CivilDate(val year: Int, val month: Int, val day: Int)

/**
 * حساب التاريخ المدني من رقم اليوم والعكس (خوارزمية civil-from-days).
 * المرجع: Howard Hinnant, "chrono-Compatible Low-Level Date Algorithms". اتنقلت حرفيًا.
 * الأرقام اللي فيها (719468، 146097، 153، 36524…) مش تقديرات: دي بنية التقويم الميلادي نفسه.
 */
object DeedCalendar {

    fun epochDayOf(year: Int, month: Int, day: Int): Int {
        val y = if (month <= 2) year - 1 else year
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val mp = if (month > 2) month - 3 else month + 9
        val doy = (153 * mp + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    fun civilOf(epochDay: Int): CivilDate {
        val z = epochDay + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        return CivilDate(if (m <= 2) y + 1 else y, m, d)
    }

    /**
     * اليوم من مللي ثانية + منطقة زمنية، من غير java.time:
     * (الوقت المحلي بالمللي) ÷ ٨٦٤٠٠٠٠٠ بالتقريب لتحت = رقم اليوم. الحدود بتتحسب بتوقيت الجهاز نفسه.
     */
    fun epochDayOfMillis(millis: Long, zone: java.util.TimeZone): Int {
        val local = millis + zone.getOffset(millis)
        return Math.floorDiv(local, 86_400_000L).toInt()
    }

    /** فهرس اليوم في الأسبوع، الأحد = ٠ (الأسبوع العربي يبدأ بالأحد). ١٩٧٠-٠١-٠١ كان خميس = ٤. */
    fun weekdayIndex(epochDay: Int): Int = ((epochDay + 4) % 7 + 7) % 7

    fun isLeap(year: Int): Boolean = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

    fun daysInMonth(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeap(year)) 29 else 28
        else -> 0
    }

    fun firstEpochDayOfMonth(year: Int, month: Int): Int = epochDayOf(year, month, 1)

    /** أيام الشهر كأرقام حقبة. */
    fun daysOfMonth(year: Int, month: Int): List<Int> {
        val first = firstEpochDayOfMonth(year, month)
        return (0 until daysInMonth(year, month)).map { first + it }
    }

    /** شبكة الشهر: خانات فاضية في الأول لحد أول يوم، وبعدها رقم اليوم (١..٣١)، الأحد أول عمود. */
    fun monthGrid(year: Int, month: Int): List<Int?> {
        val first = firstEpochDayOfMonth(year, month)
        val lead = weekdayIndex(first)
        val n = daysInMonth(year, month)
        return List(lead) { null } + (1..n).map { it }
    }
}

/** ملخّص شهر: أعداد فقط. */
data class MonthSummary(
    val year: Int,
    val month: Int,
    /** عدد الأيام المسجَّلة لكل عمل. */
    val perDeed: Map<Deed, Int>,
    /** أيام فيها عمل واحد على الأقل. */
    val recordedDays: Int,
    /** أيام فيها الأربعة كاملة. */
    val fullDays: Int,
    /** قناع كل يوم في الشهر (يوم الشهر → البتات). اليوم الفاضي مش موجود في الخريطة. */
    val masks: Map<Int, Int>,
)

/**
 * السجل نفسه: يوم → بتات. غير قابل للتغيير: كل عملية بترجّع سجل جديد.
 * الأيام اللي قناعها صفر مش موجودة في الخريطة أصلًا، فالحجم بيساوي عدد الأيام المسجَّلة فعلًا.
 */
data class DeedLog(val days: Map<Int, Int> = emptyMap()) {

    fun mask(day: Int): Int = days[day] ?: 0

    fun has(day: Int, deed: Deed): Boolean = (mask(day) and deed.bit) != 0

    /** تبديل عمل في يوم. لو القناع رجع صفر، اليوم بيتشال من الخريطة. */
    fun toggle(day: Int, deed: Deed): DeedLog = put(day, mask(day) xor deed.bit)

    fun set(day: Int, deed: Deed, on: Boolean): DeedLog {
        val m = if (on) mask(day) or deed.bit else mask(day) and deed.bit.inv()
        return put(day, m)
    }

    private fun put(day: Int, mask: Int): DeedLog =
        DeedLog(if (mask == 0) days - day else days + (day to mask))

    /** تصفير اليوم: اليوم بيتشال بالكامل (مش بيتسجّل صف فاضي). */
    fun resetDay(day: Int): DeedLog = DeedLog(days - day)

    /** الأيام المسجَّلة لعمل، مرتبة تصاعديًا. */
    fun daysOf(deed: Deed): List<Int> = days.filterValues { it and deed.bit != 0 }.keys.sorted()

    /**
     * السلسلة الحالية: عدد الأيام المتتالية المنتهية بالنهارده لو النهارده مسجَّل،
     * أو بالنهارده-١ لو النهارده مش مسجَّل (اليوم لسه ما خلصش، فمش بنقطعه).
     * لو الاتنين مش مسجَّلين: صفر.
     */
    fun streak(deed: Deed, today: Int): Int {
        var d = if (has(today, deed)) today else today - 1
        var n = 0
        while (has(d, deed)) { n++; d-- }
        return n
    }

    /** أطول سلسلة مسجَّلة في السجل كله (مش مرتبطة بالنهارده). */
    fun bestStreak(deed: Deed): Int {
        val list = daysOf(deed)
        if (list.isEmpty()) return 0
        var best = 1; var run = 1
        for (i in 1 until list.size) {
            run = if (list[i] == list[i - 1] + 1) run + 1 else 1
            if (run > best) best = run
        }
        return best
    }

    fun countInMonth(deed: Deed, year: Int, month: Int): Int =
        DeedCalendar.daysOfMonth(year, month).count { has(it, deed) }

    fun summary(year: Int, month: Int): MonthSummary {
        val per = LinkedHashMap<Deed, Int>()
        for (d in Deed.ALL) per[d] = countInMonth(d, year, month)
        val masks = LinkedHashMap<Int, Int>()
        var recorded = 0; var full = 0
        for (day in 1..DeedCalendar.daysInMonth(year, month)) {
            val e = DeedCalendar.epochDayOf(year, month, day)
            val m = mask(e)
            if (m != 0) {
                masks[day] = m
                recorded++
                if (m and 15 == 15) full++
            }
        }
        return MonthSummary(year, month, per, recorded, full, masks)
    }

    /** دمج اتحاد: بتات اليوم بتتجمع بـ OR. ما بيمسحش حاجة، وتكراره بنفس النتيجة (idempotent). */
    fun mergedWith(other: DeedLog): DeedLog {
        if (other.days.isEmpty()) return this
        val out = LinkedHashMap(days)
        for ((day, m) in other.days) {
            val a = out[day] ?: 0
            val u = a or m
            if (u != 0) out[day] = u
        }
        return DeedLog(out)
    }

    val recordedDayCount: Int get() = days.size
}

/**
 * ترميز نصّي مضغوط للسجل: `v1;19723=15,19724=1` — مرتب باليوم، فالناتج واحد دايمًا لنفس السجل.
 * ده اللي بيتخزن في SharedPreferences، وهو نفسه اللي بيدخل النسخة الاحتياطية تحت مفتاح واحد.
 */
object DeedCodec {
    const val VERSION = 1

    fun encode(log: DeedLog): String {
        val body = log.days.toSortedMap().entries.joinToString(",") { (d, m) -> "$d=$m" }
        return "v$VERSION;" + body
    }

    /** بترجّع null لو النص مش من عندنا أو بايظ — مش بترجّع سجل فاضي، عشان الفاضي يبان مش خطأ. */
    fun decode(text: String?): DeedLog? {
        if (text.isNullOrBlank()) return null
        val head = text.substringBefore(';', "")
        if (head != "v$VERSION") return null
        val body = text.substringAfter(';', "")
        if (body.isEmpty()) return DeedLog()
        val out = LinkedHashMap<Int, Int>()
        for (part in body.split(',')) {
            val eq = part.indexOf('=')
            if (eq <= 0 || eq == part.length - 1) return null
            val day = part.substring(0, eq).toIntOrNull() ?: return null
            val mask = part.substring(eq + 1).toIntOrNull() ?: return null
            if (mask and 15.inv() != 0) return null
            if (mask != 0) out[day] = mask
        }
        return DeedLog(out)
    }
}
