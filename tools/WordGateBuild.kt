/* © زاد المسلم · 2026 */
import zadcore.SearchNorm
import java.io.File

/**
 * مولّد فهرس **الكلمة-باب**: كلمة → الكتب اللي فيها الكلمة (ومعاها عدد المواضع).
 *
 * البند اللي محمد طلبه: يدوس أي كلمة في أي صفحة ⇒ يشوف كل مواضعها في التطبيق مرتّبة
 * (قرآن ← حديث ← تفسير ← فتوى ← كتب). الخيار المعتمد (أ): كلمة→كتاب للمكتبة كلها، وكلمة→مستند
 * كامل للمصادر الأربعة (فهرسها صغير). الملف ده بيولّد الطبقة الأولى.
 *
 * المدخل: `docs.tsv` (نفس اللي بيبني منه فهرس البحث) — `key · name · ordinal · title · body`.
 * المخرج: سطور `term<TAB>bookKey` (سطر لكل كتاب فيه الكلمة، مكرر مرة واحدة لكل كتاب)،
 * وبعدها `sort -u` + تجميع (tools/word_gate_build.py) = `word_gate.tsv.gz`.
 *
 * الذاكرة: مجموعة مصطلحات لكل كتاب على حدة، مش خريطة للكوربوس كله — ٧٢٥ ألف مستند على
 * صندوق بجيجا رام ما ينفعش معاه HashMap عام.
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
    require(docs.isNotEmpty() && out.isNotEmpty()) { "usage: WordGateBuild --docs FILE --out FILE" }
    val w = java.io.BufferedWriter(java.io.OutputStreamWriter(java.io.FileOutputStream(out), Charsets.UTF_8), 1 shl 20)
    var curKey = ""
    var terms = HashSet<String>()
    var docsN = 0; var lines = 0
    fun flush() {
        if (curKey.isEmpty()) return
        for (t in terms) { w.append(t).append('\t').append(curKey).append('\n'); lines++ }
        terms = HashSet()
    }
    File(docs).bufferedReader(Charsets.UTF_8, 1 shl 20).use { r ->
        while (true) {
            val line = r.readLine() ?: break
            if (line.isEmpty()) continue
            val p = line.split('\t', limit = 5)
            if (p.size < 5) continue
            docsN++
            if (p[0] != curKey) { flush(); curKey = p[0] }
            for (t in SearchNorm.terms(p[3])) terms.add(t)
            for (t in SearchNorm.terms(p[4])) terms.add(t)
        }
    }
    flush()
    w.close()
    println("WORDGATE docs=" + docsN + " lines=" + lines + " bytes=" + File(out).length())
}
