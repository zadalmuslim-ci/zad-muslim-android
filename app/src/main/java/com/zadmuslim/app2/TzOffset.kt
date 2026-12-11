/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.util.TimeZone

/**
 * Summer/winter time settings (user request 22:36).
 * Auto DST detection from the device zone (can be disabled), plus a manual offset of up to ±60 minutes
 * for device/country clock mismatches. This is a DISPLAY AND SCHEDULING layer only: the astronomically
 * computed prayer time never changes. The offset is never silent — the UI shows it ("معدّل +١ ساعة").
 */
object TzOffset {
    const val MAX_MANUAL_MIN = 60

    class Settings(val manualMinutes: Int, val dstAuto: Boolean) {
        init { require(manualMinutes in -MAX_MANUAL_MIN..MAX_MANUAL_MIN) { "manual offset beyond ±60" } }
    }

    fun dstActive(tz: TimeZone, nowMillis: Long): Boolean = tz.inDaylightTime(java.util.Date(nowMillis))

    /** Total display offset in minutes: manual + 60 when auto DST is on and the zone is in DST now. */
    fun effectiveMinutes(s: Settings, tz: TimeZone, nowMillis: Long): Int =
        s.manualMinutes + (if (s.dstAuto && dstActive(tz, nowMillis)) 60 else 0)

    /** Apply to any computed instant for display/scheduling. Never changes the computed value itself. */
    fun apply(computedMillis: Long, minutes: Int): Long = computedMillis + minutes * 60_000L

    /** The label the UI must show whenever the offset is not zero. Empty string means nothing to show. */
    fun label(minutes: Int): String = when {
        minutes == 0 -> ""
        minutes % 60 == 0 -> "معدّل ${if (minutes > 0) "+" else "−"}${kotlin.math.abs(minutes) / 60} ساعة"
        else -> "معدّل ${if (minutes > 0) "+" else "−"}${kotlin.math.abs(minutes)} دقيقة"
    }
}
