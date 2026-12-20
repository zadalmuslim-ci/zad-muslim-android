/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * حواشي المحقق: **مواضع منفصلة تُقصّ وقت العرض — صفر مسّ بالنص المشحون.**
 *
 * كتل الحواشي مقاسة على الشجرة: `ojc` ٢١٪ · `shifa` ٤٣٫٣٪ · باقي ٣٠٠ كتاب صفر. النص بيفضل زي ما هو
 * (أمر محمد «اوعى تحذف حاجة من المحتوى»)، والقارئ بيشوف المتن، وبيشوف **إن فيه حواشي** ويفتحها لما يحب.
 *
 * المواصفة (من صاحب الملف، ١٢ ديسمبر ٢٠٢٦):
 *  - الإزاحة على `obj[sec][1]` **الخام** كما هو مخزّن في ملف الجزء، قبل أي تفكيك وقبل [Markers.resolve].
 *  - `[from, to)` نصف مفتوح، والوحدة **code point** مش UTF-16.
 *  - `vol` = معرّف الجزء في الفهرس ١..N، مش ترتيب الملف.
 *  - الـspan **شامل علامة الحاشية** (من أول `_` في `__________` لآخر نص الحاشية).
 *  - `key` = مفتاح الكتالوج (`DB.oi["key"]`)، والـspans على كتب OI بس.
 * الجدول بييجي من `app/src/main/assets/footnote_spans.bin` اللي بيولّده `tools/gen_footnote_asset.py`
 * من `tools/FOOTNOTE_SPANS.tsv`، وبوابة `tools/gate_footnote_asset.py` بتفشل لو الاتنين اختلفوا.
 */
object Footnotes {

    /** اسم الأصل المشحون. */
    const val ASSET = "footnote_spans.bin"

    /** موضع حاشية واحد داخل قسم واحد. */
    class Span(val key: String, val vol: Int, val sec: Int, val from: Int, val to: Int)

    /** `key|vol|sec` → المواضع. */
    @Volatile private var table: Map<String, List<Span>> = emptyMap()
    @Volatile private var loaded = false

    /** نتايج بحث اتشالت لأنها جوّه حاشية — **بتتعدّ وبتتعرض**، مش بتختفي. */
    @Volatile var dropped: Int = 0

    /** مواضع اتزحزحت لحدود كلمة عشان ما تطلعش كلمة مكسورة في القارئ — رقم للبوابة. */
    @Volatile var boundarySnaps: Int = 0

    /** اسم الحواشي بالحرف — من `note_label` المشحون، والافتراضي لأي كتاب تاني «حواشي المحقق». */
    fun label(key: String): String = LABELS[key] ?: "حواشي المحقق"

    private val LABELS: Map<String, String> = mapOf(
        "ojc" to "حواشي المحقق — شعيب الأرناؤوط",
        "shifa" to "حواشي المحقق",
        "x" to "حواشي المحقق",
    )

    fun count(key: String, vol: Int, sec: Int): Int { ensure(); return spans(key, vol, sec).size }

    fun spans(key: String, vol: Int, sec: Int): List<Span> = table[key + "|" + vol + "|" + sec] ?: emptyList()

    /** قراءة الأصل مرة واحدة. سطر أول `FNSP1`، وبعده `sha256=…` و`count=…`، وبعده `key vol sec from to`. */
    fun ensure() {
        if (loaded) return
        loaded = true
        load(DataStore.txtG(ASSET))
    }

    fun load(raw: String?) {
        if (raw.isNullOrBlank()) return
        val lines = raw.split('\n')
        if (lines.firstOrNull()?.trim() != "FNSP1") {
            ErrLog.log("FOOTNOTES", "أصل الحواشي مش FNSP1 — الجدول فاضي، والنص ما اتغيّرش")
            return
        }
        val out = HashMap<String, MutableList<Span>>()
        var bad = 0
        for (l in lines.drop(3)) {
            val s = l.trim()
            if (s.isEmpty()) continue
            val f = s.split('\t')
            if (f.size < 5) { bad++; continue }
            val vol = f[1].toIntOrNull(); val sec = f[2].toIntOrNull()
            val from = f[3].toIntOrNull(); val to = f[4].toIntOrNull()
            if (vol == null || sec == null || from == null || to == null || to <= from) { bad++; continue }
            out.getOrPut(f[0] + "|" + vol + "|" + sec) { ArrayList(4) }.add(Span(f[0], vol, sec, from, to))
        }
        if (bad > 0) ErrLog.log("FOOTNOTES", "أسطر حواشي مرفوضة = " + bad)
        table = out
    }

    /** قسم كامل: قصّ مواضعه المشحونة. */
    fun cut(key: String, vol: Int, sec: Int, s: BookSection): BookSection { ensure(); return cutWith(spans(key, vol, sec), s) }

    /**
     * القصّ الفعلي بوحدات **code point**. [BookSection.notes] عدد المواضع المقصوصة، و[BookSection.full]
     * النص الأصلي كامل عشان دوسة «حواشي المحقق» ترجّعه — مفيش نص بيضيع من القارئ، بس مش بيبقى في وشه.
     */
    fun cutWith(list: List<Span>, s: BookSection): BookSection {
        if (list.isEmpty()) return s
        val cps = s.text.codePoints().toArray()
        if (cps.isEmpty()) return s
        val del = BooleanArray(cps.size)
        var cut = 0
        for (sp in list) {
            var a = sp.from.coerceIn(0, cps.size)
            var b = sp.to.coerceIn(0, cps.size)
            if (b <= a) continue
            val a0 = a
            val b0 = b
            // حدود الكلمة: حاشية بتقصّ نص الكلمة اللي قبلها بتطلع للمستخدم كلمة مكسورة.
            // بس لو الحد وقع **على بداية كلمة** (الحالة العادية) ما نمدّدش: المد بياكل كلمة من المتن.
            if (a > 0 && a < cps.size && !Character.isWhitespace(cps[a - 1]) && !Character.isWhitespace(cps[a])) {
                while (a > 0 && !Character.isWhitespace(cps[a - 1])) a--
            }
            if (b > 0 && b < cps.size && !Character.isWhitespace(cps[b - 1]) && !Character.isWhitespace(cps[b])) {
                while (b < cps.size && !Character.isWhitespace(cps[b])) b++
            }
            if (a != a0 || b != b0) boundarySnaps++
            for (k in a until b) del[k] = true
            cut++
        }
        if (cut == 0) return s
        val sb = StringBuilder(cps.size)
        for (k in cps.indices) if (!del[k]) sb.appendCodePoint(cps[k])
        val text = sb.toString().replace(Regex(" {2,}"), " ").trim()
        if (text == s.text) return s
        return BookSection(s.title, text, cut, s.text)
    }

    /**
     * هل مدى من البحث جوّه حاشية؟ (البحث بيفلتر وقت النتيجة — الفهرس المشحون فيه الحواشي خلاص.)
     * مدايات [zadcore.search.Snippet] بفهرسة UTF-16؛ العربي كله في BMP وصفر محارف فوق U+FFFF في الشجرة،
     * فالمقارنة مباشرة — ولو دخل محرف فوق U+FFFF يومًا لازم المدى يتحوّل لـcode point الأول.
     */
    fun inNote(key: String, vol: Int, sec: Int, ranges: List<IntRange>): Boolean {
        ensure()
        val list = spans(key, vol, sec)
        if (list.isEmpty() || ranges.isEmpty()) return false
        for (r in ranges) for (sp in list) if (r.first >= sp.from && r.last < sp.to) return true
        return false
    }
}
