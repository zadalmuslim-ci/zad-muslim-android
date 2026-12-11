/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * مواقيت القاهرة ٢٠٢٦-١٢-٠٥ — تأكيد على قيمة مشتقة، مش على رقم مكتوب من الذاكرة.
 *
 * الرقم المتوقع مش مكتوب هنا: بيتحسب من معادلة موضع الشمس اللي جوه الملف، والتست بيقارن مخرَج التطبيق
 * (`PrayerAlarms.displayFor`) بالمعادلة.
 *
 * المرجع المكتوب:
 *  · خوارزمية PrayTimes — Hamid Zarrabi-Zadeh، praytimes.org (نفس المرجع اللي `PrayerCalc` بيقول إنه بورت ليه).
 *  · معادلات الشمس: Astronomical Algorithms (Jean Meeus)، الفصل ٢٥:
 *      d = JD − 2451545.0 · g = 357.529 + 0.98560028·d · q = 280.459 + 0.98564736·d
 *      L = q + 1.915·sin g + 0.020·sin 2g · e = 23.439 − 0.00000036·d
 *      decl = asin(sin e · sin L) · eqt = q/15 − atan2(cos e·sin L, cos L)/15
 *  · معاملات الهيئة المصرية العامة للمساحة: الفجر ١٩.٥° · العشاء ١٧.٥° · العصر ظل = ١
 *    (نفس `PrayerCalc.METHODS["egypt"]`، ومصدره مكتوب في الكود هناك).
 *  · القاهرة في ديسمبر على UTC+2 — مصر بترجّع التوقيت الصيفي في أبريل مش ديسمبر.
 *
 * حدود التأكيد: ±٢ دقيقة (التطبيق بيقرّب للدقيقة، وفيه دقيقة احتياط على الظهر مكتوبة في PrayerCalc).
 * والكاناري بيثبت إن المقارنة بترفض فرق ساعة كاملة — ده بالظبط عيب التوقيت الصيفي اللي اتصلح في V44.
 *
 * أمانة: المرجع هنا نفس عائلة الخوارزمية اللي التطبيق بيستخدمها، فالتست بيثبّت التطبيق على PrayTimes مش على
 * السماء. عشان كده معاه فحوصات فيزيائية مستقلة (طول النهار، الترتيب، مسافة العصر والعشاء، نطاق الشروق والمغرب)
 * بتتكسر لو النتيجة اتزحزحت ساعة أو الترتيب اتقلب.
 */
class PrayerTimesCairoTest {
    private val lat = 30.0444
    private val lng = 31.2357
    private val tz = 2.0
    private val year = 2026
    private val month = 12
    private val day = 5
    private val tol = 2
    private val fajrAngle = 19.5
    private val ishaAngle = 17.5

    // ---------------------------------------------------------------- المرجع: PrayTimes

    private fun dtr(x: Double) = x * PI / 180
    private fun rtd(x: Double) = x * 180 / PI
    private fun sn(x: Double) = sin(dtr(x))
    private fun cs(x: Double) = cos(dtr(x))
    private fun tn(x: Double) = tan(dtr(x))
    private fun asind(x: Double) = rtd(asin(x))
    private fun acosd(x: Double) = rtd(acos(x))
    private fun acotd(x: Double) = rtd(atan(1.0 / x))
    private fun atan2d(y: Double, x: Double) = rtd(atan2(y, x))
    private fun fixAngle(a: Double): Double { val r = a % 360.0; return if (r < 0) r + 360 else r }
    private fun fixHour(h: Double): Double { val r = h % 24.0; return if (r < 0) r + 24 else r }

