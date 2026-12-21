/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * بطاقة الكلمة في المصحف: **النوع والجذر** من MAQAM (CAMeL-Lab · NYU Abu Dhabi · MIT).
 *
 * قرار الوكيل 2026-12-13 (`DEC-2033`): المستخدم يدوس كلمة في المصحف فيشوف نوعها وجذرها بالعربي.
 * **صفر معنى إنجليزي · صفر جملة إعراب مولّدة · صفر اختراع.** الوسم بيتقرأ من الملف كما هو.
 *
 * **الملف مش هو نص المصحف.** الأصل `tools/maqam/maqam_words.tsv` (٧٧٬٤٢٩ صف · مفتاح `سورة:آية:ترتيب` ·
 * أعمدة: الكلمة · المفتاح · النوع · الجذر · ملاحظة). المشحون `assets/maqam_words.tsv.lzma` (٤٩٢٬٧٨١ بايت
 * من ٣٬٩١٢٬٩٥٩ نص). القراءة **للقراءة فقط**: مفيش مسار في الملف ده بيكتب على `quran.js` ولا على نص آية.
 *
 * **الوسم صح أو مش موجود** (`tools/MAQAM_POS_AUDIT.tsv`): ٢٣٩ كلمة نوعها فاضي في الملف نفسه
 * (١٣٣ «أي» · ٢٥ «وحد» · والباقي بنفس القاعدتين) ⇒ بتتعرض «—». الباقي ٧٧٬١٩٠ = **٩٩٫٦٩١٪**.
 * الجذر `NTWS` معناه «مفيش جذر ثلاثي» ⇒ يتعرض «—» كمان، مش يتعرض كود.
 */
object MaqamWords {

    /** اسم الأصل في `assets/`. */
    const val ASSET = "maqam_words.tsv.lzma"

    /** علامة «مش موجود» — واحدة في التطبيق كله، مش شرطة عربية هنا وإنجليزية هناك. */
    const val NONE = "—"

    /** كود المصدر لـ«مفيش جذر ثلاثي». مش جذر، فمش بيتعرض. */
    const val NO_ROOT = "NTWS"

    /** وسم كلمة واحدة كما هو في الملف، بلا أي تفسير مضاف. */
    class Tag(val pos: String, val root: String, val note: String) {
        val posShown: String get() = if (pos.isBlank()) NONE else pos
        val rootShown: String get() = if (root.isBlank() || root == NO_ROOT) NONE else root
        val noteShown: String get() = note.trim()
        /** سطر البطاقة: النوع (+ الملاحظة لو موجودة) · الجذر. */
        fun line(): String =
            "النوع: " + posShown + (if (noteShown.isEmpty()) "" else " — " + noteShown) + " · الجذر: " + rootShown
    }

    private class Row(val surah: Int, val ayah: Int, val tag: Tag)

    /** بايتات الأصل المضغوط (LZMA-alone). يتركّب من التطبيق ومن الاختبار؛ `null` = الأصل مش متاح. */
    @Volatile
    var loader: (() -> ByteArray?)? = null

    @Volatile
    private var index: Map<String, List<Row>>? = null

    @Volatile
    private var failure: String? = null

    /** عدد الصفوف المقروءة فعلًا — يقيس التحميل، مش بيقدّره. */
    @Volatile
    var rows: Int = 0
        private set

    fun isLoaded(): Boolean = index != null

    /** سبب عدم التحميل بنص واحد، أو `null` لو محمّل. */
    fun failureReason(): String? = failure

    /**
     * وسم الكلمة في (سورة، آية). بيرجّع `null` لو الأصل مش محمّل أو الكلمة مش موجودة —
     * **مفيش تخمين ومفيش أقرب كلمة.**
     */
    fun tag(surah: Int, ayah: Int, word: String): Tag? {
        if (surah <= 0 || ayah <= 0) return null
        val idx = index ?: build() ?: return null
        val k = norm(word)
        if (k.isEmpty()) return null
        return idx[k]?.firstOrNull { it.surah == surah && it.ayah == ayah }?.tag
    }

    /**
     * تطبيع للمطابقة: نفس [Gharib.norm] **وزيادة عليه** علامات المصحف اللي مش في مداه
     * (`U+0653..U+065F`: مدّة/همزة فوق/تحت، و`U+0670` الألف الخنجرية اللي جواه أصلًا).
     * مقيس على المصحف كله: بلا الزيادة ٩٢٫٥٥٪ من الكلمات بتلاقي وسمها، وبالزيادة **٩٩٫٩٩٪**
     * (٧٧٬٤٢٤ من ٧٧٬٤٣٢؛ الـ٨ الباقية: بَعۡدَ ×٣ · مَا ×٢ · لَّوۡمَا · إِلۡ · يَاسِينَ).
     * الرموز المستقلة (زي ۞) مش كلمات ومش بتتلمس.
     */
    fun norm(s: String): String {
        val base = Gharib.norm(s)
        val b = StringBuilder(base.length)
        for (c in base) if (c.code !in 0x0653..0x065F) b.append(c)
        return b.toString()
    }

    /** كلمة قابلة للضغط: فيها حرف عربي واحد على الأقل. الرمز (۞) مش كلمة. */
    fun isWord(s: String): Boolean = norm(s).any { it in '\u0621'..'\u064A' }

    private fun build(): Map<String, List<Row>>? {
        index?.let { return it }
        synchronized(this) {
            index?.let { return it }
            val src = loader?.invoke()
            if (src == null) { failure = "loader-not-set"; return null }
            val decoded = when (val r = LazyData.decode(src)) {
                is LazyData.Result.Ok -> r.bytes
                is LazyData.Result.Bad -> { failure = r.reason; return null }
            }
            val map = HashMap<String, MutableList<Row>>(8192)
            var n = 0
            for (line in String(decoded, Charsets.UTF_8).lineSequence()) {
                if (line.isEmpty()) continue
                val f = line.split('\t')
                if (f.size < 4) continue
                val key = f[1].split(':')
                if (key.size != 3) continue
                val s = key[0].toIntOrNull() ?: continue
                val a = key[1].toIntOrNull() ?: continue
                val k = norm(f[0])
                if (k.isEmpty()) continue
                map.getOrPut(k) { ArrayList(2) }.add(Row(s, a, Tag(f[2], f[3], if (f.size > 4) f[4] else "")))
                n++
            }
            rows = n
            if (n == 0) { failure = "empty-asset"; return null }
            index = map
            return map
        }
    }
}
