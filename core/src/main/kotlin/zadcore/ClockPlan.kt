/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.time.Instant
import java.time.ZoneId

/**
 * تخطيط المؤقّت والمنبّه العام — حساب خالص بلا أندرويد، عشان يتقاس في `:core` ويستخدمه التسليح في التطبيق.
 *
 * المؤقّت: مدة بالثواني من «دلوقتي» (١ ثانية → ٢٤ ساعة).
 * المنبّه: ساعة:دقيقة محلية، النهاردة لو لسه مجاش وإلا بكرة. التحويل بيتعمل بالمنطقة الزمنية المارّة،
 * فالتوقيت الصيفي بيتحسب من `java.time` نفسه مش من فرق ثابت.
 */
object ClockPlan {
    const val MAX_TIMER_SECONDS = 24 * 60 * 60

    /** نتيجة تخطيط: [fireAt] لحظة الإطلاق (epoch millis)، و[why] سبب الرفض (فاضي = مقبول). */
    class Plan(val fireAt: Long, val why: String) {
        val ok: Boolean get() = why.isEmpty()
    }

    fun timer(nowMillis: Long, seconds: Int): Plan = when {
        seconds <= 0 -> Plan(0L, "المدة لازم تكون أكبر من صفر")
        seconds > MAX_TIMER_SECONDS -> Plan(0L, "أقصى مدة ٢٤ ساعة")
        else -> Plan(nowMillis + seconds * 1000L, "")
    }

    fun alarm(nowMillis: Long, hour: Int, minute: Int, zone: ZoneId = ZoneId.systemDefault()): Plan {
        if (hour !in 0..23 || minute !in 0..59) return Plan(0L, "وقت غير صالح")
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        var target = now.toLocalDate().atTime(hour, minute).atZone(zone)
        if (!target.toInstant().isAfter(now.toInstant())) target = target.plusDays(1)
        return Plan(target.toInstant().toEpochMilli(), "")
    }

    /** الباقي بالمللي — مابيرجعش سالب. */
    fun remaining(nowMillis: Long, fireAt: Long): Long = if (fireAt <= nowMillis) 0L else fireAt - nowMillis

    /** «٠١:٠٢:٠٣» — ساعات:دقايق:ثواني. */
    fun countdown(ms: Long): String {
        val total = if (ms <= 0L) 0L else ms / 1000L
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return String.format(java.util.Locale.US, "%02d:%02d:%02d", h, m, s)
    }
}
