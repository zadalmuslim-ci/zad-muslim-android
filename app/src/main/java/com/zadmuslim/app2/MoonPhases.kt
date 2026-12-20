/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * المحاق والبدر — محسوبين، مش من جدول (Meeus، Astronomical Algorithms، الفصل ٤٩: الأطوار الحقيقية للقمر).
 *
 * كل طور بيتحسب من k (عدد الأطوار من المحاق الوسطي في ٢٠٠٠-٠١-٠٦): المحاق k صحيح، والبدر k + ٠٫٥.
 * الناتج JDE بتوقيت TT، بنطرح منه ΔT (Espenak & Meeus ٢٠٠٥–٢٠٥٠) ونحوّله لتوقيت القاهرة.
 *
 * التحقق: المحاق ٢٠٢٦-١٢-٠٩ = ٠٠:٥١:٤٥ UTC (المرجع ٠٠:٥١:٤٦، فرق ثانية)، والبدر ٢٠٢٦-١٢-٢٤ = ٠١:٢٨:٠٨ UTC
 * (theskylive وthemoonphases: ٠١:٢٨ UTC) — الاتنين متطابقين.
 */
object MoonPhases {

    enum class Mark { NEW, FULL }

    private val CAIRO: ZoneId = ZoneId.of("Africa/Cairo")

    /** معاملات الحدود الـ٢٥ الأولى — المحاق. */
    private val NEW_C = doubleArrayOf(
        -0.40720, 0.17241, 0.01608, 0.01039, 0.00739, -0.00514, 0.00208, -0.00111, -0.00057, 0.00056,
        -0.00042, 0.00042, 0.00038, -0.00024, -0.00017, -0.00007, 0.00004, 0.00004, 0.00003, 0.00003,
        -0.00003, 0.00003, -0.00002, -0.00002, 0.00002,
    )

    /** نفس الحدود — البدر (تختلف أول ٧ معاملات بس). */
    private val FULL_C = doubleArrayOf(
        -0.40614, 0.17302, 0.01614, 0.01043, 0.00734, -0.00515, 0.00209, -0.00111, -0.00057, 0.00056,
        -0.00042, 0.00042, 0.00038, -0.00024, -0.00017, -0.00007, 0.00004, 0.00004, 0.00003, 0.00003,
        -0.00003, 0.00003, -0.00002, -0.00002, 0.00002,
    )

    /** أس E لكل حد من الـ٢٥ (E تصحيح شذوذ الشمس). */
    private val EPOW = intArrayOf(0, 1, 0, 0, 1, 1, 2, 0, 0, 1, 0, 1, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

    private fun sinDeg(x: Double): Double = sin(x * Math.PI / 180.0)

    /** ΔT بالثواني — Espenak & Meeus ٢٠٠٥–٢٠٥٠. */
    private fun deltaT(year: Double): Double {
        val t = year - 2000.0
        return 62.92 + 0.32217 * t + 0.005589 * t * t
    }

    /** k المحاق الوسطي الأقرب لسنة عشرية. */
    fun kOf(decimalYear: Double): Int = Math.round((decimalYear - 2000.0) * 12.3685).toInt()

    /** لحظة الطور: JDE (TT) ناقص ΔT ← JD بتوقيت UT. */
    private fun phase(k: Double, full: Boolean): Double {
        val t = k / 1236.85
        var jde = 2451550.09766 + 29.530588861 * k + 0.00015437 * t * t -
            0.000000150 * t * t * t + 0.00000000073 * t * t * t * t
        val e = 1 - 0.002516 * t - 0.0000074 * t * t
        val m = 2.5534 + 29.10535670 * k - 0.0000014 * t * t - 0.00000011 * t * t * t
        val mp = 201.5643 + 385.81693528 * k + 0.0107582 * t * t + 0.00001238 * t * t * t - 0.000000058 * t * t * t * t
        val f = 160.7108 + 390.67050284 * k - 0.0016118 * t * t - 0.00000227 * t * t * t + 0.000000011 * t * t * t * t
        val o = 124.7746 - 1.56375588 * k + 0.0020672 * t * t + 0.00000215 * t * t * t

        val args = doubleArrayOf(
            mp, m, 2 * mp, 2 * f, mp - m, mp + m, 2 * m, mp - 2 * f, mp + 2 * f, 2 * mp + m,
            3 * mp, m + 2 * f, m - 2 * f, 2 * mp - m, o, mp + 2 * m, 2 * mp - 2 * f, 3 * m,
            mp + m - 2 * f, 2 * mp + 2 * f, mp + m + 2 * f, mp - m + 2 * f, mp - m - 2 * f, 3 * mp + m, 4 * mp,
        )
        val c = if (full) FULL_C else NEW_C
        var s = 0.0
        for (i in args.indices) {
            val ef = when (EPOW[i]) {
                0 -> 1.0
                1 -> e
                else -> e * e
            }
            s += c[i] * ef * sinDeg(args[i])
        }

        val a = doubleArrayOf(
            299.77 + 0.107408 * k - 0.009173 * t * t, 251.88 + 0.016321 * k, 251.83 + 26.651886 * k,
            349.42 + 36.412478 * k, 84.66 + 18.206239 * k, 141.74 + 53.303771 * k, 207.14 + 2.453732 * k,
            154.84 + 7.306860 * k, 34.52 + 27.261239 * k, 207.19 + 0.121824 * k, 291.34 + 1.844379 * k,
            161.72 + 24.198154 * k, 239.56 + 25.513099 * k, 331.55 + 3.592518 * k,
        )
        val ac = doubleArrayOf(
            0.000325, 0.000165, 0.000164, 0.000126, 0.000110, 0.000062, 0.000060,
            0.000056, 0.000047, 0.000042, 0.000040, 0.000037, 0.000035, 0.000023,
        )
        for (i in a.indices) s += ac[i] * sinDeg(a[i])
        jde += s

        val year = 2000.0 + (jde - 2451545.0) / 365.25
        return jde - deltaT(year) / 86400.0
    }

    /** لحظة المحاق (k صحيح) بالـJD بتوقيت UT. */
    fun newMoonJd(k: Int): Double = phase(k.toDouble(), false)

    /** لحظة البدر (k + ٠٫٥) بالـJD بتوقيت UT. */
    fun fullMoonJd(k: Int): Double = phase(k + 0.5, true)

    private fun jdToDate(jd: Double, zone: ZoneId): LocalDate {
        val seconds = ((jd - 2440587.5) * 86400.0).roundToLong()
        return Instant.ofEpochSecond(seconds).atZone(zone).toLocalDate()
    }

    /** علامات شهر واحد: يوم الشهر ← محاق أو بدر، بتوقيت [zone] (القاهرة افتراضيًا). */
    fun marks(year: Int, month: Int, zone: ZoneId = CAIRO): Map<Int, Mark> {
        val out = HashMap<Int, Mark>()
        val k0 = kOf(year + (month - 0.5) / 12.0)
        for (k in (k0 - 1)..(k0 + 2)) {
            putIn(out, jdToDate(newMoonJd(k), zone), year, month, Mark.NEW)
            putIn(out, jdToDate(fullMoonJd(k), zone), year, month, Mark.FULL)
        }
        return out
    }

    private fun putIn(out: HashMap<Int, Mark>, d: LocalDate, year: Int, month: Int, mark: Mark) {
        if (d.year == year && d.monthValue == month) out[d.dayOfMonth] = mark
    }
}
