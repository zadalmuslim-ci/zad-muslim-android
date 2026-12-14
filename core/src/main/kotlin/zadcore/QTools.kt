/* © زاد المسلم · 2026 */
package zadcore

/** Ports of textstats.js / qtour.js / filterSurahs from the JS app. Counts only, computed from the quran data. */
object QTools {
    private val ARD = "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669"
    private val rx = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u0640\\u06D6-\\u06ED\\u08D3-\\u08FF]")
    fun norm(s: String) = s.replace(Regex("[\\u0623\\u0625\\u0622\\u0671]"), "\u0627").replace('\u0629', '\u0647').replace('\u0649', '\u064a').replace(rx, "")
    private val ws = Regex("[\\t\\n\\u000B\\u000C\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+")
    fun words(v: String) = norm(v).split(ws).filter { it.isNotEmpty() }
    fun countWord(q: List<Surah>, w: String): IntArray {
        val k = norm(w).trim(); if (k.isEmpty()) return intArrayOf(0, 0)
        var e = 0; var iv = 0
        for (s in q) for (v in s.verses) { val c = words(v).count { it == k }; e += c; if (c > 0) iv++ }
        return intArrayOf(e, iv)
    }
    fun totals(q: List<Surah>): Triple<Int, Int, Int> {
        var vs = 0; var w = 0; var l = 0
        for (s in q) { vs += s.verses.size; for (v in s.verses) { val ws = words(v); w += ws.size; ws.forEach { l += it.length } } }
        return Triple(vs, w, l)
    }
    fun flat(q: List<Surah>, s: Int, a: Int): Int { var n = 0; for (i in 0 until s - 1) n += q[i].verses.size; return n + a }
    fun juzOf(q: List<Surah>, j: List<IntArray>, s: Int, a: Int): Int {
        val f = flat(q, s, a); var r = 1
        for (x in j) { if (flat(q, x[1], x[2]) <= f) r = x[0] else break }
        return r
    }
    class Part(val n: Int, val name: String, val from: Int, val to: Int, val part: Boolean)
    private fun spans(q: List<Surah>, st: IntArray, en: IntArray): List<Part> {
        // 2026-12-14: صف تالف (أقل من ٣ أعمدة) => مفيش أجزاء، مش رقم بديل ومش آية مخترعة.
        if (st.size < 3 || en.size < 3) { reject("spans", if (st.size < 3) st else en); return emptyList() }
        val out = ArrayList<Part>()
        for (s in st[1]..minOf(114, en[1])) {
            val sq = q.getOrNull(s - 1) ?: continue; val a0 = if (s == st[1]) st[2] else 1; val a1 = if (s == en[1]) en[2] - 1 else sq.verses.size
            if (a1 < a0) continue
            out.add(Part(s, sq.name, a0, a1, !(a0 == 1 && a1 == sq.verses.size)))
        }
        return out
    }
    class PageCard(val pg: Int, val juz: Int, val suras: List<Part>, val verses: Int, val words: Int)
    fun card(q: List<Surah>, p: List<IntArray>, j: List<IntArray>, pg: Int): PageCard? {
        // 2026-12-14: الصف لازم ٣ أعمدة قبل أي قراءة [0]/[1]/[2] — الصف التالف مايتقراش أصلاً.
        p.firstOrNull { it.size < 3 }?.let { reject("card", it) }
        val i = p.indexOfFirst { it.size >= 3 && it[0] == pg }; if (i < 0) return null
        val st = p[i]; val en = p.getOrNull(i + 1)?.takeIf { it.size >= 3 } ?: intArrayOf(pg + 1, 115, 1)
        val sp = spans(q, st, en); var vs = 0; var w = 0
        for (x in sp) for (a in x.from..x.to) { vs++; w += words(q[x.n - 1].verses[a - 1]).size }
        return PageCard(pg, juzOf(q, j, st[1], st[2]), sp, vs, w)
    }
    class JuzCard(val juz: Int, val suras: List<Part>, val verses: Int, val p0: Int, val p1: Int)
    fun juz(q: List<Surah>, p: List<IntArray>, j: List<IntArray>, n: Int): JuzCard {
        // A juz number outside the table used to index out of bounds, and en[1]==1 produced q[-1] (V74).
        // 2026-12-14: صف الجزء التالف => كارت فاضي بالرقم، مش فهرسة على صف قصير.
        val raw = j.getOrNull(n - 1)
        if (raw != null && raw.size < 3) { reject("juz", raw); return JuzCard(n, emptyList(), 0, 1, 1) }
        val st = raw ?: intArrayOf(1, 1, 1)
        val en = j.getOrNull(n)?.takeIf { it.size >= 3 } ?: intArrayOf(n + 1, 115, 1)
        val sp = spans(q, st, en); val vs = sp.sumOf { it.to - it.from + 1 }
        var p0 = 1; for (x in p) { if (x.size < 3) continue; if (x[1] < st[1] || (x[1] == st[1] && x[2] <= st[2])) p0 = x[0] else break }
        var p1 = 604
        if (j.getOrNull(n) != null) {
            val ls = if (en[2] > 1) en[1] else en[1] - 1; val la = if (en[2] > 1) en[2] - 1 else q.getOrNull(en[1] - 2)?.verses?.size ?: 1
            p1 = 1; for (x in p) { if (x.size < 3) continue; if (x[1] < ls || (x[1] == ls && x[2] <= la)) p1 = x[0] else break }
        }
        return JuzCard(n, sp, vs, p0, maxOf(p0, p1))
    }
    fun filter(q: List<Surah>, query: String): List<Int> {
        val t = query.trim(); val num = t.map { if (it in ARD) ARD.indexOf(it).toString() else it.toString() }.joinToString("")
        return q.indices.filter { t.isEmpty() || q[it].name.contains(t) || (it + 1).toString() == num }.map { it + 1 }
    }
    /**
     * جدول من المحتوى (pages.js) — كل صف ٣ أعمدة أرقام: [الرقم، السورة، الآية].
     * 2026-12-14: كانت (it as Double).toInt() — قيمة مش رقم => ClassCastException، وصف بعمودين =>
     * IndexOutOfBounds في st[1]/x[2] (نفس صنف V74). الصف مش ثلاثي بيتسقّط، والعدد في tableRejected.
     */
    fun table(v: Any?): List<IntArray> {
        val rejected = ArrayList<String>()
        val out = (v as? List<*>).orEmpty().mapIndexedNotNull { idx, r ->
            val row = (r as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }
            if (row != null && row.size == 3) row.toIntArray()
            else { rejected.add("row[" + idx + "]: " + (r?.toString() ?: "null").take(40)); null }
        }
        tableRejected = rejected
        return out
    }

    /**
     * الصفوف المرفوضة في آخر نداء لـ[table] — **معرّف كل صف**، مش عدّاد: `row[42]: …`.
     * 2026-12-14 (قرار main): العدّاد بيقول «فيه ٣ تالفين»، والقايمة بتقول **أنهي** صفوف فيتصلّحوا
     * من المصدر. العدد = `tableRejected.size`.
     */
    @Volatile var tableRejected: List<String> = emptyList()

    /** بيسجّل صفًا مرفوضًا في نفس القايمة اللي table بيملاها — مصدر واحد للحقيقة. */
    private fun reject(where: String, row: IntArray?) {
        tableRejected = tableRejected + (where + ":" + (row?.joinToString("|") ?: "null"))
    }
}

