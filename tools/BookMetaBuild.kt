/* © زاد المسلم · 2026 */
import zadcore.SearchNorm
import java.io.File

/**
 * ⚠️ **تشخيصي فقط — مبيتحطش في سطر المصدر ولا يتبني عليه قرار.** عدّ ذكر الأئمة **مش** مذهب الكتاب:
 * مقيس ٢١ ديسمبر ٢٠٢٦ على كتابين معروفين: `omk1` = **المبسوط للسرخسي (حنفي)** والنص بيقول كده في
 * أول سطر، والطريقة قالت **شافعي** (حنفي ٧٩٧ · شافعي ١٢٤١)؛ و`z0481` = **بدائع الصنائع (الكاساني، حنفي)**
 * والطريقة قالت **شافعي**. السبب: الكتاب الحنفي بيستشهد بمذهب الشافعي أكتر ما بيسمّي نفسه.
 * اللي ينفع: **المؤلف** من أول سطر في الكتاب (زي «كتاب المبسوط للسرخسي»)، وبعده مؤلف→مذهب من مصدر
 * مكتوب. لحد ما ده يتعمل، اللي مش معروف يفضل **«غير محدد»** — تسمية مذهب غلط أسوأ من السكوت.
 *
 * مستخرج **مذهب الكتاب** من نص الكتاب نفسه — مش من تخمين ولا من اسم.
 *
 * الطريقة: بنعدّ ذكر الأئمة الأربعة صراحةً في متن الكتاب (بعد التطبيع)، والغالب هو المذهب.
 * لو مفيش غالب واضح (ولا إمام له أغلبية ≥ ٥٥٪ ولا أقل من ٥ ذكر) ⇒ **«غير محدد»**، مش تخمين.
 *
 * الخرج: `key<TAB>حنفي|شافعي|مالكي|حنبلي|غير محدد<TAB>عدّ حنفي<TAB>شافعي<TAB>مالكي<TAB>حنبلي`
 * — العدّ نفسه مطبوع عشان أي حد يقدر يراجع القرار، مش بس نتيجته.
 *
 * الاستخدام: BookMetaBuild --docs docs.tsv --out book_madhhab.tsv
 */
fun main(a: Array<String>) {
    var docs = ""; var out = ""
    var i = 0
    while (i < a.size) {
        when (a[i]) {
            "--docs" -> docs = a[++i]
            "--out" -> out = a[++i]
        }
        i++
    }
    require(docs.isNotEmpty() && out.isNotEmpty()) { "usage: BookMetaBuild --docs FILE --out FILE" }
    // «مالك» لوحدها اسم راوٍ شائع («مالك عن نافع») فبتخلي كل كتاب حديث «مالكي» — مقيس: أربعون Nawawi
    // طلعت مالكي بـ٩ ذكر. فالمالكي بيتعدّ بصيغ تنسبه للمذهب أو تسمّيه كامل، مش بالاسم المجرد.
    val pats = arrayOf("ابو حنيفه", "الشافعي", "مذهب مالك|قول مالك|عند مالك|الامام مالك|مالك بن انس", "احمد بن حنبل")
    val counts = HashMap<String, LongArray>()
    File(docs).bufferedReader(Charsets.UTF_8, 1 shl 20).use { r ->
        while (true) {
            val line = r.readLine() ?: break
            if (line.isEmpty()) continue
            val p = line.split('\t', limit = 5)
            if (p.size < 5) continue
            val c = counts.getOrPut(p[0]) { LongArray(4) }
            val body = SearchNorm.norm(p[4])
            for (k in pats.indices) {
                for (pat in pats[k].split('|')) {
                    var idx = body.indexOf(pat)
                    while (idx >= 0) { c[k]++; idx = body.indexOf(pat, idx + pat.length) }
                }
            }
        }
    }
    val w = java.io.BufferedWriter(java.io.OutputStreamWriter(java.io.FileOutputStream(out), Charsets.UTF_8))
    val names = arrayOf("حنفي", "شافعي", "مالكي", "حنبلي")
    for ((k, c) in counts.toSortedMap()) {
        val total = c.sum()
        var best = -1; var bi = 0
        for (j in c.indices) if (c[j] > best) { best = c[j].toInt(); bi = j }
        val verdict = if (total < 5 || best.toDouble() / total < 0.55) "غير محدد" else names[bi]
        w.append(k).append('\t').append(verdict).append('\t')
            .append(c[0].toString()).append('\t').append(c[1].toString()).append('\t')
            .append(c[2].toString()).append('\t').append(c[3].toString()).append('\n')
    }
    w.close()
    println("BOOKMETA books=" + counts.size + " out=" + File(out).length())
}
