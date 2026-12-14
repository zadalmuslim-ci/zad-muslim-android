/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * الساعة اليدوية — أمر محمد ٤ ديسمبر ٢٠٢٦ (١٠:٣٦ م، فويس نوت):
 * «واحط في الاعدادات طبعا التقويم الصيفي والتقويم الشتوي وان المستخدم يقدر يزود ساعة او يقلل ساعة
 *  لو حصل اي اختلافات في الساعة ... عشان في دول بتقدم وفي دول بترجع الساعة».
 *
 * الفارق **دقايق** محفوظ (مش ساعة كاملة بس): الساعة الكاملة حالة واحدة منه، وأي فرق أقل منها
 * (نص ساعة في بلد اتغيّر توقيتها) ليه نفس المكان. المدى [MIN]..[MAX] دقيقة، والافتراضي صفر.
 *
 * **مش تعديل لساعة النظام**: `System.currentTimeMillis` ما بتتلمسش. التطبيق بس هو اللي بيقرا
 * «الآن» من هنا، فساعة الجهاز عند المستخدم وباقي التطبيقات ما بتتأثرش.
 *
 * اللي بيتأثر (كله بيقرا من الدالة دي، مفيش نسخة تانية من «الآن» في الشجرة):
 *  · ساعة التطبيق المعروضة، والتاريخ الميلادي والهجري المعروضين.
 *  · المواقيت: [PrayerAlarms.displayFor] بتزحزح لحظة العرض والتسليح بنفس الفارق، فالصلاة اللي
 *    الشاشة بتقول ٦:٠٠ هي نفسها اللي المنبّه بيضرب عليها. الحساب الفلكى نفسه ما بيتغيّرش.
 *
 * الحفظ: [CryptoStore] (AES-256-GCM) تحت الاسم `clock`، زي باقي حالة التطبيق.
 * القراءة متسامحة: قيمة تالفة أو بره المدى بترجع للصفر وتتسجّل، والشاشة ما بتقعش.
 */
object AppClock {
    /** أوسع فارق مسموح، بالدقايق (٣ ساعات قدّام أو ورا). */
    const val MIN = -180
    const val MAX = 180
    const val DEFAULT = 0

    fun clamp(v: Int): Int = v.coerceIn(MIN, MAX)

    @Volatile private var current: Int = DEFAULT
    @Volatile private var loaded = false

    /** الفارق المحفوظ بالدقايق. بيتقرا من المخزن مرة واحدة، وبعدها من الذاكرة. */
    fun get(context: Context? = null): Int {
        if (!loaded && context != null) load(context)
        return current
    }

    fun load(context: Context) {
        if (loaded) return
        val raw = Guard.safe<String?>("clock-read", null) { CryptoStore.read("clock")?.let { String(it) } }
        current = raw?.trim()?.toIntOrNull()?.let { clamp(it) } ?: DEFAULT
        loaded = true
    }

    /** كتابة مشفّرة على خيط المخزن (مش على خيط الواجهة) — زي باقي الإعدادات الصغيرة. */
    fun save(context: Context, v: Int): Boolean {
        // 2026-12-13: النتيجة بترجع للمستدعي. `writeAsync` كانت بتقول «اتحفظ» وهي لسه ما عرفتش،
        // والقيمة في الذاكرة كانت بتتحدث قبل الكتابة — يعني الشاشة بتعرض نجاح مش مضمون.
        val next = clamp(v)
        if (!CryptoStore.writeWait("clock", next.toString().toByteArray())) { WriteFaults.fail("app-clock"); return false }
        current = next; loaded = true
        return true
    }

    /** للاختبارات: يرجع الحالة إلى «لم تُقرأ بعد». */
    fun forget() { current = DEFAULT; loaded = false }

    /** أي لحظة بعد إزاحتها بالفارق. دالة نقية — بتتقاس بتست JVM عادي. */
    fun shifted(millis: Long, minutes: Int): Long = millis + minutes * 60_000L

    /** «الآن» في التطبيق: ساعة الجهاز + الفارق المحفوظ. */
    fun nowMillis(context: Context? = null): Long = shifted(System.currentTimeMillis(), get(context))

    /** تاريخ اليوم في إطار ساعة التطبيق (بعد الفارق، قبل أي تصحيح شهر). */
    fun today(context: Context? = null): LocalDate =
        Instant.ofEpochMilli(nowMillis(context)).atZone(ZoneId.systemDefault()).toLocalDate()

    /** التاريخ الميلادي المعروض: تاريخ اليوم + تصحيح اليوم الميلادي المحفوظ (±[Calendars.GregorianOffset.MAX]). */
    fun gregorianToday(context: Context? = null): LocalDate =
        today(context).plusDays(CalSettings.getGregorian(context).toLong())

    /** التاريخ الهجري المعروض: تاريخ اليوم + تصحيح اليوم الهجري المحفوظ (±[Calendars.HijriOffset.MAX]). */
    fun hijriToday(context: Context? = null): LocalDate =
        today(context).plusDays(CalSettings.get(context).toLong())

    /** «١٤:٠٥» — نفس صيغة باقي الشاشات. */
    fun clockLabel(millis: Long): String {
        val t = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        return "%02d:%02d".format(t.hour, t.minute)
    }

    /** نص الفارق كما يُعرض: «مفيش تعديل يدوي» أو «+١ ساعة» أو «−٣٠ دقيقة» أو «+١ ساعة و١٥ دقيقة». */
    fun label(minutes: Int): String {
        if (minutes == 0) return "مفيش تعديل يدوي"
        val a = kotlin.math.abs(minutes)
        val h = a / 60
        val m = a % 60
        val body = when {
            h == 0 -> ar(m) + " دقيقة"
            m == 0 -> ar(h) + " ساعة"
            else -> ar(h) + " ساعة و" + ar(m) + " دقيقة"
        }
        return (if (minutes > 0) "+" else "−") + body
    }

    /** نص تصحيح اليوم (هجري أو ميلادي): «مفيش تصحيح» أو «+١ يوم» أو «−٢ يوم». */
    fun dayLabel(days: Int): String {
        if (days == 0) return "مفيش تصحيح"
        return (if (days > 0) "+" else "−") + ar(kotlin.math.abs(days)) + " يوم"
    }

    private val GREG = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    /** التاريخ الهجري المعروض بنفس تصحيح المستخدم (CalSettings.get، −٢..+٢)، وبأرقام عربية. */
    fun hijriLabel(date: LocalDate): String = Guard.safe("appclock-hlabel", "") {
        ar(Calendars.hijriLabel(Assets.hijri, date, CalSettings.get(App.ctx)))
    }

    /** «١١ ديسمبر ٢٠٢٦م» — ميلادي بأرقام عربية. */
    fun dayLabel(date: LocalDate): String =
        ar(date.dayOfMonth) + " " + GREG[date.monthValue - 1] + " " + ar(date.year) + "م"

    /** سطر التاريخ كامل: ميلادي · هجري (لو الجدول متاح). */
    fun fullLabel(date: LocalDate): String {
        val h = hijriLabel(date)
        return if (h.isEmpty()) dayLabel(date) else dayLabel(date) + " · " + h
    }
}
