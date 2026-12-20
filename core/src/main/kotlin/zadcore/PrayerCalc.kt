/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import kotlin.math.*

/** Kotlin port of app/js/prayer.js (PrayTimes algorithm). Every formula is kept in the same order as the JS so results match to floating point. */
object PrayerCalc {
    class Method(val fajr: Double, val isha: String)
    val METHODS = mapOf(
        "egypt" to Method(19.5, "17.5"), "mwl" to Method(18.0, "17"), "makkah" to Method(18.5, "90 min"),
        "isna" to Method(15.0, "15"), "karachi" to Method(18.0, "18")
    )
    private fun dtr(d: Double) = d * PI / 180
    private fun rtd(r: Double) = r * 180 / PI
    private fun sin(d: Double) = kotlin.math.sin(dtr(d))
    private fun cos(d: Double) = kotlin.math.cos(dtr(d))
    private fun tan(d: Double) = kotlin.math.tan(dtr(d))
    private fun asin(x: Double) = rtd(kotlin.math.asin(x))
    private fun acos(x: Double) = rtd(kotlin.math.acos(x))
    private fun acot(x: Double) = rtd(atan(1 / x))
    private fun atan2d(y: Double, x: Double) = rtd(atan2(y, x))
    private fun fixAngle(a: Double): Double { val r = a % 360; return if (r < 0) r + 360 else r }
    private fun fixHour(h: Double): Double { val r = h % 24; return if (r < 0) r + 24 else r }
    private fun julian(y0: Int, m0: Int, d: Int): Double {
        var y = y0; var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0); val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }
    private class Sun(val declination: Double, val equation: Double)
    private fun sunPosition(jd: Double): Sun {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val e = 23.439 - 0.00000036 * d
        return Sun(asin(sin(e) * sin(l)), q / 15 - fixHour(atan2d(cos(e) * sin(l), cos(l)) / 15))
    }
    /** Keys: fajr, imsak, shurouq, dhuhr, asr, maghrib, isha (hours 0..24). NaN where the sun never reaches the angle (JS gives NaN too). */
    fun computeTimes(year: Int, month1: Int, day: Int, lat: Double, lng: Double, tz: Double,
                     method: String = "egypt", asr: String = "standard", elev: Double = 0.0,
                     adj: Map<String, Double> = emptyMap(), customFajr: Double? = null, customIsha: Double? = null): Map<String, Double> {
        val m = METHODS[method] ?: METHODS["egypt"] ?: METHODS.values.first()
        val fajrAngle = if (method == "custom") (customFajr ?: 19.5) else m.fajr
        val ishaParam = if (method == "custom") (customIsha ?: 17.5).toString() else m.isha
        val asrFactor = if (asr == "hanafi") 2.0 else 1.0
        val el = max(0.0, min(9000.0, elev))
        val riseSet = 0.833 + 0.0347 * sqrt(el)
        val jd = julian(year, month1, day) - lng / (15 * 24)
        fun midDay(t: Double) = fixHour(12 - sunPosition(jd + t).equation)
        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val s = sunPosition(jd + t)
            val n = -sin(angle) - sin(s.declination) * sin(lat)
            val d = cos(s.declination) * cos(lat)
            val v = acos(n / d) / 15
            return midDay(t) + (if (ccw) -v else v)
        }
        fun asrTime(t: Double): Double {
            val s = sunPosition(jd + t)
            val angle = -acot(asrFactor + tan(abs(lat - s.declination)))
            return angleTime(angle, t, false)
        }
        val tm = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0) // fajr shurouq dhuhr asr maghrib isha
        repeat(2) {
            tm[0] = angleTime(fajrAngle, tm[0] / 24, true)
            tm[1] = angleTime(riseSet, tm[1] / 24, true)
            tm[2] = midDay(tm[2] / 24)
            tm[3] = asrTime(tm[3] / 24)
            tm[4] = angleTime(riseSet, tm[4] / 24, false)
            tm[5] = if (ishaParam.indexOf("min") > 0) tm[4] + ishaParam.substringBefore(" ").toDouble() / 60
                    else angleTime(ishaParam.toDouble(), tm[5] / 24, false)
        }
        val keys = listOf("fajr", "shurouq", "dhuhr", "asr", "maghrib", "isha")
        val out = LinkedHashMap<String, Double>()
        fun a(k: String): Double { val v = adj[k] ?: return 0.0; return if (!v.isFinite() || abs(v) > 120) 0.0 else v }
        for ((i, k) in keys.withIndex()) out[k] = fixHour(tm[i] + tz - lng / 15 + a(k) / 60)
        val ims = adj["imsak"]?.takeIf { it.isFinite() && abs(it) <= 120 } ?: 0.0
        out["imsak"] = fixHour((out["fajr"] ?: 0.0) - 10.0 / 60 + ims / 60)
        return out
    }
}
