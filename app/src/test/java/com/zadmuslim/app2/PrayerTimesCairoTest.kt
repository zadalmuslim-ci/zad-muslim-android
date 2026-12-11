/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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
        } finally {
            TimeZone.setDefault(saved)
        }
    }
}
