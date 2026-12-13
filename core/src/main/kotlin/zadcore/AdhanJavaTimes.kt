/* © زاد المسلم · 2026 */
package zadcore

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import java.time.Instant
import java.time.ZoneOffset

/**
 * محرّك مواقيت ثانٍ مستقل: adhan-java 1.2.1 (MIT) — بنفس عقد [PrayerCalc.computeTimes] بالحرف
 * (ساعات محلية 0..24، ونفس method/asr/adj)، عشان يتقاس جنبه أو يحلّ محلّه بلا تغيير في أي نداء.
 *
 * ليه موجود: [PrayerCalc] بورت لـPrayTimes. الاتنين رياضة فلكية مستقلة، فاتفاقهم على نفس المدينة
 * دليل إن النموذج الشمسي سليم، واختلافهم بيكشف عيب في واحد منهم. القياس المسجّل (2026-12-13):
 * ٧٧ مدينة مصرية × ٦ صلوات = ٤٦٢ صف، أقصى فرق بين المحركين ١٫٤٩ دقيقة، صفر صف فوق دقيقتين
 * (`AdhanJavaParityTest` + `tools/gate/gate_adhan_java.py`).
 *
 * اللي مش موجود في adhan-java: ارتفاع الموقع (elev) والزوايا المخصّصة، والمكتبة بتقرّب كل وقت
 * للدقيقة الكاملة. عشان كده [computeTimes] بترجّع `null` لو الطريقة مش من الخمس المعروفة،
 * والمتصل يرجع لـ[PrayerCalc] — مفيش قيمة بديلة مخترعة ولا تخمين.
 */
object AdhanJavaTimes {

    /** الخمس طرق اللي [PrayerCalc.METHODS] بيعرفها، بنفس الاسم. أي اسم تاني = null (مش مدعوم). */
    private fun method(name: String): CalculationMethod? = when (name) {
        "egypt" -> CalculationMethod.EGYPTIAN
        "mwl" -> CalculationMethod.MUSLIM_WORLD_LEAGUE
        "makkah" -> CalculationMethod.UMM_AL_QURA
        "isna" -> CalculationMethod.NORTH_AMERICA
        "karachi" -> CalculationMethod.KARACHI
        else -> null
    }

    fun supports(method: String): Boolean = method(method) != null

    private fun fixHour(h: Double): Double { val r = h % 24; return if (r < 0) r + 24 else r }

    /** ساعة محلية كسرية من لحظة UTC، بنفس إزاحة اليوم اللي [PrayerCalc] بياخدها (مش منطقة زمنية). */
    private fun hoursAt(d: java.util.Date, tz: Double): Double {
        val z = Instant.ofEpochMilli(d.time).atZone(ZoneOffset.ofTotalSeconds((tz * 3600).toInt()))
        return fixHour(z.hour + z.minute / 60.0 + z.second / 3600.0)
    }

    fun computeTimes(year: Int, month1: Int, day: Int, lat: Double, lng: Double, tz: Double,
                     method: String = "egypt", asr: String = "standard",
                     adj: Map<String, Double> = emptyMap()): Map<String, Double>? {
        val m = method(method) ?: return null
        val params = m.getParameters()
        if (asr == "hanafi") params.madhab = Madhab.HANAFI
        val pt = PrayerTimes(Coordinates(lat, lng), DateComponents(year, month1, day), params)
        fun a(k: String): Double { val v = adj[k] ?: return 0.0; return if (!v.isFinite() || Math.abs(v) > 120) 0.0 else v }
        val out = LinkedHashMap<String, Double>()
        out["fajr"] = fixHour(hoursAt(pt.fajr, tz) + a("fajr") / 60)
        out["shurouq"] = fixHour(hoursAt(pt.sunrise, tz) + a("shurouq") / 60)
        out["dhuhr"] = fixHour(hoursAt(pt.dhuhr, tz) + a("dhuhr") / 60)
        out["asr"] = fixHour(hoursAt(pt.asr, tz) + a("asr") / 60)
        out["maghrib"] = fixHour(hoursAt(pt.maghrib, tz) + a("maghrib") / 60)
        out["isha"] = fixHour(hoursAt(pt.isha, tz) + a("isha") / 60)
        out["imsak"] = fixHour((out["fajr"] ?: 0.0) - 10.0 / 60 + a("imsak") / 60)
        return out
    }
}