    private fun julian(y0: Int, m0: Int, d0: Int): Double {
        var y = y0; var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0); val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d0 + b - 1524.5
    }

    /** ميل الشمس ومعادلة الزمن (Meeus ch.25 عبر PrayTimes). */
    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sn(g) + 0.020 * sn(2 * g))
        val e = 23.439 - 0.00000036 * d
        return asind(sn(e) * sn(l)) to (q / 15 - fixHour(atan2d(cs(e) * sn(l), cs(l)) / 15))
    }

    /** ساعات المواقيت بالتوقيت المحلي، محسوبة من المعادلة. */
    private fun reference(): Map<String, Double> {
        val riseSet = 0.833
        val asrFactor = 1.0
        val jd = julian(year, month, day) - lng / (15 * 24)
        fun midDay(t: Double) = fixHour(12 - sun(jd + t).second)
        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val decl = sun(jd + t).first
            val n = -sn(angle) - sn(decl) * sn(lat)
            val dd = cs(decl) * cs(lat)
            val v = acosd(n / dd) / 15
            return midDay(t) + (if (ccw) -v else v)
        }
        fun asrTime(t: Double): Double {
            val decl = sun(jd + t).first
            return angleTime(-acotd(asrFactor + tn(abs(lat - decl))), t, false)
        }
        val tm = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0)
        repeat(2) {
            tm[0] = angleTime(fajrAngle, tm[0] / 24, true)
            tm[1] = angleTime(riseSet, tm[1] / 24, true)
            tm[2] = midDay(tm[2] / 24)
            tm[3] = asrTime(tm[3] / 24)
            tm[4] = angleTime(riseSet, tm[4] / 24, false)
            tm[5] = angleTime(ishaAngle, tm[5] / 24, false)
        }
        tm[2] += 1.0 / 60 // نفس دقيقة الاحتياط المكتوبة في PrayerCalc
        val keys = listOf("fajr", "shurouq", "dhuhr", "asr", "maghrib", "isha")
        return keys.withIndex().associate { (i, k) -> k to fixHour(tm[i] + tz - lng / 15) }
    }

    private fun minutesOf(millis: Long, zone: TimeZone): Int {
        val c = Calendar.getInstance(zone).apply { timeInMillis = millis }
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    /** المسند اللي بيتقاس عليه — والكاناري بيختبره هو نفسه. */
    private fun within(appMin: Int, refMin: Int, tolMin: Int) = abs(appMin - refMin) <= tolMin

    private fun hm(min: Int) = "%d:%02d".format(min / 60, min % 60)

    /**
     * مرجع **خارجي** — مش من الكود ولا من معادلة الملف ده.
     *
     * Aladhan (خدمة مواقيت مستقلة)، الطريقة ٥ = الهيئة المصرية العامة للمساحة (فجر ١٩.٥ · عشاء ١٧.٥)،
     * إحداثيات القاهرة 30.0444/31.2357، 2026-12-05، Africa/Cairo:
     *   https://api.aladhan.com/v1/timings/05-12-2026?latitude=30.0444&longitude=31.2357&method=5
     * الرد: Fajr 05:04 · Sunrise 06:36 · Dhuhr 11:46 · Asr 14:36 · Maghrib 16:55 · Isha 18:17
     *
     * وشمس اليوم من تقويم فلكي منشور (مستقل عن أي كود مواقيت):
     *   https://www.timeanddate.com/sun/egypt/cairo?month=12&year=2026
     * سطر ٥ ديسمبر: شروق 6:36 am · غروب 4:54 pm · طول النهار 10:18:28 · الزوال 11:45 am
     */
    private val external = mapOf(
        "fajr" to 5 * 60 + 4, "shurouq" to 6 * 60 + 36, "dhuhr" to 11 * 60 + 46,
        "asr" to 14 * 60 + 36, "maghrib" to 16 * 60 + 55, "isha" to 18 * 60 + 17,
    )
    private val externalSun = Triple(6 * 60 + 36, 16 * 60 + 54, 11 * 60 + 45) // شروق · غروب · زوال

    @Test fun cairoDay() {
        val saved = TimeZone.getDefault()
        val cairo = TimeZone.getTimeZone("Africa/Cairo")
        TimeZone.setDefault(cairo)
        try {
            val cal = Calendar.getInstance(cairo).apply {
                clear(); set(year, Calendar.DECEMBER, day, 0, 0, 0); set(Calendar.MILLISECOND, 0)
            }
            val s = PrayerSettings.DEFAULT
            assertEquals("إحداثيات الافتراضي مش القاهرة", 30.0444, s.lat, 0.0001)
            assertEquals("خط طول الافتراضي مش القاهرة", 31.2357, s.lng, 0.0001)
            assertEquals("طريقة الحساب الافتراضية", "egypt", s.method)

            val m = PrayerAlarms.displayFor(cal.timeInMillis, s)
            val ref = reference()
            val f = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = cairo }

            // ١) كل وقت في مخرَج التطبيق مطابق للمعادلة في حدود دقيقتين
            for ((k, refH) in ref) {
                val ms = m[k]
                assertTrue("مفيش وقت اسمه $k في مخرَج التطبيق: ${m.keys}", ms != null)
                val appMin = minutesOf(ms!!, cairo)
                val refMin = (refH * 60).roundToInt()
                println("CAIRO_2026-12-05 $k=${f.format(Date(ms))} ref=${hm(refMin)}")
                assertTrue("$k: التطبيق ${hm(appMin)} والمعادلة ${hm(refMin)} — فرق ${abs(appMin - refMin)} دقيقة",
                    within(appMin, refMin, tol))
            }

            // ٢) كاناري: المسند نفسه بيرفض فرق ساعة وفرق ٧ دقايق
            val dhuhrApp = minutesOf(m.getValue("dhuhr"), cairo)
            val dhuhrRef = (ref.getValue("dhuhr") * 60).roundToInt()
            assertTrue("كاناري: المسند بيرفض القيمة الصح", within(dhuhrApp, dhuhrRef, tol))
            assertFalse("كاناري: المسند قبل إزاحة ساعة كاملة (عيب التوقيت الصيفي)", within(dhuhrApp, dhuhrRef + 60, tol))
            assertFalse("كاناري: المسند قبل فرق ٧ دقايق", within(dhuhrApp, dhuhrRef + 7, tol))

            // ٣) فحوصات فيزيائية مستقلة عن الخوارزمية
            fun min(k: String) = minutesOf(m.getValue(k), cairo)
            assertTrue("ترتيب اليوم مقلوب: fajr=${min("fajr")} shurouq=${min("shurouq")} dhuhr=${min("dhuhr")} asr=${min("asr")} maghrib=${min("maghrib")} isha=${min("isha")}",
                min("fajr") < min("shurouq") && min("shurouq") < min("dhuhr") && min("dhuhr") < min("asr") &&
                    min("asr") < min("maghrib") && min("maghrib") < min("isha"))
            val dayLen = min("maghrib") - min("shurouq")
            assertTrue("طول النهار في القاهرة ٥ ديسمبر = $dayLen دقيقة، المتوقع ١٠–١٠.٥ ساعة", dayLen in 600..630)
            val asrGap = min("asr") - min("dhuhr")
            assertTrue("العصر بعد الظهر بـ$asrGap دقيقة، المتوقع ٢.٥–٣.٥ ساعة", asrGap in 150..210)
            val ishaGap = min("isha") - min("maghrib")
            assertTrue("العشاء بعد المغرب بـ$ishaGap دقيقة، المتوقع ١–٢ ساعة", ishaGap in 60..120)
            assertTrue("الشروق ${hm(min("shurouq"))} بره نطاق ديسمبر في القاهرة", min("shurouq") in 6 * 60 + 15..6 * 60 + 55)
            assertTrue("المغرب ${hm(min("maghrib"))} بره نطاق ديسمبر في القاهرة", min("maghrib") in 16 * 60 + 40..17 * 60 + 10)

            // ٤) المرجع الخارجي: كل وقت من التطبيق مطابق للمنشور بره الكود في حدود دقيقتين
            for ((k, extMin) in external) {
                val appMin = minutesOf(m.getValue(k), cairo)
                assertTrue("$k: التطبيق ${hm(appMin)} والمرجع الخارجي ${hm(extMin)} — فرق ${abs(appMin - extMin)} دقيقة",
                    within(appMin, extMin, tol))
            }
            // ٥) شمس اليوم من التقويم الفلكي: شروق، غروب، زوال (قبل دقيقة الاحتياط)
            val sunExt = externalSun
            assertTrue("الشروق ${hm(min("shurouq"))} مقابل المنشور ${hm(sunExt.first)}", within(min("shurouq"), sunExt.first, tol))
            assertTrue("المغرب ${hm(min("maghrib"))} مقابل المنشور ${hm(sunExt.second)}", within(min("maghrib"), sunExt.second, tol))
            val noonBase = (ref.getValue("dhuhr") * 60).roundToInt() - 1 // نشيل دقيقة الاحتياط
            assertTrue("الزوال ${hm(noonBase)} مقابل المنشور ${hm(sunExt.third)}", within(noonBase, sunExt.third, tol))

            // ٦) فحص المرجع نفسه: ميل الشمس يوم ٥ ديسمبر بين −٢٣ و−٢١.٥ درجة
            val decl = sun(julian(year, month, day)).first
            assertTrue("ميل الشمس المحسوب $decl — المعادلة نفسها غلط", decl in -23.0..-21.5)

            // ٧) مين يضمن إن المعادلة نفسها صح؟ المقارنة بالمنشور بره الكود
            for ((k, extMin) in external) {
                val refMin = (ref.getValue(k) * 60).roundToInt()
                assertTrue("المعادلة جوه التست ${hm(refMin)} والمنشور بره ${hm(extMin)} لـ$k — فرق ${abs(refMin - extMin)} دقيقة",
                    within(refMin, extMin, tol))
            }
            // ٨) كاناري: لو الجدول الخارجي اتزحزح ساعة، المقارنة لازم تفشل
            assertFalse("كاناري: المقارنة قبلت جدول خارجي مزحزح ساعة",
                external.all { (k, v) -> within(minutesOf(m.getValue(k), cairo), v + 60, tol) })
        } finally {
            TimeZone.setDefault(saved)
        }
    }
}
