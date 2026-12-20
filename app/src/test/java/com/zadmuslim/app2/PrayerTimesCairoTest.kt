/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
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
 * حساب التطبيق نفسه، القاهرة، ٢٠٢٦-١٢-٠٥.
 *
 * 2026-12-11: كان التست ده **بيطبع بس ومفيهوش ولا تأكيد** — يعني كان بيعدّي أخضر ولو الحساب
 * رجّع أرقام فاسدة تمامًا. ده أخطر نوع: «مش مقيس» بيتعدّى «سليم». الأرقام المطبوعة محفوظة
 * عشان تتناقض مع مرجع مسمّى، لكن دلوقتي فيه تأكيدات حقيقية بتفشل لو الحساب باظ:
 *  · الصلوات الخمس كلها موجودة والشروق كمان.
 *  · الترتيب الفلكي صحيح (الفجر < الشروق < الظهر < العصر < المغرب < العشاء).
 *  · كل وقت داخل نافذة معقولة للقاهرة في ديسمبر (مش ±ساعات).
 */
class PrayerTimesCairoTest {

    /** نافذة معقولة للقاهرة في ديسمبر، بالدقائق من منتصف الليل. واسعة عن قصد: بتمسك الفساد مش الفروق الدقيقة. */
    private val window = mapOf(
        "fajr" to (4 * 60 + 30)..(6 * 60),      // ٠٤:٣٠–٠٦:٠٠
        "shurouq" to (6 * 60)..(7 * 60 + 30),   // ٠٦:٠٠–٠٧:٣٠ — المفتاح في التطبيق «shurouq» مش «sunrise»
        "dhuhr" to (11 * 60 + 30)..(12 * 60 + 30), // ١١:٣٠–١٢:٣٠
        "asr" to (14 * 60)..(15 * 60 + 30),     // ١٤:٠٠–١٥:٣٠
        "maghrib" to (16 * 60 + 45)..(17 * 60 + 30), // ١٦:٤٥–١٧:٣٠
        "isha" to (18 * 60)..(19 * 60 + 30),    // ١٨:٠٠–١٩:٣٠
    )


    // ================================================================================================
    // المعادلة والمرجع الخارجي (2026-12-11): النوافذ والترتيب فوق بيمسكوا الفساد، لكنهم مش بيثبتوا إن
    // الرقم نفسه صح — ١٠:٥٩ داخل نافذة الظهر وهو غلط. اللي تحت بيقارن بمصدر بره الكود.
    //
    // المرجع المكتوب: خوارزمية PrayTimes (Hamid Zarrabi-Zadeh، praytimes.org) + معادلات الشمس من
    // Astronomical Algorithms (Meeus) الفصل ٢٥:
    //   d = JD − 2451545.0 · g = 357.529 + 0.98560028·d · q = 280.459 + 0.98564736·d
    //   L = q + 1.915·sin g + 0.020·sin 2g · e = 23.439 − 0.00000036·d
    //   decl = asin(sin e · sin L) · eqt = q/15 − atan2(cos e·sin L, cos L)/15
    // ومعاملات الهيئة المصرية: فجر ١٩.٥° · عشاء ١٧.٥° · العصر ظل = ١ (نفس PrayerCalc.METHODS["egypt"]).
    //
    // مرجع خارجي ١ (خدمة مواقيت مستقلة، الطريقة ٥ = الهيئة المصرية، إحداثيات القاهرة، 2026-12-05):
    //   https://api.aladhan.com/v1/timings/05-12-2026?latitude=30.0444&longitude=31.2357&method=5
    //   الرد: Fajr 05:04 · Sunrise 06:36 · Dhuhr 11:46 · Asr 14:36 · Maghrib 16:55 · Isha 18:17
    // مرجع خارجي ٢ (تقويم فلكي منشور، مستقل عن أي كود مواقيت):
    //   https://www.timeanddate.com/sun/egypt/cairo?month=12&year=2026
    //   سطر ٥ ديسمبر: شروق 6:36 am · غروب 4:54 pm · طول النهار 10:18:28 · الزوال 11:45 am
    // ================================================================================================

    private val lat = 30.0444
    private val lng = 31.2357
    private val tz = 2.0
    private val tol = 2
    private val fajrAngle = 19.5
    private val ishaAngle = 17.5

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

    /** المواقيت محسوبة من المعادلة، بالساعات المحلية. */
    private fun reference(): Map<String, Double> {
        val riseSet = 0.833
        val jd = julian(2026, 12, 5) - lng / (15 * 24)
        fun midDay(t: Double) = fixHour(12 - sun(jd + t).second)
        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val decl = sun(jd + t).first
            val v = acosd((-sn(angle) - sn(decl) * sn(lat)) / (cs(decl) * cs(lat))) / 15
            return midDay(t) + (if (ccw) -v else v)
        }
        fun asrTime(t: Double): Double {
            val decl = sun(jd + t).first
            return angleTime(-acotd(1.0 + tn(abs(lat - decl))), t, false)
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
        tm[2] += 1.0 / 60 // دقيقة الاحتياط المكتوبة في PrayerCalc
        val keys = listOf("fajr", "shurouq", "dhuhr", "asr", "maghrib", "isha")
        return keys.withIndex().associate { (i, k) -> k to fixHour(tm[i] + tz - lng / 15) }
    }

    private val external = mapOf(
        "fajr" to 5 * 60 + 4, "shurouq" to 6 * 60 + 36, "dhuhr" to 11 * 60 + 46,
        "asr" to 14 * 60 + 36, "maghrib" to 16 * 60 + 55, "isha" to 18 * 60 + 17,
    )
    private val externalSun = Triple(6 * 60 + 36, 16 * 60 + 54, 11 * 60 + 45) // شروق · غروب · زوال

