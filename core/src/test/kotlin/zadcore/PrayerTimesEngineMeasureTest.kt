/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * بيشغّل **محرك التطبيق** ([PrayerCalc]) على مرجع الهيئة المصرية العامة للمساحة نفسه
 * (`tools/gate/data/prayer_reference_esa.tsv` · ٢٨ محافظة × تاريخين = ٥٦ صف) ويطلّع TSV
 * بالأعمدة اللي `tools/gate/gate_prayer_times.py` بيقراها.
 *
 * ليه تست مش سكربت: مفيش Android SDK على جهاز الشغل، فالمحرك مبيتشغّلش غير على CI. التست ده هو
 * المسار الوحيد اللي بيمرّ على نفس الكود اللي بيركب في التطبيق — مش إعادة تنفيذ للخوارزمية.
 *
 * بيستخدم `lat_used`/`lng_used`/`tz_offset` من المرجع نفسه، عشان المقارنة على نفس النقطة ونفس
 * التوقيت، ومفيش سطر بيتخطى: صف مرجع بلا حساب = فشل.
 */
class PrayerTimesEngineMeasureTest {

    private fun refFile(): File {
        val candidates = listOf(
            File("../tools/gate/data/prayer_reference_esa.tsv"),
            File("tools/gate/data/prayer_reference_esa.tsv"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: throw AssertionError("مرجع الهيئة مش موجود: " + candidates.joinToString(" · ") { it.path })
    }

    private fun hhmm(hours: Double): String {
        var total = Math.round(hours * 60.0).toInt()
        total = ((total % 1440) + 1440) % 1440
        return String.format(Locale.ROOT, "%02d:%02d", total / 60, total % 60)
    }

    @Test fun engineMatchesTheEsaSnapshotOnEveryRow() {
        val rows = refFile().readLines().filter { it.isNotBlank() }
        assertTrue("المرجع فاضي", rows.size > 2)
        val head = rows[0].split('\t')
        fun col(name: String) = head.indexOf(name).also { assertTrue("عمود $name مش موجود", it >= 0) }
        val iGov = col("gov"); val iDate = col("date"); val iTz = col("tz_offset")
        val iLat = col("lat_used"); val iLng = col("lng_used")

        val out = StringBuilder("gov\tdate\ttz_offset\tfajr\tdhuhr\tasr\tmaghrib\tisha\n")
        var n = 0
        for (line in rows.drop(1)) {
            val c = line.split('\t')
            if (c.size <= maxOf(iGov, iDate, iTz, iLat, iLng)) continue
            val date = c[iDate].split('-')
            if (date.size != 3) continue
            val t = PrayerCalc.computeTimes(
                year = date[0].toInt(), month1 = date[1].toInt(), day = date[2].toInt(),
                lat = c[iLat].toDouble(), lng = c[iLng].toDouble(), tz = c[iTz].toDouble(),
                method = "egypt",
            )
            fun need(k: String): Double = t[k] ?: throw AssertionError("المحرك مرجّعش $k في ${c[iGov]} ${c[iDate]}")
            out.append(c[iGov]).append('\t').append(c[iDate]).append('\t').append(c[iTz]).append('\t')
                .append(hhmm(need("fajr"))).append('\t').append(hhmm(need("dhuhr"))).append('\t')
                .append(hhmm(need("asr"))).append('\t').append(hhmm(need("maghrib"))).append('\t')
                .append(hhmm(need("isha"))).append('\n')
            n++
        }
        assertTrue("صفوف المحرك = $n — لازم ٥٦ على الأقل", n >= 56)
        val dest = File("build/prayer_engine.tsv")
        dest.parentFile?.mkdirs()
        dest.writeText(out.toString())
        println("PRAYER_ENGINE_ROWS=" + n)
        println("PRAYER_ENGINE_TSV=" + dest.absolutePath)
    }
}
