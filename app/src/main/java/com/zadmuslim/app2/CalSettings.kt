/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context

/**
 * إعدادات التقويم اليدوية — تصحيح يوم الهجري وتصحيح يوم الميلادي، منفصلين.
 *
 * الهجري: إزاحة من −٢ لـ+٢ يوم عن جدول أم القرى.
 * الافتراضية **صفر**، وده مقيس مش مفترض: الجدول جوه `assets/hijri.js` بيطابق إعلان دار الإفتاء المصرية
 * عند المراسي (١٦ يونيو ٢٠٢٦ = ١ محرم ١٤٤٨، ٢٠ مارس ٢٠٢٦ = ١ شوال ١٤٤٧، ٣١ مارس ٢٠٢٥ = ١ شوال ١٤٤٦).
 * الاستثناء الوحيد المقيس: شوال ١٤٤٦ بيطلع ١ أبريل في الجدول مقابل ٣١ مارس في الإعلان (يوم واحد)،
 * وعشان كده الإزاحة اليدوية موجودة. التقويم للعرض فقط؛ العطلات الرسمية بتيجى من جدول معلن، مش من هنا.
 *
 * الميلادي (أمر محمد ٤ ديسمبر ٢٠٢٦، ١٠:٣٧ م): «لو شهر جه ناقص أو شهر جه زايد في الأشهر الميلادية».
 * نفس المدى (−٢..+٢) ومفتاح تخزين مستقل `calg`، عشان تصحيح الميلادي ما يحرّكش الهجري والعكس.
 *
 * الاتنين في [CryptoStore] زي باقي حالة التطبيق، والقراءة متسامحة: قيمة تالفة أو بره المدى ترجع للصفر.
 */
object CalSettings {
    @Volatile private var current: Int = Calendars.HijriOffset.DEFAULT
    @Volatile private var greg: Int = Calendars.GregorianOffset.DEFAULT
    @Volatile private var loaded = false

    fun get(context: Context? = null): Int {
        if (!loaded && context != null) load(context)
        return current
    }

    fun getGregorian(context: Context? = null): Int {
        if (!loaded && context != null) load(context)
        return greg
    }

    fun load(context: Context) {
        if (loaded) return
        val raw = Guard.safe<String?>("cal-read", null) { CryptoStore.read("cal")?.let { String(it) } }
        current = raw?.trim()?.toIntOrNull()?.let { Calendars.HijriOffset.clamp(it) } ?: Calendars.HijriOffset.DEFAULT
        val rawG = Guard.safe<String?>("calg-read", null) { CryptoStore.read("calg")?.let { String(it) } }
        greg = rawG?.trim()?.toIntOrNull()?.let { Calendars.GregorianOffset.clamp(it) } ?: Calendars.GregorianOffset.DEFAULT
        loaded = true
    }

    fun save(context: Context, v: Int) {
        current = Calendars.HijriOffset.clamp(v); loaded = true
        CryptoStore.writeAsync("cal", current.toString().toByteArray())
    }

    /** تصحيح اليوم الميلادي — مفتاح مستقل، فمش بيلمس `cal`. */
    fun saveGregorian(context: Context, v: Int) {
        greg = Calendars.GregorianOffset.clamp(v); loaded = true
        CryptoStore.writeAsync("calg", greg.toString().toByteArray())
    }

    /** للاختبارات: يرجع الحالة إلى «لم تُقرأ بعد». */
    fun forget() { current = Calendars.HijriOffset.DEFAULT; greg = Calendars.GregorianOffset.DEFAULT; loaded = false }
}
