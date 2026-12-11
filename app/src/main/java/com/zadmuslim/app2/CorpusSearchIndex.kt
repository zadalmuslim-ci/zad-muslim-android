/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import zadcore.search.ArabicNorm
import zadcore.search.CorpusIndex
import zadcore.search.CorpusSearch
import zadcore.search.IndexBuilder
import zadcore.search.Paragraphs
import zadcore.search.SearchResult

/**
 * فهرس البحث في كوربس المكتبة (٣١٦ كتابًا) — البناء والاستعلام.
 *
 * الفهرس بيتبني **من الحزمة نفسها** (مدخلات `data/oi_lz` في الحزمة عبر [zpk.ZpkReader] جوّه [BookPack])، مش من نسخة
 * تانية من النص: نفس الملف اللي القارئ بيفتحه، فالنتيجة بتشاور على فقرة موجودة فعلًا.
 *
 * ثلاث حقائق مبنية هنا، وكلها مقيسة مش موعودة:
 *  ١. **الذاكرة محدودة**: سقف [BUDGET] (ربع كومة التطبيق) — الباني بيقف عنده و[Cov.capped] بيبقى true،
 *     والشاشة بتقول كام كتاب اتفهرس. الفهرس اللي ما بيخلصش أحسن من تطبيق بيتقفل.
 *  ٢. **مفيش نص محفوظ**: الفهرس بيحفظ مكان الفقرة بس (كتاب/جزء/فصل/سطر/بداية/طول)، والمقتطف بيتقرأ
 *     من الحزمة وقت العرض عبر [textOf] بذاكرة صغيرة لآخر الأجزاء المقروءة.
 *  ٣. **البناء على خيط خلفي مرة واحدة**: الشاشة بتقرأ الحالة ([state]) وتترسم، والبناء بيكمّل لوحده.
 */
object CorpusSearchIndex {

    /** حالة البناء زي ما الشاشة بتعرضها. */
    sealed class State {
        object Idle : State()
        class Building(val books: Int, val total: Int, val paragraphs: Int) : State()
        class Ready(val paragraphs: Int, val terms: Int, val bytes: Long, val books: Int, val total: Int, val capped: Boolean) : State()
        class Failed(val reason: String) : State()
    }

    /** سقف ذاكرة الفهرس: ثلث كومة الجهاز، بين ٣٢ و١٦٠ ميجا. الفهرس ما بياخدش التطبيق معاه. */
    val BUDGET: Long = (Runtime.getRuntime().maxMemory() / 3).coerceIn(32L shl 20, 160L shl 20)

    var state: State by mutableStateOf(State.Idle)
        private set

    @Volatile private var index: CorpusIndex? = null
    @Volatile private var searcher: CorpusSearch? = null
    @Volatile private var books: List<OiBook> = emptyList()
    @Volatile private var oiIndexJs: String = ""
    @Volatile private var started = false

