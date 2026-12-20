/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.*

/** Local tools only. No religious rulings or stored religious text. */
object PracticalTools {
    fun number(text: String): BigDecimal? {
        val normal = buildString {
            for (c in text.trim()) append(when (c) {
                in '٠'..'٩' -> '0' + (c - '٠')
                in '۰'..'۹' -> '0' + (c - '۰')
                '٫' -> '.'
                '−' -> '-'
                else -> c
            })
        }
        if (normal.length > 100 || !Regex("[+-]?[0-9]+(\\.[0-9]+)?").matches(normal)) return null
        return normal.toBigDecimalOrNull()
    }
    fun calculate(a: String, b: String, operation: String): String? {
        val x = number(a) ?: return null
        val y = number(b) ?: return null
        val value = when (operation) {
            "+" -> x.add(y)
            "−" -> x.subtract(y)
            "×" -> x.multiply(y)
            "÷" -> if (y.signum() == 0) return null else x.divide(y, MathContext.DECIMAL64)
            else -> return null
        }
        return value.stripTrailingZeros().toPlainString()
    }
    fun date(year: String, month: String, day: String): LocalDate? {
        return try {
            val y = number(year)?.intValueExact() ?: return null
            val m = number(month)?.intValueExact() ?: return null
            val d = number(day)?.intValueExact() ?: return null
            if (y !in 1..9999) null else LocalDate.of(y, m, d)
        } catch (_: Exception) { null }
    }
    fun daysBetween(first: LocalDate, second: LocalDate): Long = ChronoUnit.DAYS.between(first, second)

    /** Initial great-circle bearing from true north, not a sensor compass. Destination matches the stored Makkah point. */
    fun qiblaBearing(lat: Double, lng: Double): Double? {
        if (!lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        val targetLat = 21.4225; val targetLng = 39.8262
        if (abs(lat - targetLat) < 0.000001 && abs(lng - targetLng) < 0.000001) return null
        val p = Math.toRadians(lat); val q = Math.toRadians(targetLat); val dl = Math.toRadians(targetLng - lng)
        val y = sin(dl) * cos(q)
        val x = cos(p) * sin(q) - sin(p) * cos(q) * cos(dl)
        if (abs(x) < 1e-12 && abs(y) < 1e-12) return null
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }
}
