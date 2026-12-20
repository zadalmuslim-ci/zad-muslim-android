/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/**
 * «خزانة الأرقام» — كل لفظ عددي في المصحف المشحون بموضعه وقيمته، وقابل للبحث بالرقم أو باللفظ.
 *
 * **اللي بيعمله:** بيقرا نص المصحف كلمة كلمة، وكل كلمة في جدول [WORDS] بتتحوّل لقيمتها العددية.
 * الشاشة بتعرض: القيمة، كام مرة، والألفاظ اللي جت بيها، وكل موضع بنصه.
 *
 * **اللي مابيعملهش:** مفيش استنتاج ومفيش تفسير. الجدول قاموس لغة (ثلاث = ٣)، والموضع بيتعرض بنصه
 * عشان المستخدم يشوف السياق بنفسه. الكلمات الملتبسة مستثناة بقصد: «أحد» (واحد أو أحد الناس)،
 * «بضع» (بين ٣ و٩ مش رقم واحد)، «الاف» (جمع مش عدد محدد).
 *
 * المطابقة **على اللفظ كامل** بعد التطبيع وشيل السوابق (ال · و · ف · ب · ك · ل). مش على الجذر:
 * «سبع» ٧ و«سبعون» ٧٠، والجذر بيخلطهم.
 */
object NumberIndex {

    class Hit(val surah: Int, val surahName: String, val ayah: Int, val word: String, val value: Int, val text: String)

    /** صف التوزيع: قيمة، كام مرة، والألفاظ اللي جت بيها. */
    class Row(val value: Int, val count: Int, val words: List<String>)

    /** سقف المواضع: خزانة الأرقام على المصحف كله بتطلع عشرات الآلاف؛ الشاشة بتشتغل على [scan] مرة واحدة. */
    const val MAX_HITS = 40000

    /**
     * قاموس الألفاظ العددية، مطبَّع (ة→ه · أإآ→ا · ى→ي). اللفظ كامل، مش جذر.
     * الأرقام المركبة (أحد عشر · ثلاثة عشر) مش هنا: بتتقرا كلمتين ومش رقم واحد.
     */
    val WORDS: Map<String, Int> = buildMap {
        fun add(value: Int, vararg forms: String) = forms.forEach { put(it, value) }
        add(1, "واحد", "واحده", "واحدا", "واحدو")
        add(2, "اثنان", "اثنين", "اثنتان", "اثنتين", "مثني", "مثنين")
        add(3, "ثلاث", "ثلاثه", "ثلاثا")
        add(4, "اربع", "اربعه", "اربعا")
        add(5, "خمس", "خمسه", "خمسا")
        add(6, "ست", "سته", "ستا")
        add(7, "سبع", "سبعه", "سبعا")
        add(8, "ثمان", "ثماني", "ثمانيه")
        add(9, "تسع", "تسعه", "تسعا")
        add(10, "عشر", "عشره", "عشرا")
        add(20, "عشرون", "عشرين")
        add(30, "ثلاثون", "ثلاثين")
        add(40, "اربعون", "اربعين")
        add(50, "خمسون", "خمسين")
        add(60, "ستون", "ستين")
        add(70, "سبعون", "سبعين")
        add(80, "ثمانون", "ثمانين")
        add(90, "تسعون", "تسعين")
        add(100, "مئه", "ميه", "مايه")
        add(200, "مئتان", "مئتين", "ميتان", "ميتين", "مايتان", "مايتين")
        add(300, "ثلاثمئه", "ثلاثمايه")
        add(400, "اربعمئه", "اربعمايه")
        add(500, "خمسمئه", "خمسمايه")
        add(600, "ستمئه", "ستمايه")
        add(700, "سبعمئه", "سبعمايه")
        add(800, "ثمانمئه", "ثمانمايه")
        add(900, "تسعمئه", "تسعمايه")
        add(1000, "الف", "الفا")
        add(2000, "الفين")
    }

    private val PREFIX = listOf("وال", "بال", "كال", "فال", "لل", "ال", "و", "ف", "ب", "ك", "ل")

    /** قيمة اللفظ، أو null لو مش لفظ عددي. */
    fun valueOf(token: String): Int? {
        val t = token.trim()
        if (t.isEmpty()) return null
        val n = SearchNorm.norm(ArWord.pre(t)).trim()
        if (n.isEmpty()) return null
        // أرقام مكتوبة (بعد التطبيع بتبقى ٠-٩ لاتينية)
        if (n.all { it in '0'..'9' } && n.length <= 9) return n.toIntOrNull()
        WORDS[n]?.let { return it }
        var w = n
        for (i in 0 until 2) {
            var cut: String? = null
            for (p in PREFIX) if (w.length - p.length >= 2 && w.startsWith(p)) { cut = w.substring(p.length); break }
            if (cut == null) break
            w = cut
            WORDS[w]?.let { return it }
        }
        return null
    }

    /** كل لفظ عددي في المصحف، بالترتيب (سورة ثم آية ثم موضع الكلمة). */
    fun scan(quran: List<Surah>, limit: Int = MAX_HITS): List<Hit> {
        val out = ArrayList<Hit>(1024)
        for (s in quran) {
            for (i in s.verses.indices) {
                val text = s.verses[i]
                for (raw in text.split(' ', '\n', '\u00A0', '\t')) {
                    val w = raw.trim()
                    if (w.isEmpty()) continue
                    val v = valueOf(w) ?: continue
                    out.add(Hit(s.n, s.name, i + 1, w, v, text))
                    if (out.size >= limit) return out
                }
            }
        }
        return out
    }

    fun byValue(hits: List<Hit>, value: Int): List<Hit> = hits.filter { it.value == value }

    fun byWord(hits: List<Hit>, word: String): List<Hit> {
        val n = SearchNorm.norm(ArWord.pre(word)).trim()
        if (n.isEmpty()) return emptyList()
        return hits.filter { SearchNorm.norm(ArWord.pre(it.word)).contains(n) }
    }

    /** توزيع القيم: قيمة → كام مرة، وبأي ألفاظ. مرتّب بالقيمة. */
    fun histogram(hits: List<Hit>): List<Row> {
        val counts = LinkedHashMap<Int, Int>()
        val words = LinkedHashMap<Int, LinkedHashSet<String>>()
        for (h in hits) {
            counts[h.value] = (counts[h.value] ?: 0) + 1
            words.getOrPut(h.value) { LinkedHashSet() }.add(h.word)
        }
        return counts.keys.sorted().map { v -> Row(v, counts[v] ?: 0, (words[v] ?: LinkedHashSet()).toList()) }
    }

    /** بحث واحد: رقم مكتوب، أو لفظ عددي، أو جزء من لفظ. */
    fun search(hits: List<Hit>, query: String): List<Hit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val n = SearchNorm.norm(ArWord.pre(q)).trim()
        if (n.all { it in '0'..'9' } && n.isNotEmpty()) {
            val v = n.toIntOrNull() ?: return emptyList()
            return byValue(hits, v)
        }
        val v = valueOf(q)
        if (v != null) return byValue(hits, v)
        return byWord(hits, q)
    }
}
