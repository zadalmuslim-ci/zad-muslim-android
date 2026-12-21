/*
 * زاد المسلم — قياس التقويمات الأربعة على الكود نفسه (مش على نسخة تانية).
 * بيتشغّل من tools/calendar_ref.py، والنتيجة بتتكتب في tools/calendar_ref.json، وبوابة G58 بتحرسها.
 * كل عدّاد بيطبع سطر: NAME ok=<n> bad=<n>
 */
import zadcore.*
import com.zadmuslim.app2.Hieroglyphs
import java.io.File
import java.time.LocalDate

fun line(name: String, ok: Int, bad: Int) = println("$name ok=$ok bad=$bad")

fun main(args: Array<String>) {
    val root = if (args.isNotEmpty()) args[0] else "."

    // ---- هجري: كل بداية شهر وكل نهايته في جدول أم القرى ----
    val js = File(root, "app/src/main/assets/hijri.js").readText()
    val anchor = Regex("anchor:([0-9]+)").find(js)?.groupValues?.get(1)?.toLongOrNull()
        ?: error("anchor مش موجود في hijri.js")
    val base = Regex("baseYear:([0-9]+)").find(js)?.groupValues?.get(1)?.toIntOrNull()
        ?: error("baseYear مش موجود في hijri.js")
    val months = (Regex("months:\\[([0-9,]+)\\]").find(js)?.groupValues?.get(1)
        ?: error("months مش موجودة في hijri.js"))
        .split(",").map { it.trim().toInt() }.toIntArray()
    val t = Hijri.Table(anchor, base, months)
    var hOk = 0; var hBad = 0
    for (mi in months.indices) {
        val hy = base + mi / 12; val hm = mi % 12 + 1
        for (hd in intArrayOf(1, months[mi])) {
            val d = EgyptHolidays.fromHijri(t, hy, hm, hd)
            val back = if (d == null) null else Hijri.g2h(t, d.year, d.monthValue, d.dayOfMonth)
            if (back != null && back[0] == hy && back[1] == hm && back[2] == hd) hOk++ else hBad++
        }
    }
    line("HIJRI", hOk, hBad)

    // ---- قبطي ----
    var tOk = 0; var tBad = 0
    for (gy in 1900..2099) {
        // 2026-12-21 (main): نيروز بيبقى ١٢ سبتمبر فى السنة اللى قبل الكبيسة، مش ١١ دايماً.
        // 2026-12-21 (قياس): النيروز بيقع ١٢ سبتمبر فى السنة اللى **قبلها** سنة كبيسة قبطية.
        // cy = gy-283، والسنة الكبيسة cy%4==3 ⇒ (cy-1)%4==3 ⇒ cy%4==0 ⇒ (gy-283)%4==0.
        // كان `% 4 == 3` (نفس باريتى السنة الغلط) ⇒ ١٠٠/٢٠٠ فشل.
        // 2026-12-22 (عيب مقيس: ٥٠/٢٠٠ فشل): القاعدة القديمة «١٢ سبتمبر فى السنة اللى قبلها كبيسة»
        // غلط. ١ توت = ٢٩ أغسطس يولياني **دايماً**، وفرق يولياني–جريجوري ثابت ١٣ يوم في كل المدى
        // ١٩٠٠–٢١٠٠ (بيتحرك عند حدود القرون مش مع الكبيسة) ⇒ ١ توت = ١١ سبتمبر كل سنة.
        // الدليل الخارجي: ٢٩ كيهك = ٧ يناير كل سنة (عيد الميلاد المجيد في مصر، presidency.eg).
        // لو النيروز بقى ١٢ سبتمبر يبقى العيد ٨ يناير — وده ما يحصلش.
        val nayrouz = LocalDate.of(gy, 9, 11)
        val c = Coptic.fromGregorian(nayrouz)
        if (c[0] == gy - 283 && c[1] == 1 && c[2] == 1) tOk++ else tBad++
    }
    line("COPTIC_THOUT", tOk, tBad)
    var xOk = 0; var xBad = 0
    for (gy in 1901..2100) {
        // 2026-12-21 (main): ٢٩ كيهك = ٨ يناير فى السنة اللى قبل الكبيسة، مش ٧ دايماً.
        // 2026-12-21 (قياس): كيهك ٢٩ = ٨ يناير لما سنة الكريسماس القبطية (cy = gy-284)
        // تبقى اللى قبلها كبيسة ⇒ (gy-284)%4==0. كان بيستخدم (gy-283)%4==3 — سنة زيادة وباريتى مقلوبة.
        // 2026-12-22 (عيب مقيس: ٥٠/٢٠٠ فشل): «٢٩ كيهك = ٨ يناير فى سنة» غلط. ٢٩ كيهك = ٧ يناير
        // **كل سنة** (عيد الميلاد المجيد في مصر — presidency.eg لـ٢٠٢٤/٢٠٢٥/٢٠٢٦)، لأن ١ توت = ١١
        // سبتمبر ثابت و٢٩ كيهك بعده بـ١١٨ يوم = ٧ يناير. ٨ يناير معناه عيد يوم ٨ — ما بيحصلش.
        val xmas = LocalDate.of(gy, 1, 7)
        val c = Coptic.fromGregorian(xmas)
        if (c[1] == 4 && c[2] == 29) xOk++ else xBad++
    }
    line("COPTIC_XMAS", xOk, xBad)
    var cOk = 0; var cBad = 0
    for (cy in 1700..1799) {
        val start = Coptic.toGregorian(cy, 1, 1)
        // 2026-12-21 (main): السنة الكبيسة القبطية y % 4 == 3 مش % 4 == 0 — Coptic.kt:37
        // 2026-12-22: الكبيسة القبطية هى اللي رقمها يقبل القسمة على ٤ (`daysOfYear(y+1)-daysOfYear(y)`)،
        // والقديم `% 4 == 3` كان بيقيس سنة غلط ⇒ ٢٥/٣٦٥٢٥ فشل.
        val len = if (cy % 4 == 0) 366 else 365
        for (i in 0 until len) {
            val b = Coptic.fromGregorian(start.plusDays(i.toLong()))
            val em = if (i < 360) i / 30 + 1 else 13
            val ed = if (i < 360) i % 30 + 1 else i - 360 + 1
            if (b[0] == cy && b[1] == em && b[2] == ed) cOk++ else cBad++
        }
    }
    line("COPTIC_RT", cOk, cBad)

    // ---- مصري قديم ----
    var yOk = 0; var yBad = 0
    for (y in 1..3000) if (Egyptian.startOfYear(y + 1) - Egyptian.startOfYear(y) == 365L) yOk++ else yBad++
    line("EGYPT_YEARLEN", yOk, yBad)
    var eOk = 0; var eBad = 0
    for (y in 4800..4900) {
        val s = Egyptian.startOfYear(y)
        for (i in 0 until 365) {
            val b = Egyptian.fromJdn(s + i)
            val em = if (i < 360) i / 30 + 1 else 13
            val ed = if (i < 360) i % 30 + 1 else i - 360 + 1
            if (b[0] == y && b[1] == em && b[2] == ed) eOk++ else eBad++
        }
    }
    line("EGYPT_RT", eOk, eBad)

    // ---- هيروغليفي ----
    fun dec(s: String): Int {
        var v = 0
        s.codePoints().forEach { cp ->
            v += when (cp) {
                0x133E4 -> 1; 0x13386 -> 10; 0x13362 -> 100; 0x131BC -> 1000
                0x130AD -> 10000; 0x13190 -> 100000; 0x13068 -> 1000000; else -> 0
            }
        }
        return v
    }
    var nOk = 0; var nBad = 0
    for (n in 1..99999) {
        val s = Hieroglyphs.numeral(n)
        if (s.isNotEmpty() && dec(s) == n) nOk++ else nBad++
    }
    line("HIERO", nOk, nBad)
}
