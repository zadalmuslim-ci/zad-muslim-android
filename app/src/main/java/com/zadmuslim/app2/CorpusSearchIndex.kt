/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail
import zadcore.DisplayText

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import zadcore.LibFastRoute
import zadcore.SearchIndex
import zadcore.search.ArabicNorm
import zadcore.search.CorpusIndex
import zadcore.search.CorpusSearch
import zadcore.search.IndexBuilder
import zadcore.search.Paragraphs
import zadcore.search.SearchHit
import zadcore.search.SearchResult
import zadcore.search.Snippet

/**
 * فهرس البحث في كوربس المكتبة — البناء والاستعلام.
 *
 * **المسار الحقيقي (١٢ ديسمبر ٢٠٢٦): الفهرس المشحون أولًا، والمحرك اللي بيبني فهرسه على الجهاز بديل.**
 * الترتيب والقرار في [LibFastRoute] — نفس الدالة اللي بتتست على الـJVM — مش في الشاشة. المصدر اللي
 * اشتغل بيتسجل في [source]، وسبب البديل في [lastWhy]، والاتنين بيتعرضوا للمستخدم في [statusLine]
 * وبيتكتبوا في سجل الأخطاء: مفيش مسار خفي.
 *
 * المسار المشحون: [ZsiIndex] بيفتح `oi_search.idx` **مرة واحدة** من `filesDir` (بيفك ضغط الأصل أول مرة بس)،
 * و[ZsiBooks] بيحوّل مفتاح الفهرس (`olr5`) + رقم القسم لكتاب المكتبة وجزئه ونصه. النتيجة بتتحوّل لشكل
 * [SearchHit] اللي الشاشة بترسمه، فالشاشة ما اتغيرتش ولا سطر — لكن اللي بيرتّب النتايج بقى الفهرس.
 *
 * البديل (لما الأصل مش مشحون أو تالف): نفس المحرك القديم — فهرس في الذاكرة بسقف [BUDGET]، بيتبني على
 * خيط خلفي مرة واحدة، ونفس عيوبه المعروفة (top-3 ٨/٣٩ على gold الـ٣٩ مقابل ٣٢/٣٩ للفهرس).
 */
object CorpusSearchIndex {

    /** حالة البناء زي ما الشاشة بتعرضها. */
    sealed class State {
        object Idle : State()
        class Building(val books: Int, val total: Int, val paragraphs: Int) : State()
        class Ready(val paragraphs: Int, val terms: Int, val bytes: Long, val books: Int, val total: Int, val capped: Boolean) : State()
        class Failed(val reason: String) : State()
    }

    /**
     * 2026-12-13 (قرار محمد عبر main): سقف **ثابت ٣٢ ميجا**، مش مشتق من كومة الجهاز.
     * السبب: السقف المتغيّر كان بيوصل ١٦٠ ميجا على جهاز ٤ جيجا — يعني الجهاز الأكبر بياخد رام أكتر،
     * وده عكس المطلوب: رام أكبر معناها مساحة أكبر لبرامج تانية، مش شهية أكبر عندنا.
     * الفهرس نفسه على القرص، و٣٢ ميجا كافية لصفحة وقارئ.
     */
    val BUDGET: Long = 32L shl 20

    var state: State by mutableStateOf(State.Idle)
        private set

    /** أقل عدد نتايج من فهرس العناوين قبل ما نضمّ البحث الشامل — قرار الأب ١٢ ديسمبر. */
    const val THIN = 0

    /** `index` = الفهرس المشحون · `index+scan` = ضمّينا الشامل · `scan` = المحرك البديل بس. */
    @Volatile var source: String = "scan"
        private set

    /** ليه رحنا للبديل — للّوج وللشاشة، مش رقم مخفي. */
    @Volatile var lastWhy: String = ""
        private set

    /** وقت فتح الفهرس المشحون بالمللي (مرة واحدة). */
    @Volatile var openMs: Long = 0
        private set