/** Ports of _flatIndex/_verseAt/pageOfAyah and the page model of Views.mushaf (extra.js). */
object Mushaf {
    fun flat(q: List<Surah>, n: Int, a: Int): Int { var i = 0; for (k in 0 until n - 1) i += q[k].verses.size; return i + (a - 1) }
    fun verseAt(q: List<Surah>, idx: Int): IntArray? { var r = idx; for (i in q.indices) { val l = q[i].verses.size; if (r < l) return intArrayOf(i + 1, r + 1); r -= l }; return null }
    class Page(val p: Int, val i0: Int, val i1: Int, val jz: Int, val js: Int, val v0: IntArray)
    fun page(q: List<Surah>, pages: List<IntArray>, juz: List<IntArray>, p: Int): Page {
        val st = pages.getOrNull(p - 1) ?: intArrayOf(1, 1, 1); val nx = pages.getOrNull(p) ?: intArrayOf(0, 115, 1)
        val i0 = flat(q, st[1], st[2]); val i1 = if (nx[1] == 115) 6236 else flat(q, nx[1], nx[2])
        val jz = juz.lastOrNull { flat(q, it[1], it[2]) <= i0 }
        val js = juz.firstOrNull { val f = flat(q, it[1], it[2]); f >= i0 && f < i1 }
        return Page(p, i0, i1, jz?.get(0) ?: 0, js?.get(0) ?: 0, verseAt(q, i0) ?: intArrayOf(0, 0))
    }
    fun pageOfAyah(q: List<Surah>, pages: List<IntArray>, n: Int, a: Int): Int {
        val idx = flat(q, n, a)
        for (p in 1..604) { val st = pages[p - 1]; val nx = pages.getOrNull(p) ?: intArrayOf(0, 115, 1)
            val i0 = flat(q, st[1], st[2]); val i1 = if (nx[1] == 115) 6236 else flat(q, nx[1], nx[2]); if (idx in i0 until i1) return p }
        return 1
    }
    fun basmalaCount(q: List<Surah>, pg: Page): Int { var c = 0; for (i in pg.i0 until pg.i1) { val v = verseAt(q, i) ?: break; if (v[1] == 1 && v[0] != 1 && v[0] != 9) c++ }; return c }
}
