/* © زاد المسلم · 2026 */
import zadcore.SearchNorm
import java.io.File
import java.io.RandomAccessFile

/**
 * مولّد **فلتر بلوم** لكلمات الكوربوس: بيردّ «الكلمة دي مش في أي كتاب» بثقة، قبل أي بحث.
 *
 * الاستخدام: قبل ما محرك الجواب يبدأ، بنسأل الفلتر. لو قال «مش موجودة» ⇒ `NO_TEXT` فورًا بلا بحث.
 * ده بيقتل الجواب المضلّل من أصله: كلمة مخترعة أو موضوع بره المكتبة ما بيوصلش للـBM25 أصلًا.
 *
 * الحجم والخطأ محسوبين مش مخمّنين: m = -n·ln p / (ln2)² · k = (m/n)·ln2.
 * والقياس بعد البناء: كلمات معروفة لازم تعدّي (صفر رفض خاطئ)، وكلمات مخترعة بنقيس نسبة القبول.
 *
 *   BloomBuild --docs docs.tsv --out bloom.bin [--fp 0.01]
 */
fun main(a: Array<String>) {
    var docs = ""; var out = ""; var fp = 0.01
    var i = 0
    while (i < a.size) {
        when (a[i]) {
            "--docs" -> docs = a[++i]
            "--out" -> out = a[++i]
            "--fp" -> fp = a[++i].toDouble()
        }
        i++
    }
    require(docs.isNotEmpty() && out.isNotEmpty()) { "usage: BloomBuild --docs FILE --out FILE [--fp 0.01]" }
    val vocab = HashSet<String>(1 shl 20)
    File(docs).bufferedReader(Charsets.UTF_8, 1 shl 20).use { r ->
        while (true) {
            val line = r.readLine() ?: break
            if (line.isEmpty()) continue
            val p = line.split('\t', limit = 5)
            if (p.size < 5) continue
            for (t in SearchNorm.terms(p[3])) vocab.add(t)
            for (t in SearchNorm.terms(p[4])) vocab.add(t)
        }
    }
    val n = vocab.size
    val ln2 = Math.log(2.0)
    val m = Math.ceil(-n * Math.log(fp) / (ln2 * ln2)).toLong()
    val k = Math.max(1, Math.round((m.toDouble() / n) * ln2).toInt())
    val bits = java.util.BitSet(m.toInt())
    fun idx(w: String, seed: Int): Int {
        var h = w.hashCode().toLong() xor (seed.toLong() * -0x61c8864680b583ebL)
        h = h xor (h ushr 33); h *= -0xae502812aa7333L; h = h xor (h ushr 29)
        return Math.floorMod(h, m).toInt()
    }
    for (w in vocab) for (s in 0 until k) bits.set(idx(w, s))
    val bytes = bits.toByteArray()
    File(out).writeBytes(bytes)
    println("BLOOM words=" + n + " bits=" + m + " k=" + k + " bytes=" + bytes.size +
        " bitsPerWord=" + String.format("%.2f", m.toDouble() / n))
}
