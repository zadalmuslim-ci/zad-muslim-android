/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.io.File

/** args: quran.js path, expected sha, prayer cases csv (from node prayer.js). */
fun main(a: Array<String>) {
    val q = Quran.parse(File(a[0]).readText())
    val ref = File(a[3]).readText().trim().split(",").map { it.trim().toInt() }
    val tot = q.sumOf { it.verses.size }
    val fp = Quran.fingerprint(q)
    Dbg.p("surahs=${q.size} ayahs=$tot countsMatchRef=${q.map { it.verses.size } == ref} sha=${fp.take(16)} shaMatches=${fp == a[1]}")
    Dbg.p("canary_sha_detects_change=" + (Quran.fingerprint(q.mapIndexed { i, s -> if (i == 0) Surah(s.n, s.name, s.type, s.total, s.verses.toMutableList().also { it[0] = it[0] + "x" }) else s }) != a[1]))
    var n = 0; var maxd = 0.0; var nanOk = 0; var bad = 0; var worst = ""
    for (line in File(a[2]).readLines()) {
        if (line.isBlank()) continue
        val p = line.split(" ")   // y m d lat lng tz method asr elev adj(6) | 7 expected values
        val ad = mapOf("fajr" to p[9].toDouble(), "shurouq" to p[10].toDouble(), "dhuhr" to p[11].toDouble(), "asr" to p[12].toDouble(), "maghrib" to p[13].toDouble(), "isha" to p[14].toDouble())
        val r = PrayerCalc.computeTimes(p[0].toInt(), p[1].toInt(), p[2].toInt(), p[3].toDouble(), p[4].toDouble(), p[5].toDouble(), p[6], p[7], p[8].toDouble(), ad)
        val keys = listOf("fajr", "imsak", "shurouq", "dhuhr", "asr", "maghrib", "isha")
        for ((i, k) in keys.withIndex()) {
            val e = p[15 + i].toDouble(); val g = r[k] ?: Double.NaN
            n++
            if (e.isNaN() && g.isNaN()) { nanOk++; continue }
            val d = Math.abs(e - g)
            if (e.isNaN() != g.isNaN() || d > 1e-9) { bad++; if (bad <= 5) Dbg.p("DIFF $line $k exp=$e got=$g") }
            else if (d > maxd) { maxd = d; worst = k }
        }
    }
    Dbg.p("prayer_values=$n mismatches=$bad bothNaN=$nanOk maxAbsDiffHours=$maxd")
}
