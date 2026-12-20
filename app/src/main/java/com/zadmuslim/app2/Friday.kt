/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.util.Calendar
import java.util.TimeZone

/**
 * بند ١٣٠ — تذكير سورة الكهف يوم الجمعة. منطق خالص (بلا أندرويد) يُختبر على JVM:
 * أقرب جمعة قادمة على وقت الجدار المحلي. الجدولة نفسها one-shot في AlarmScheduler،
 * ويعيد التطبيق تسليحها في أربع لحظات: عند فتح التطبيق (MainActivity.onCreate)، وبعد إعادة التشغيل، وبعد تحديث التطبيق، وعند وصول المنبّه نفسه — بلا تكرار ولا polling.
 */
object Friday {
    const val DEFAULT_HH = 10
    const val DEFAULT_MM = 0

    /** أول جمعة بعد الآن (أو اليوم نفسه إن لم يمض وقتها) على hh:mm بالتوقيت المعطى. */
    fun next(nowMillis: Long, hh: Int, mm: Int, tz: TimeZone): Long {
        val h = if (hh in 0..23) hh else DEFAULT_HH
        val m = if (mm in 0..59) mm else DEFAULT_MM
        val c = Calendar.getInstance(tz)
        c.timeInMillis = nowMillis
        c.set(Calendar.HOUR_OF_DAY, h)
        c.set(Calendar.MINUTE, m)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        var add = (Calendar.FRIDAY - c.get(Calendar.DAY_OF_WEEK) + 7) % 7
        if (add == 0 && c.timeInMillis <= nowMillis) add = 7
        c.add(Calendar.DAY_OF_MONTH, add)
        return c.timeInMillis
    }

    /** هل اللحظة جمعة؟ (لاختبار الحساب وللعرض) */
    fun isFriday(millis: Long, tz: TimeZone): Boolean {
        val c = Calendar.getInstance(tz); c.timeInMillis = millis
        return c.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
    }
}