    /** آخر الأجزاء اللي اتقرأت للمقتطفات: ٦ أجزاء كفاية لعرض نتيجة واحدة، وبتمنع إعادة فك ضغط لكل نتيجة. */
    private val sectionCache = object : LinkedHashMap<Long, List<BookSection>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, List<BookSection>>) = size > 6
    }

    /** بيبدأ البناء مرة واحدة، وبيرجع فورًا. [lib] و[oiIndexJs] من شاشة المكتبة. */
    fun ensure(lib: OiLib?, oiIndexJs: String) {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
            if (lib == null) { state = State.Failed("فهرس المكتبة مش متاح"); return }
            books = lib.books
            this.oiIndexJs = oiIndexJs
            Thread({ build(lib) }, "corpus-index").also { it.isDaemon = true; it.priority = Thread.MIN_PRIORITY }.start()
        }
    }

    /** البناء الفعلي. أي خطأ بيوقف الفهرس بحالة مقروءة، مش بيوقع الشاشة. */
    private fun build(lib: OiLib) {
        try {
            val builder = IndexBuilder(BUDGET)
            val total = lib.books.size
            var done = 0
            for (b in lib.books) {
                if (builder.capped) break
                val vols = try {
                    if (b.src == "direct") Direct.volumes(b) else Oi.volumes(b, oiIndexJs)
                } catch (e: Exception) {
                    // كتاب مش بيتحمّل = صفر نتايج منه في البحث، وكان بيعدّي بـ`continue` بلا أثر.
                    ErrLog.log("SEARCH", "volumes failed for " + b.toString() + ": " + e.javaClass.simpleName)
                    null
                } ?: continue
                for (v in vols) {
                    if (builder.capped) break
                    val secs = try {
                        if (b.src == "direct") Direct.sections(b, v) else Oi.sections(b, v.id)
                    } catch (e: Exception) {
                        // مجلد مش بيتقرأ = قسم كامل غايب من البحث بلا أثر.
                        ErrLog.log("SEARCH", "sections failed for volume " + v.id + ": " + e.javaClass.simpleName)
                        null
                    } ?: continue
                    for ((si, s) in secs.withIndex()) {
                        if (s.text.isEmpty()) continue
                        val chunks = Paragraphs.split(s.text)
                        for (c in chunks) {
                            val norm = ArabicNorm.normalize(s.text, c.start, c.end)
                            if (norm.isEmpty()) continue
                            builder.add(done, v.id, si, c.line, c.start, c.end, norm)
                        }
                    }
                }
                done++
                state = State.Building(done, total, builder.docCount())
            }
            val idx = builder.build()
            index = idx
            searcher = CorpusSearch(idx)
            state = State.Ready(idx.docCount, idx.termCount(), idx.bytes(), done, total, idx.capped)
        } catch (e: Throwable) {
            state = State.Failed(e.javaClass.simpleName + ": " + (e.message ?: "").take(80))
        }
    }

    /** بحث واحد على الفهرس. بيرجع `null` لو الفهرس لسه ما اتبناش. */
    fun search(query: String, limit: Int = 40): SearchResult? {
        lastQueryFault = null
        val s = searcher ?: return null
        if (query.trim().length < 2) return null
        return try {
            val r = s.search(query, limit) { doc -> textOf(doc) }
            lastQueryFault = null
            r
        } catch (e: Throwable) {
            ErrLog.log("search.run", "query failed: " + e.javaClass.simpleName + " — " + e.message)
            lastQueryFault = e.javaClass.simpleName + (e.message?.let { ": " + it.take(120) } ?: "")
            null
        }
    }

    /**
     * 2026-12-11: «قايمة فاضية» كانت بتتعرض للمستخدم كـ«مفيش نتايج»، والفرق بين «دورت ومفيش» و«البحث وقع»
     * كان بيضيع. السبب اللي التطبيق مسجّله في آخر استعلام — null يعني الاستعلام الأخير ما وقعش.
     */
    @Volatile var lastQueryFault: String? = null
        private set

    /** الحالة اللي الشاشة بتعرضها من (فشل الاستعلام، عدد النتايج). مفصولة عن Compose عشان تتقاس بتست. */
    enum class QueryState { BROKEN, IDLE, EMPTY, HITS }

    fun queryState(fault: String?, total: Int?): QueryState = when {
        fault != null -> QueryState.BROKEN
        total == null -> QueryState.IDLE
        total == 0 -> QueryState.EMPTY
        else -> QueryState.HITS
    }

    /** اسم الكتاب لرقم الفقرة (رقم الفهرس جوه [books] اللي اتبنى عليه). */
    fun bookName(book: Int): String = books.getOrNull(book)?.name ?: "كتاب"

    fun bookKey(book: Int): String = books.getOrNull(book)?.key ?: ""

    /**
     * نص الفقرة الأصلية (بتشكيلها) لرقم الفقرة في الفهرس. بيتقرأ من الحزمة وقت الحاجة، وبذاكرة ٦ أجزاء.
     * `null` لو الجزء ما اتقراش (حزمة مش مستوردة) — النتيجة بتتخطى بدل ما تعرض نص مقطوع.
     */
    fun textOf(doc: Int): CharSequence? {
        val idx = index ?: return null
        val s = sectionAt(doc) ?: return null
        val a = idx.start(doc)
        val b = a + idx.length(doc)
        if (a < 0 || b > s.text.length || b <= a) return null
        return s.text.substring(a, b)
    }

    /** فقرات الفصل (سطوره زي ما القارئ بيعرضها) لرقم فقرة في الفهرس — لعرض الموضع في سياقه. */
    fun sectionLines(doc: Int): List<String>? {
        val sec = sectionAt(doc) ?: return null
        return sec.text.split("\n")
    }

    /** الفصل اللي فيه الفقرة، من الحزمة (بذاكرة ٦ أجزاء). */
    private fun sectionAt(doc: Int): BookSection? {
        val idx = index ?: return null
        val book = idx.book(doc)
        val vol = idx.volume(doc)
        val key = (book.toLong() shl 8) or vol.toLong()
        var secs = synchronized(sectionCache) { sectionCache[key] }
        if (secs == null) {
            val b = books.getOrNull(book) ?: return null
            secs = try {
                if (b.src == "direct") Direct.sections(b, BookVolume(vol, "", emptyList())) else Oi.sections(b, vol)
            } catch (e: Exception) { ErrLog.log("search.sections", "book " + book + " volume " + vol + " failed: " + e.javaClass.simpleName); null } ?: return null
            synchronized(sectionCache) { sectionCache[key] = secs }
        }
        return secs.getOrNull(idx.section(doc))
    }

    /** سطر الحالة اللي الشاشة بتطبعه: أرقام مقيسة من البناء، مش وعود. */
    fun statusLine(): String = when (val s = state) {
        is State.Idle -> "الفهرس لسه ما اتبناش"
        is State.Building -> "بجهّز فهرس الكتب: ${ar(s.books)}/${ar(s.total)} كتابًا · ${ar(s.paragraphs)} فقرة"
        is State.Ready -> {
            val mb = (s.bytes / 1048576.0)
            val mem = "%.0f".format(java.util.Locale.US, mb)
            "الفهرس: ${ar(s.books)}/${ar(s.total)} كتابًا · ${ar(s.paragraphs)} فقرة · ${ar(s.terms)} كلمة · ${ar(mem)} م.ب" +
                if (s.capped) " (وقف عند سقف الذاكرة)" else ""
        }
        is State.Failed -> "تعذّر بناء فهرس الكتب: " + s.reason
    }
}
