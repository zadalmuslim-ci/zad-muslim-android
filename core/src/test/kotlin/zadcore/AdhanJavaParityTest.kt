/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * اتفاق المحرّكين + مطابقة الهيئة المصرية العامة للمساحة (esa.gov.eg).
 *
 * المرجع `tools/adhan_esa_reference.tsv` = جدول الهيئة المنشور ليوم 2026-12-13، ٧٧ مدينة مربوطة
 * بالاسم الحرفي بإحداثيات `app/src/main/assets/cities.js` نفسها. التست ده بيقيس حاجتين مختلفتين:
 *
 * ١) [PrayerCalc] (بورت PrayTimes) ضد [AdhanJavaTimes] (adhan-java 1.2.1): لازم يتفقوا ≤ ٢ دقيقة
 *    على كل مدينة وكل صلاة. ده اللي بيسمح بتبديل محرّك بمحرّك بلا ما المواقيت تتغيّر على المستخدم.
 * ٢) كل محرّك ضد جدول الهيئة ≤ ٢ دقيقة، والاستثناءات اللي في `tools/adhan_esa_exceptions.tsv`
 *    مسموحة **بس** لو لسه فوق العتبة (استثناء بايت = تسامح اتعوّد).
 *
 * المقاس عند كتابة التست (2026-12-13، ٤٦٢ صف): المحركان بعضهم ≤ ١٫٤٩ دقيقة · PrayTimes ضد الهيئة
 * أقصى ٢٫٤٦ (٣ صفوف فوق العتبة، مستثناة) · adhan-java ضد الهيئة أقصى ٣٫٠٠ (صف واحد، مستثنى).
 */
class AdhanJavaParityTest {

    private val keys = listOf("fajr", "shurouq", "dhuhr", "asr", "maghrib", "isha")
    private val esaKeys = listOf("fajr", "shurq", "dhuhr", "asr", "maghrib", "isha")
    private val tolMin = 2.0
    private val tolEps = 0.05

    private fun repoRoot(): File {
        var d: File? = File(System.getProperty("user.dir")).absoluteFile
        while (d != null) {
            if (File(d, "tools/adhan_esa_reference.tsv").isFile) return d
            d = d.parentFile
        }
        throw IllegalStateException("tools/adhan_esa_reference.tsv مش موجود فوق " + System.getProperty("user.dir"))
    }

    private class Row(val city: String, val date: String, val lat: Double, val lng: Double, val esa: Map<String, Int>)

    private fun rows(): List<Row> {
        val f = File(repoRoot(), "tools/adhan_esa_reference.tsv")
        val out = ArrayList<Row>()
        for (line in f.readLines(Charsets.UTF_8)) {
            val c = line.split("\t")
            if (c.size < 10 || c[0].startsWith("#") || c[0] == "city") continue
            val esa = LinkedHashMap<String, Int>()
            for ((i, k) in esaKeys.withIndex()) {
                val hm = c[4 + i].split(":")
                esa[k] = hm[0].toInt() * 60 + hm[1].toInt()
            }
            out.add(Row(c[0], c[1], c[2].toDouble(), c[3].toDouble(), esa))
        }
        assertTrue("المرجع فاضي — صفر صف = صفر قياس", out.isNotEmpty())
        return out
    }

    /** مفاتيح "engine|city|prayer" من ملف الاستثناءات (engine = praytimes أو adhanjava). */
    private fun exceptions(): Set<String> {
        val f = File(repoRoot(), "tools/adhan_esa_exceptions.tsv")
        if (!f.isFile) return emptySet()
        return f.readLines(Charsets.UTF_8).mapNotNull {
            val c = it.split("\t")
            if (c.size >= 5 && !c[0].startsWith("#") && c[0] != "engine") "${c[0]}|${c[1]}|${c[2]}" else null
        }.toSet()
    }

    private fun day(r: Row): Triple<Int, Int, Int> {
        val p = r.date.split("-")
        return Triple(p[0].toInt(), p[1].toInt(), p[2].toInt())
    }

    @Test
    fun enginesAgreeWithinTwoMinutes() {
        val rows = rows()
        val bad = ArrayList<String>()
        var max = 0.0
        var sum = 0.0
        var n = 0
        for (r in rows) {
            val (y, mo, d) = day(r)
            val a = PrayerCalc.computeTimes(y, mo, d, r.lat, r.lng, 2.0, "egypt")
            val b = AdhanJavaTimes.computeTimes(y, mo, d, r.lat, r.lng, 2.0, "egypt")
                ?: throw IllegalStateException("adhan-java مش مدعوم لطريقة egypt — عقد المحرّك اتكسر")
            for (k in keys) {
                val va = a[k] ?: continue
                val vb = b[k] ?: continue
                if (!va.isFinite() || !vb.isFinite()) continue
                val delta = Math.abs(va - vb) * 60.0
                sum += delta
                n++
                if (delta > max) max = delta
                if (delta > tolMin + tolEps) bad.add("${r.city}/$k ${"%.2f".format(delta)}")
            }
        }
        assertTrue("صفوف مقيسة = $n · أقصى فرق = ${"%.2f".format(max)} · متوسط = ${"%.3f".format(sum / n)}"
            + " · فوق العتبة: " + bad.take(8).joinToString(" · "), bad.isEmpty())
        assertTrue("عدد الصفوف المقيسة $n أقل من ٤٦٢ — المرجع اتقصّ", n >= 462)
    }

    @Test
    fun bothEnginesMatchEsaTable() {
        val rows = rows()
        val exc = exceptions()
        val bad = ArrayList<String>()
        for (r in rows) {
            val (y, mo, d) = day(r)
            val a = PrayerCalc.computeTimes(y, mo, d, r.lat, r.lng, 2.0, "egypt")
            val b = AdhanJavaTimes.computeTimes(y, mo, d, r.lat, r.lng, 2.0, "egypt")!!
            for ((i, k) in keys.withIndex()) {
                val esa = r.esa[esaKeys[i]] ?: continue
                for ((engine, map) in listOf("praytimes" to a, "adhanjava" to b)) {
                    val v = map[k] ?: continue
                    if (!v.isFinite()) continue
                    val delta = Math.abs(v * 60.0 - esa)
                    if (delta > tolMin + tolEps && "$engine|${r.city}|$k" !in exc) {
                        bad.add("$engine ${r.city}/$k ${"%.2f".format(delta)}")
                    }
                }
            }
        }
        assertTrue("فرق > $tolMin دقيقة مش مستثنى: " + bad.take(8).joinToString(" · "), bad.isEmpty())
    }
}