    private fun within(appMin: Int, refMin: Int, tolMin: Int) = abs(appMin - refMin) <= tolMin
    private fun hm(min: Int) = "%d:%02d".format(min / 60, min % 60)

    @Test
    fun cairoDay() {
        val saved = TimeZone.getDefault()
        val cairo = TimeZone.getTimeZone("Africa/Cairo")
        TimeZone.setDefault(cairo)
        try {
            val cal = Calendar.getInstance(cairo).apply {
                clear(); set(2026, Calendar.DECEMBER, 5, 0, 0, 0); set(Calendar.MILLISECOND, 0)
            }
            val s = PrayerSettings.DEFAULT
            val m = PrayerAlarms.displayFor(cal.timeInMillis, s)
            val f = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = cairo }
            println("CAIRO_DEFAULTS lat=${s.lat} lng=${s.lng} method=${s.method} keys=${m.keys}")
            for (k in m.keys) println("CAIRO_2026-12-05 $k=${f.format(Date(m.getValue(k)))}")

            // ١) كل الأوقات موجودة — مفتاح ناقص = شاشة فاضية للمستخدم.
            for (k in window.keys) {
                assertTrue("الوقت «$k» مش موجود في الحساب: ${m.keys}", m[k] != null)
            }

            // ٢) دقائق من منتصف الليل بتوقيت القاهرة.
            fun mins(k: String): Int {
                val c2 = Calendar.getInstance(cairo).apply { timeInMillis = m.getValue(k) }
                return c2.get(Calendar.HOUR_OF_DAY) * 60 + c2.get(Calendar.MINUTE)
            }

            // ٣) كل وقت داخل نافذته — الرقم الفاسد بيتقفل هنا.
            for ((k, r) in window) {
                val v = mins(k)
                assertTrue("«$k» = $v دقيقة بره النافذة ${r.first}..${r.last} (القاهرة ديسمبر)", v in r)
            }

            // ٤) الترتيب الفلكي — لو اتعكس، المستخدم بيصحى على وقت غلط.
            val order = listOf("fajr", "shurouq", "dhuhr", "asr", "maghrib", "isha").map { it to mins(it) }
            for (i in 1 until order.size) {
                assertTrue(
                    "الترتيب مقلوب: ${order[i - 1].first}=${order[i - 1].second} لازم قبل ${order[i].first}=${order[i].second}",
                    order[i - 1].second < order[i].second,
                )
            }

            // ٥) ثبات: نفس اليوم مرتين = نفس النتيجة (مفيش عشوائية ولا اعتماد على الساعة الحالية).
            val again = PrayerAlarms.displayFor(cal.timeInMillis, s)
            for (k in window.keys) assertEquals("«$k» مش ثابت بين نداءين", m.getValue(k), again.getValue(k))

            // ٦) المرجع الخارجي: كل وقت من التطبيق مطابق للمنشور بره الكود في حدود دقيقتين
            for ((k, extMin) in external) {
                val appMin = mins(k)
                assertTrue("$k: التطبيق ${hm(appMin)} والمنشور بره الكود ${hm(extMin)} — فرق ${abs(appMin - extMin)} دقيقة",
                    within(appMin, extMin, tol))
            }
            // ٧) شمس اليوم من التقويم الفلكي: شروق، غروب، وزوال (الزوال قبل دقيقة الاحتياط)
            assertTrue("الشروق ${hm(mins("shurouq"))} مقابل المنشور ${hm(externalSun.first)}",
                within(mins("shurouq"), externalSun.first, tol))
            assertTrue("المغرب ${hm(mins("maghrib"))} مقابل المنشور ${hm(externalSun.second)}",
                within(mins("maghrib"), externalSun.second, tol))

            // ٨) المعادلة اللي جوه التست: مين يضمن إنها صح؟ المقارنة بالمنشور بره الكود.
            val ref = reference()
            val noonBase = (ref.getValue("dhuhr") * 60).roundToInt() - 1
            assertTrue("الزوال ${hm(noonBase)} مقابل المنشور ${hm(externalSun.third)}", within(noonBase, externalSun.third, tol))
            for ((k, extMin) in external) {
                val refMin = (ref.getValue(k) * 60).roundToInt()
                assertTrue("المعادلة ${hm(refMin)} والمنشور ${hm(extMin)} لـ$k — فرق ${abs(refMin - extMin)} دقيقة",
                    within(refMin, extMin, tol))
                // ٩) التطبيق مطابق للمعادلة كمان (مش للمنشور بس)
                assertTrue("$k: التطبيق ${hm(mins(k))} والمعادلة ${hm(refMin)}", within(mins(k), refMin, tol))
            }
            // ١٠) فحص المعادلة نفسها: ميل الشمس ٥ ديسمبر بين −٢٣ و−٢١.٥ درجة
            val decl = sun(julian(2026, 12, 5)).first
            assertTrue("ميل الشمس المحسوب $decl — المعادلة نفسها غلط", decl in -23.0..-21.5)
            // ١١) كاناري: لو المنشور اتزحزح ساعة، المقارنة لازم تفشل
            assertFalse("كاناري: المقارنة قبلت جدول خارجي مزحزح ساعة",
                external.all { (k, v) -> within(mins(k), v + 60, tol) })
            assertFalse("كاناري: المقارنة قبلت فرق ٧ دقايق", within(mins("dhuhr"), external.getValue("dhuhr") + 7, tol))
        } finally {
            TimeZone.setDefault(saved)
        }
    }
}