    @Volatile private var index: CorpusIndex? = null
    @Volatile private var searcher: CorpusSearch? = null
    @Volatile private var zsi: SearchIndex? = null
    @Volatile private var books: List<OiBook> = emptyList()
    @Volatile private var oiIndexJs: String = ""
    @Volatile private var started = false
    @Volatile private var libRef: OiLib? = null
    @Volatile private var scanStarted = false

    /** صف نتيجة واحدة من المسار المشحون — بيتخزن عشان «افتح الموضع» يقرا نفس النص اللي المقتطف منه. */
    private class Slot(val book: Int, val volume: Int, val ordinal: Int, val key: String, val text: String)

    @Volatile private var slots: List<Slot> = emptyList()
    @Volatile private var slotNames: List<String> = emptyList()
    @Volatile private var slotKeys: List<String> = emptyList()

    /** آخر الأجزاء اللي اتقرأت للمقتطفات: ٦ أجزاء كفاية لعرض نتيجة واحدة. */
    private val sectionCache = object : LinkedHashMap<Long, List<BookSection>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, List<BookSection>>) = size > 6
    }

    /** بيبدأ مرة واحدة، وبيرجع فورًا. [lib] و[oiIndexJs] من شاشة المكتبة. */
    /**
     * 2026-12-21: الشاشة كانت بتعرض «أقرب نص» ومبتناديش محرك الجواب أصلًا، والبوابة كانت بتختبر
     * `zadcore.AnswerEngine` على مسار تاني — نفس عيب «المنطق مكرر مرتين». الدالة دي بتعرض نفس
     * الفهرس اللي `AnswerEngine.ask` بيدوّر فيه، عشان الشاشة والبوابة يشوفوا نفس الحاجة.
     */
    fun searchIndex(): SearchIndex? = zsi

    /** تصنيف الكتاب (`cat`) من الكتالوج المشحون — `AnswerEngine` بيستبعد كتب اللغة من الجواب. */
    fun catOf(key: String): String? = books.firstOrNull { it.key == key }?.cat

    fun ensure(lib: OiLib?, oiIndexJs: String) {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
            if (lib != null) { books = lib.books; libRef = lib }
            this.oiIndexJs = oiIndexJs
            Thread({ boot(lib, oiIndexJs) }, "corpus-index").also { it.isDaemon = true; it.priority = Thread.MIN_PRIORITY }.start()
        }
    }

    /** الفهرس المشحون لو موجود، وإلا الفهرس البديل. أي خطأ بيوقف بحالة مقروءة، مش بيوقع الشاشة. */
    private fun boot(lib: OiLib?, js: String) {
        val opened = try { ZsiIndex.open() } catch (e: Throwable) {
            ErrLog.log("corpus.open", e.javaClass.simpleName + ": " + (e.message ?: ""))
            null
        }
        if (opened != null) {
            zsi = opened.index
            openMs = opened.ms
            source = "index"
            lastWhy = ""
            try { ZsiBooks.ensure(lib, js) } catch (e: Throwable) {
                // 2026-12-14: لو الكتالوج ماتوصّلش، كل مفتاح بيبقى غير قابل للفتح والبحث بيعد نتايج مش مفتوحة.
                ErrLog.log("corpus.books", e.javaClass.simpleName)
                ReadFail.fail("corpus.books", "ZsiBooks.ensure", e.javaClass.simpleName)
            }
            // 2026-12-14 (فقدان بيانات): جدول المفاتيح مش مقروء ⇒ كل مفتاح هيبان «مش في الحزمة»،
            // والفهرس السليم هيترفض باتهام الانحراف. الحقيقة أن الجدول هو اللي مش مقروء.
            val keysTableFault = ZsiBooks.tableFault()
            if (keysTableFault != null) {
                ErrLog.log("corpus.mismatch", "keys table unreadable: " + keysTableFault)
                zsi = null
                lastWhy = "keys-table-unreadable:" + keysTableFault.take(48)
                source = "scan"
                // `ix` لسه ماتعرّفش فوق (بيتعرف بعد الحارس ده)، فالغلق على الفهرس اللي اتفتح مباشرة.
                try { opened.index.close() } catch (e: Throwable) { ErrLog.log("corpus.close", "close failed: " + e.javaClass.simpleName) }
                build(lib)
                return
            }
            val ix = opened.index
            // حارس الانحراف: فهرس مبني على مجموعة محتوى غير اللي جدول المفاتيح بيتكلم عنها
            // (المجموعة اتغيرت والفهرس القديم فضل في الأصول) ⇒ البديل، والسبب متسجل.
            // كل مفتاح في الفهرس لازم الحزمة تكون شايفاه. مفتاح في الفهرس مش في الحزمة = وعد بنتيجة
            // ما تتفتحش. بنرفض الفهرس بصوت عالي (لوج + lastWhy للمستخدم) بدل ما نسكته.
            var noFile = 0
            var keyFaults = 0
            for (b in 0 until ix.bookCount()) {
                val k = try { ix.bookKeyAt(b) } catch (e: Throwable) {
                    // 2026-12-14: مفتاح كتاب مش مقروء كان بيتحوّل لـ«كتاب فاضي» ويتخطّى،
                    // فالفهرس بيفضل مقبول ونتايج الكتاب ده بتختفي بلا رقم.
                    keyFaults++
                    ReadFail.fail("corpus.bookkey", "book " + b, e.javaClass.simpleName)
                    ""
                }
                if (k.isEmpty()) continue
                if (!ZsiBooks.hasFile(k)) {
                    noFile++
                    if (noFile <= 5) ErrLog.log("corpus.key", "index key not in pack: " + k)
                }
            }
            // ومفتاح ملفه موجود ومش في الكتالوج = وعد بنتيجة المستخدم ما يقدرش يفتحها من المكتبة.
            var noCat = 0
            for (b in 0 until ix.bookCount()) {
                val k = try { ix.bookKeyAt(b) } catch (e: Throwable) {
                    keyFaults++
                    ReadFail.fail("corpus.bookkey", "book " + b, e.javaClass.simpleName)
                    ""
                }
                if (k.isEmpty()) continue
                if (!ZsiBooks.inCatalogue(k)) {
                    noCat++
                    if (noCat <= 5) ErrLog.log("corpus.key", "index key not in catalogue: " + k)
                }
            }
            if (noCat > 0) {
                ErrLog.log("corpus.mismatch", "index keys not openable from catalogue = " + noCat)
                zsi = null
                lastWhy = "index-key-not-in-catalogue:" + noCat
                source = "scan"
                // OK_SWALLOWED: إغلاق الفهرس اللي اترفض — مفيش حاجة بتضيع للمستخدم: الفهرس مترفوض بالفعل،
                // والبديل بيتبنى بعده في نفس الدالة، والسبب الحقيقي بتاع الرفض متسجّل قبله في lastWhy.
                try { ix.close() } catch (e: Throwable) { ErrLog.log("corpus.close", "close failed: " + e.javaClass.simpleName) }
                build(lib)
                return
            }
            if (noFile > 0) {
                ErrLog.log("corpus.mismatch", "index keys with no file in pack = " + noFile)
                zsi = null
                lastWhy = "index-key-not-in-pack:" + noFile
                source = "scan"
                try { ix.close() } catch (e: Throwable) { ErrLog.log("corpus.close", "close failed: " + e.javaClass.simpleName) }
                build(lib)
                return
            }
            val want = try { ZsiBooks.tableKeyCount() } catch (e: Throwable) { 0 }
            if (want > 0 && ix.bookCount() != want) {
                ErrLog.log("corpus.mismatch", "index books=" + ix.bookCount() + " table keys=" + want)
                zsi = null
                lastWhy = "index-mismatch:" + ix.bookCount() + "/" + want
                source = "scan"
                try { ix.close() } catch (e: Throwable) { ErrLog.log("corpus.close", "close failed: " + e.javaClass.simpleName) }
                build(lib)
                return
            }
            // الفهرس اتقبل، بس مفاتيح كتب مش مقروءة — نتايجها ناقصة، والرقم بيتقال.
            if (keyFaults > 0) {
                ErrLog.log("corpus.mismatch", "index book keys unreadable = " + keyFaults)
                lastWhy = "index-key-unreadable:" + keyFaults
            }
            state = State.Ready(ix.docCount, ix.termCount, opened.bytes, ix.bookCount(), lib?.books?.size ?: 0, false)
            return
        }
        // 2026-12-14: السبب الحقيقي من مسارات الفتح بيتحط جنب «no-shipped-index»، مش يتبلع تحته.
        lastWhy = "no-shipped-index" + (ZsiIndex.lastFault?.let { ":" + it.take(48) } ?: "")
        source = "scan"
        build(lib)
    }

    /** البديل: بناء فهرس في الذاكرة من الحزمة (المسار القديم زي ما هو). */
    private fun build(lib: OiLib?) {
        if (lib == null) { state = State.Failed("فهرس المكتبة مش متاح"); return }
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

    /** بحث واحد. بيرجع `null` لو مفيش أي محرك جاهز لسه. */
    /**
     * الفهرس المشحون المفتوح — للمحرّكات اللي فوقه ([zadcore.AnswerEngine]).
     * ٢١ ديسمبر ٢٠٢٦: الباب الوحيد لفتح الفهرس، عشان الجواب والنتايج ما يبقوش مصدرين للحقيقة.
     */
    fun shippedIndex(): SearchIndex? = zsi

    /** نص مستند بالكتاب ورقمه من الحزمة — نفس اللي الفهرس قصده، مش رقم مقرّب. */
    fun resolveDoc(key: String, ordinal: Int): LibSearch.Doc? = try {
        ZsiBooks.doc(key, ordinal)
    } catch (e: Throwable) {
        ErrLog.log("corpus.resolve", e.javaClass.simpleName)
        null
    }

    fun search(query: String, limit: Int = 40): SearchResult? {
        lastQueryFault = null
        Footnotes.dropped = 0
        if (query.trim().length < 2) return null
        val ix = zsi
        if (ix != null) {
            val t0 = System.nanoTime()
            val out = try {
                // الفهرس أولًا، والبديل بيتنادى جوّه [LibFastRoute] **بس لما الفهرس يرجّع صفر**
                // (أو يفشل) — القياس على ٤٥ سؤال أثبت إن البديل ما بيضيفش ولا سؤال بينما بيضيف ٦ مللي
                // للوسيط، فاتشال من مسار «نتايج قليلة» وساب شبكة أمان للشاشة الفاضية بس.
                LibFastRoute.search(ix, query, limit, ZsiBooks::doc, THIN) { scanQuery(query, limit) }
            } catch (e: Throwable) {
                ErrLog.log("search.index", "query failed: " + e.javaClass.simpleName + " — " + e.message)
                lastQueryFault = e.javaClass.simpleName + (e.message?.let { ": " + it.take(120) } ?: "")
                null
            } ?: return null
            val ms = (System.nanoTime() - t0) / 1_000_000
            val fb = out.fallback as? SearchResult
            when (out.source) {
                "index" -> { source = "index"; lastWhy = ""; return fromRows(query, out.rows, ms) }
                "index+scan" -> {
                    val base = fromRows(query, out.rows, ms)
                    if (fb != null && fb.hits.isNotEmpty()) {
                        source = "index+scan"
                        lastWhy = out.why
                        return merge(base, fb, limit)
                    }
                    startScan()
                    source = "index"
                    lastWhy = out.why
                    return base
                }
                else -> {
                    // الفهرس رجّع صفر أو فشل: البديل لو مبني، وإلا بنبدأ نبنيه ونقول الحقيقة.
                    source = "scan"
                    lastWhy = out.why
                    if (fb != null) return fb
                    startScan()
                    val terms = ArabicNorm.terms(query)
                    return SearchResult(0, emptyList(), false, terms, emptyList(), ms, false)
                }
            }
        }
        val s = searcher ?: return null
        return try {
            val r = s.search(query, limit) { doc -> textOf(doc) }
            lastQueryFault = null
            source = "scan"
            // 2026-12-13: نفس عيب الوسوم الخام اللي اتصلّح في fromRows — المسار البديل كان لسه بيرجّع
            // مقتطفات فيها {{صل}} من غير تفكيك. التحويل هنا كمان، مش في الشاشة.
            resolveSnippets(r)
        } catch (e: Throwable) {
            ErrLog.log("search.run", "query failed: " + e.javaClass.simpleName + " — " + e.message)
            lastQueryFault = e.javaClass.simpleName + (e.message?.let { ": " + it.take(120) } ?: "")
            null
        }
    }

    /** بحث في المحرك البديل لو مبني خلاص؛ `null` لو لسه. */
    private fun scanQuery(query: String, limit: Int): SearchResult? {
        val s = searcher ?: return null
        return try { resolveSnippets(s.search(query, limit) { doc -> textOf(doc) }) } catch (e: Throwable) {
            // 2026-12-14: المسار البديل لمّا يقع كان بيرجّع `null` والشاشة بتقول «مفيش نتايج».
            // `lastQueryFault` هو السطر اللي الشاشة بتعرضه، فالسبب بيتحط فيه.
            lastQueryFault = ReadFail.fail("search.scan", query.take(40), e.javaClass.simpleName)
            null
        }
    }

    /** مقتطفات المسار البديل بتتفكّ بنفس Markers اللي القارئ بيستخدمه. مفيش نص بيتغيّر في المصدر. */
    private fun resolveSnippets(r: SearchResult): SearchResult {
        if (r.hits.none { it.snippet.contains("{{") }) return r
        return SearchResult(
            r.total,
            r.hits.map { h ->
                SearchHit(h.doc, h.score, h.book, h.volume, h.section, h.line, h.start, h.end,
                    h.words, h.matched, Markers.resolve(h.snippet), h.ranges)
            },
            r.partial, r.terms, r.missing, r.ms, r.indexCapped,
        )
    }

    /** يبني البديل في الخلفية مرة واحدة — بيتنادى بس لما فهرس العناوين يرجّع أقل من [THIN]. */
    private fun startScan() {
        val l = libRef ?: return
        synchronized(this) {
            if (scanStarted) return
            scanStarted = true
        }
        Thread({ build(l) }, "corpus-scan").also { it.isDaemon = true; it.priority = Thread.MIN_PRIORITY }.start()
    }

    /**
     * ضمّ نتايج الشامل بعد نتايج الفهرس، بلا تكرار. أرقام كتب الشامل بتتزح لقايمة أسماء منفصلة
     * عشان [bookName] ما تخلطش اسم كتاب الفهرس باسم كتاب الشامل.
     */
    private fun merge(base: SearchResult, extra: SearchResult, limit: Int): SearchResult {
        val names = ArrayList<String>(slotNames)
        val keys = ArrayList<String>(slotKeys)
        val seen = HashSet<String>(base.hits.size * 2)
        for (h in base.hits) seen.add(bookName(h.book) + "|" + h.volume + "|" + h.section)
        val out = ArrayList<SearchHit>(base.hits)
        for (h in extra.hits) {
            if (out.size >= limit) break
            val nm = books.getOrNull(h.book)?.name ?: "كتاب"
            val kk = books.getOrNull(h.book)?.key ?: ""
            if (!seen.add(nm + "|" + h.volume + "|" + h.section)) continue
            var bi = names.indexOf(nm)
            if (bi < 0) { names.add(nm); keys.add(kk); bi = names.size - 1 }
            out.add(
                SearchHit(h.doc, h.score, bi, h.volume, h.section, h.line, h.start, h.end, h.words, h.matched, h.snippet, h.ranges)
            )
        }
        slotNames = names
        slotKeys = keys
        return SearchResult(out.size, out, base.partial || extra.partial, base.terms, extra.missing, base.ms + extra.ms, base.indexCapped || extra.indexCapped)
    }

    /** صفوف الفهرس المشحون → نفس شكل النتيجة اللي الشاشة بترسمه. */
    private fun fromRows(query: String, rows: List<zadcore.LibFastRows.Row>, ms: Long): SearchResult {
        val terms = ArabicNorm.terms(query)
        val names = ArrayList<String>(4)
        val keys = ArrayList<String>(4)
        val sl = ArrayList<Slot>(rows.size)
        val hits = ArrayList<SearchHit>(rows.size)
        for (r in rows) {
            var bi = keys.indexOf(r.bookKey)
            if (bi < 0) { keys.add(r.bookKey); names.add(ZsiBooks.name(r.bookKey)); bi = keys.size - 1 }
            val text = ZsiBooks.lines(r.bookKey, r.ordinal, r.title)?.firstOrNull()
            // 2026-12-13 (عيب مقيس على المسلَّم): ٧٢٨ وسم `{{صل}}` في `qis.js` (٥٣٨) و`arbaeen_sharh.js` (١٨٦)
            // كانوا بيوصلوا للمستخدم **خام** في نتائج البحث. القارئ سليم لأنه بيمرّ على `Markers`،
            // ومسار البحث ما كانش. التحويل هنا **قبل** `Snippet` عشان التمييز (ranges) يتحسب على
            // النص اللي المستخدم هيشوفه، مش على نص فيه وسوم.
            val body = Markers.resolve(DisplayText.of(text ?: r.snippet))
            val sn = Snippet.of(body, terms)
            // 2026-12-12: نتيجة جوّه حاشية محقق مش نتيجة. الفهرس المشحون فيه الحواشي خلاص، فالفلترة
            // وقت النتيجة، و**بتتعدّ**: المستخدم بيشوف «اتشال ٧ نتايج جوّه حواشي المحقق» مش ٤٣ كأنهم كل حاجة.
            if (Footnotes.inNote(r.bookKey, ZsiBooks.volume(r.bookKey), r.ordinal, sn.ranges)) { Footnotes.dropped++; continue }
            val slot = Slot(bi, ZsiBooks.volume(r.bookKey), r.ordinal, r.bookKey, body)
            sl.add(slot)
            hits.add(
                SearchHit(
                    // line = رقم القسم: الكارت بيقول «الفقرة ٣٣» بدل «الفقرة ١» في كل نتيجة.
                    // شاشة الموضع بتعمل coerce على طول السطور، فمفيش قراءة بره المدى.
                    sl.size - 1, r.score, bi, slot.volume, r.ordinal, r.ordinal,
                    0, body.length, 0, r.matched, sn.text, sn.ranges,
                )
            )
        }
        slots = sl
        slotNames = names
        slotKeys = keys
        val partial = hits.isNotEmpty() && hits.any { it.matched < terms.size }
        return SearchResult(hits.size, hits, partial, terms, emptyList(), ms, false)
    }

    /**
     * 2026-12-11: «قايمة فاضية» كانت بتتعرض للمستخدم كـ«مفيش نتايج»، والفرق بين «دورت ومفيش» و«البحث وقع»
     * كان بيضيع. السبب اللي التطبيق مسجّله في آخر استعلام — null يعني الاستعلام الأخير ما وقعش.
     */
    @Volatile var lastQueryFault: String? = null
        private set

    /** الحالة اللي الشاشة بتعرضها من (فشل الاستعلام، عدد النتايج). */
    enum class QueryState { BROKEN, IDLE, EMPTY, HITS }

    fun queryState(fault: String?, total: Int?): QueryState = when {
        fault != null -> QueryState.BROKEN
        total == null -> QueryState.IDLE
        total == 0 -> QueryState.EMPTY
        else -> QueryState.HITS
    }

    /** اسم الكتاب لرقم الفقرة: من الفهرس المشحون لو الصف منه، وإلا من فهرس الجهاز. */
    /**
     * اسم الكتاب وعنوان القسم لنتيجة — للشاشات اللي بتعرض مصدر النتيجة.
     *
     * SearchHit.section رقم قسم مش عنوان، وbook رقم خانة مش مفتاح. الشاشة اللي بتعرض
     * «الكتاب · القسم» محتاجة الاتنين بالاسم، والتحويل هنا مرة واحدة بدل ما يتكرر في كل شاشة.
     */
    fun hitBookName(h: zadcore.search.SearchHit): String = slotNames.getOrNull(h.book) ?: ""

    fun hitTitle(h: zadcore.search.SearchHit): String {
        val key = slotKeys.getOrNull(h.book) ?: return ""
        // 2026-12-13: العنوان بييجي من نص الفهرس المشحون، والوسوم فيه ممكن توصل للشاشة خام.
        return try { Markers.resolve(ZsiBooks.entry(key)?.parts?.getOrNull(h.section)?.title ?: "") } catch (e: Throwable) {
            // عنوان مش مقروء ⇒ الصف بيتعرض بلا عنوان. مش هحترجّع عنوان مخترع — بس لازم يتعدّ.
            ReadFail.fail("corpus.title", key + " #" + h.section, e.javaClass.simpleName)
            ""
        }
    }

    fun bookName(book: Int): String =
        slotNames.getOrNull(book) ?: books.getOrNull(book)?.name ?: "كتاب"

    fun bookKey(book: Int): String =
        slotKeys.getOrNull(book) ?: books.getOrNull(book)?.key ?: ""

    /** نص القسم اللي الصف ده جاي منه — نفس النص اللي المقتطف اتاخد منه. */
    fun textOf(doc: Int): CharSequence? {
        val s = slots.getOrNull(doc)
        if (s != null) return s.text
        val idx = index ?: return null
        val sec = sectionAt(doc) ?: return null
        val a = idx.start(doc)
        val b = a + idx.length(doc)
        if (a < 0 || b > sec.text.length || b <= a) return null
        return sec.text.substring(a, b)
    }

    /** فقرات الفصل (سطوره زي ما القارئ بيعرضها) — لعرض الموضع في سياقه. */
    fun sectionLines(doc: Int): List<String>? {
        val s = slots.getOrNull(doc)
        if (s != null) return ZsiBooks.lines(s.key, s.ordinal)
        val sec = sectionAt(doc) ?: return null
        return sec.text.split("\n").map { DisplayText.of(it) }
    }

    /** الفصل اللي فيه الفقرة، من الحزمة (بذاكرة ٦ أجزاء) — للمسار البديل. */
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

    /** سطر الحالة اللي الشاشة بتطبعه: أرقام مقيسة من البناء/الفتح، ومصدر النتايج، مش وعود. */
    /**
     * كلمات السؤال اللي مش في الكتب خالص (`docFreq = 0` في الفهرس).
     *
     * السبب: المستخدم بيسأل بعامية («إيه اللي بيحصل للميت في القبر؟») وفيه كلمة زي «بيحصل» مش في
     * المتون نهائيًا. البحث بيرميها ويكمّل بالباقي، فبيرجّع قسم بيطابق «الميت + القبر» ومعناه غلط
     * («الاستغفار عند القبر» لسؤال عن عذاب القبر). الشاشة لازم تقول للمستخدم إن الكلمة مش موجودة
     * بدل ما تسيبه يثق في نتيجة مبنية على نص السؤال.
     *
     * المقيس على ١٠ أسئلة عامية (1a16918): «بيحصل» = ٠ · «مين» = ٠ · «اللي» = ١٨.
     * @return الكلمات الناقصة بترتيبها في السؤال؛ فاضية لو الفهرس مش محمّل أو كل الكلمات موجودة.
     */
    /**
     * سؤال عددي («كم غزوة…؟» · «كام ركعة…؟») — الكتب بتحكي مش بتعدّ.
     * البحث بيرجّع أقرب قسم سردي، والمستخدم بيقراه كإجابة على سؤال رقمي. المقيس: «كم غزوة غزاها النبي؟»
     * رجّع «غزوة السويق…» — قسم صحيح في موضوعه، غلط كإجابة.
     * الشاشة بتقول «الكتب مش بتعدّ» بدل ما تعرض نتيجة مضلّلة.
     */
    /**
     * عنوان النتيجة مش بيغطي السؤال: أقرب حاجة متاحة مش إجابة.
     *
     * المقيس على ٣٠ سؤالًا: تغطية أقل من نص كلمات السؤال ماحصلتش ولا مرة في إجابة صح، وحصلت في
     * ٣ إجابات غلط («معنى الشرك» · «نواقض الإسلام» · «شروط الوضوء»). فالحد ده آمن.
     * ومش كل غلط بيتكشف كده: «حديث عن النية» غطّى ٣ من ٣ وبرضه غلط — التغطية مش مقياس معنى.
     */
    fun weakTitle(): Boolean {
        val c = zadcore.LibFastRows.lastTopCover
        val n = zadcore.LibFastRows.lastTermCount
        return c >= 0 && n > 0 && c * 2 < n
    }

    fun isCountQuestion(query: String): Boolean {
        val q = query.trim()
        return q.startsWith("كم ") || q.startsWith("كام ") || q.startsWith("كم من") ||
            q.contains(" كام ") || q.contains(" كم ")
    }

    fun unknownTerms(query: String): List<String> {
        val ix = zsi ?: return emptyList()
        return try {
            // 2026-12-14 (G620): نفس التطبيع اللي بيتبحث بيه فوق (٢٦٢ · ٣٣٩) — كان `SearchNorm` هنا
            // و`ArabicNorm` هناك، فالكلمة الواحدة تتطبّع بشكلين في نفس الملف: البحث يلاقيها و«مش في الفهرس»
            // يقول عليها مش موجودة. الألف الخنجرية كانت الفرق (٢٬٩٨١ كلمة مقيسة بـ`tools/norm_parity_measure.py`).
            ArabicNorm.terms(query).filter { ix.docFreq(it) <= 0 }
        } catch (e: Throwable) {
            // قائمة «كلمات مش موجودة» فاضية معناها «كل الكلمات موجودة» — وده استنتاج غلط من فشل قراءة.
            ReadFail.fail("search.unknown", query.take(40), e.javaClass.simpleName)
            emptyList()
        }
    }

    fun statusLine(): String = when (val s = state) {
        is State.Idle -> "الفهرس لسه ما اتبناش"
        is State.Building -> "بجهّز فهرس الكتب: ${ar(s.books)}/${ar(s.total)} كتابًا · ${ar(s.paragraphs)} فقرة"
        is State.Ready -> {
            val mb = "%.0f".format(java.util.Locale.US, s.bytes / 1048576.0)
            if (source == "index+scan") {
                "الفهرس المشحون + البحث الشامل: ${ar(s.books)} كتابًا · ${ar(s.paragraphs)} قسمًا · ${ar(s.terms)} كلمة · ${ar(mb)} م.ب"
            } else if (source == "index") {
                "الفهرس المشحون: ${ar(s.books)} كتابًا · ${ar(s.paragraphs)} قسمًا · ${ar(s.terms)} كلمة · ${ar(mb)} م.ب · اتفتح ${ar(ZsiIndex.opens)} مرة" +
                    // 2026-12-14: ناقص في الفهرس المشحون لازم يتقال حتّى وهو مستخدم؛ قبل كده كان بيتعرض في مسار البديل بس.
                    (if (lastWhy.isEmpty()) "" else " · النتايج ناقصة ($lastWhy)")
            } else {
                "الفهرس: ${ar(s.books)}/${ar(s.total)} كتابًا · ${ar(s.paragraphs)} فقرة · ${ar(s.terms)} كلمة · ${ar(mb)} م.ب" +
                    (if (s.capped) " (وقف عند سقف الذاكرة)" else "") +
                    (if (lastWhy.isEmpty()) "" else " · بديل ($lastWhy)")
            }
        }
        is State.Failed -> "تعذّر بناء فهرس الكتب: " + s.reason
    }
}
