/* © زاد المسلم · 2026 */
package zadcore

import kotlin.math.ln

/**
 * صفوف عرض من فهرس ZSI1 — الطبقة اللي الشاشة بترسمها، بدل ما تتعامل مع `SearchHit` الداخلي.
 *
 * الفرق المهم عن `CorpusSearchIndex`: هنا **مفيش رقم فقرة في فهرس الجهاز**. كل صف بيحمل
 * `bookKey` + `ordinal`، والفتح بيتم بيهم عن طريق [section] — نفس الـ`resolve` اللي بيجيب النص
 * من الحزمة. كده الشاشة تقدر تفتح القسم اللي الفهرس قصده بالظبط، مش رقم مقرّب.
 *
 * أي فشل (فهرس مش موجود · تالف · استعلام فاضي) بيرجّع قايمة فاضية **مش استثناء**: الشاشة
 * بعدها تكمّل بـ`CorpusSearchIndex` (المسار البديل)، ومفيش حالة بتطلع فيها شاشة فاضية.
 */
/**
 * معجم مرادفات البحث: لفظ المستخدم مقابل اللفظ اللي الكتب بتستخدمه.
 *
 * مش جدول إجابات. كل صف قاعدة عامة («كم» تصير «عدد»، كلمات وصل عامية تتشال)، فبتشتغل على أسئلة
 * مااتكتبتش. المصدر في كل صف هو قسم عنوانه فيه اللفظ التاني.
 *
 * الملف: assets/search_aliases.tsv (لفظ المستخدم، لفظ الكتاب، المصدر، النوع).
 */
object SearchAliases {

    private class Rule(val from: String, val to: String)

    @Volatile private var rules: List<Rule>? = null

    fun ensure(loader: ((String) -> String?)?) {
        if (rules != null || loader == null) return
        val text = try { loader("search_aliases.tsv") } catch (e: Throwable) {
            // 2026-12-14: فشل قراءة المرادفات كان بيسكت: البحث يفضل شغّال بدونها والمستخدم مايعرفش إن نتايجه أقل.
            ReadFail.fail("aliases", "search_aliases.tsv", e.javaClass.simpleName)
            null
        } ?: return
        val out = ArrayList<Rule>()
        for (line in text.lineSequence()) {
            val l = line.trim()
            if (l.isEmpty() || l.startsWith("#")) continue
            val a = l.split('	')
            if (a.size < 2) continue
            val from = a[0].trim()
            if (from.isEmpty()) continue
            out.add(Rule(from, a[1].trim()))
        }
        rules = out
    }

    fun expand(query: String?): String {
        val q = query ?: return ""
        val rs = rules ?: return q
        var s = " " + q + " "
        for (r in rs) {
            s = if (r.to.isEmpty()) s.replace(" " + r.from + " ", " ")
                else s.replace(" " + r.from + " ", " " + r.to + " ")
        }
        return s.trim().replace(Regex("\\s+"), " ")
    }
}

object LibFastRows {

    /**
     * تغطية عنوان أعلى نتيجة (كام كلمة من السؤال في عنوانها)، وعدد كلمات السؤال.
     * بتتقرا بعد rows عشان الشاشة تقرر: تغطية ضعيفة = مفيش باب بالعنوان ده، والنتيجة اللي
     * تحت مش إجابة — تتقال الحقيقة ويُعرض أقرب ٣ أبواب، مش أحسن حاجة متاحة.
     */
    @Volatile var lastTopCover: Int = -1
        private set
    @Volatile var lastTermCount: Int = 0
        private set

    /**
     * أقسام فهارس المحتويات: جسمها عناوين مفصولة بـ`+` أو `|`، مش متن.
     * مثال من الشجرة: `ojc15#68` عنوانه «+ بر الوالدين و» وجسمه «+ بر الوالدين و + كتاب مسند مالك و».
     * المستخدم بيدوس عليها فيلاقي فهرس مش حديث — فمش بتدخل النتائج.
     * المقيس على `c89716d`: **٦٨ قسمًا في ١١ كتابًا من ٣٠١٬٥١٤** (٠.٠٢٪)، ومنهم قسم واحد بس ظهر
     * في أول ١٠ لأي سؤال من ١٠ أسئلة مستخدم — وكان رقم ١ في سؤال «حديث عن بر الوالدين».
     */
    /**
     * أبواب كتاب — أساس لشاشة تعرض أبواب الكتاب لما تغطية العنوان ضعيفة.
     * مقيس ٢٠٢٦-١٢-٢١ على ٢٧ سؤالًا فقهيًا على الفهرس الكامل: قسم الإجابة في أول ١٠ = ٦/٢٧،
     * والكتاب الصح في أول ١٠ = ٦/٢٧ — أي أن الساقطين الـ٢١ لا يظهر لهم الكتاب الصح أصلًا،
     * فالدالة ليست إصلاح استرجاع؛ هي أساس عرض فقط لو الشاشة احتاجته لاحقًا.
     */
    fun chaptersOf(index: SearchIndex?, bookKey: String, limit: Int = 40): List<SearchIndex.DocMeta> {
        if (index == null || bookKey.isEmpty() || limit <= 0) return emptyList()
        val out = ArrayList<SearchIndex.DocMeta>()
        var started = false
        for (d in 0 until index.docCount) {
            val m = index.docMeta(d) ?: continue
            if (m.bookKey != bookKey) { if (started) break else continue }
            started = true
            out.add(m)
            if (out.size >= limit) break
        }
        return out
    }

    fun isToc(body: String?): Boolean {
        val b = body?.trim() ?: return false
        if (b.length > 400) return false
        if (b.count { it == '+' } + b.count { it == '|' } < 2) return false
        val parts = b.split('+', '|').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2) return false
        if (parts.count { it.length <= 60 } < parts.size * 0.8) return false
        return !b.contains(':') && !b.contains('،')
    }

    /**
     * قسم عنوانه بس: جسمه مكرر العنوان أو رمز. مثال مقيس على 1a16918: olo3#42 عنوانه
     * «أبواب صلاة الجماعة» وجسمه «أبواب صلاة الجماعة #». المستخدم بيدوس فيلاقي سطر واحد.
     */
    fun isHeadingOnly(title: String?, body: String?): Boolean {
        val b = body?.trim() ?: return false
        val t = title?.trim() ?: ""
        if (b.length > 80) return false
        // جسم كتير بيبدأ برقم الجزء/الباب («42 أبواب صلاة الجماعة #») — الرقم بيتشال قبل المقارنة.
        val core = b.replace(Regex("^[0-9\u0660-\u0669\\s.\\-]+"), "").trimEnd('#', ' ', '\u00A0')
        // بيتشال بس لو مفيش حاجة بعد العنوان غير رموز/أرقام («أبواب صلاة الجماعة #»).
        // قسم عنوانه «ولد النبي ﷺ» وجسمه «ولد النبي ﷺ عام الفيل» مش عنوان بلا متن — ده متن.
        if (t.isNotEmpty() && core.startsWith(t)) {
            val rest = core.substring(t.length).trim()
            return rest.isEmpty() || rest.all { it == '#' || it == '.' || it == '-' || it.isDigit() || it.isWhitespace() }
        }
        return core.length <= 3
    }

    /** سؤال «معنى/تعريف» بيتفضّل له قسم عنوانه بيقول معنى أو حقيقة أو بيان. */
    private val SHAPE_MEANING = Regex("(معنى|تعريف)")
    private val TITLE_MEANING = Regex("(تعريف|معنى|حقيقة|بيان)")
    /** «مين X؟» سؤال عن ترجمة X، مش عن أي قسم فيه اسمه. */
    private val SHAPE_WHO = Regex("(^|\\s)(مين|من هو|من هي|ترجمة)\\s")
    private val TITLE_WHO = Regex("(ترجمة|سيرة|أعلام|وفيات|نبذة)")

    /** أقصى عدد حروف بيتحسب منها المقتطف — بتحمي ذيل الزمن من الأقسام الضخمة. */
    const val SNIPPET_MAX_CHARS: Int = 2_000


    /** صف عرض: اللي المستخدم بيشوفه + اللي الفتح محتاجه. */
    class Row(
        val bookKey: String,
        val bookName: String,
        val ordinal: Int,
        val title: String,
        val snippet: String,
        val score: Double,
        /** كام كلمة من الاستعلام اتطابقت في القسم — الشاشة بتقولها للمستخدم بدل ما تخمّن. */
        val matched: Int = 0
    )

    /**
     * بحث في فهرس ZSI1 وترجمة النتايج لصفوف عرض.
     *
     * @param index فهرس مفتوح، أو null لو الملف مش موجود/فشل فتحه.
     * @param resolve بيجيب القسم من الحزمة بـ`bookKey` و`ordinal` — نفس الدالة اللي [section] بتستخدمها.
     * @return صفوف جاهزة للعرض؛ فاضية لو مفيش فهرس أو مفيش نتايج أو حصل خطأ.
     */
    fun rows(
        index: SearchIndex?,
        query: String?,
        limit: Int = 60,
        resolve: (bookKey: String, ordinal: Int) -> LibSearch.Doc?
    ): List<Row> {
        if (index == null || query.isNullOrBlank() || limit <= 0) return emptyList()
        // بنجيب مرشّحين أكتر من [limit] عشان تطبيع حجم الكتاب (تحت) يبقى له مجال يغيّر الترتيب،
        // بعدين نقص على [limit]. المقيس على ٤٥ سؤالًا: pool = 6×limit.
        // قاعدة شكل السؤال (معنى/مين) محتاجة مرشّحين أكتر عشان تلاقي قسم عنوانه «ترجمة» أو «تعريف»
        // وهو مش بالضرورة في أول ٢×limit. الفتح على نفس المرشّحين، والقص على limit في الآخر.
        val shapeActive = query != null && (SHAPE_MEANING.containsMatchIn(query) || SHAPE_WHO.containsMatchIn(query))
        // المقيس: #٩ «كم غزوة» و#١٩ «مين أبو هريرة» الجواب فيهم مش في أول ١٠ مرشحين أصلًا —
        // المشكلة استدعاء (recall) مش ترتيب. فالمسبح ٦×limit لكل استعلام، والقص على limit في الآخر.
        val pool = if (limit >= 20) limit else minOf(limit * 6, 120)
        val tocIds = HashSet<String>()
        // توسيع الاستعلام بمعجم المرادفات قبل البحث.
        // 2026-12-21: ستوب-ليست هيكلية — «شروط/أحكام/باب/كتاب/فصل/مسألة/حكم» بتتكرر في آلاف
        // العناوين فمش دالة على موضوع. مقيسة على ٢٧+٣٤ سؤالًا: صفر ضرر (6/27 و1/34 قبل وبعد).
        val STRUCT = setOf("شروط","احكام","باب","كتاب","فصل","مساله","حكم","حكمه")
        val expanded0 = SearchAliases.expand(query)
        val keptTok = expanded0.split(' ').filter { it.isNotBlank() && it !in STRUCT }
        val expanded = if (keptTok.isEmpty()) expanded0 else keptTok.joinToString(" ")
        val hits =
                BookSearch.search(index, expanded, limit = pool) { bk, ord ->
                val t = resolve(bk, ord)?.paras?.joinToString("\n") ?: return@search null
                // المقتطف بيتحسب بتطبيع كل كلمة في القسم (`BookSearch.snippet`)، فقسم ضخم = ذيل طويل.
                // المقيس على ٤٥ سؤالًا: بدون مقتطفات p95 = ٤٥–٤٨ مللي، وبكل النص p95 = ١٤٠–١٥٧.
                // بنحدد النص اللي بيتحسب منه المقتطف بـ[SNIPPET_MAX_CHARS]؛ اللي المستخدم بيفتحه
                // (`section`) بيفضل النص الكامل — القص على المقتطف بس.
                // فهرس محتويات مش متن: ما يدخلش نتايج. `textOf` بيرجّع نص المقتطف مش قرار شمول،
                // فالتعليم بيتسجّل هنا والصف بيتشال بعد الترتيب (من غير قراءة تانية للقسم).
                if (isToc(t)) tocIds.add(bk + "#" + ord)
                if (t.length > SNIPPET_MAX_CHARS) t.substring(0, SNIPPET_MAX_CHARS) else t
            }
        // 2026-12-12: كان هنا catch (e: Throwable) { return emptyList() } — فشل قراءة الفهرس كان
        // بيتبلع ويرجع قايمة فاضية، والمسار (LibFastRoute.search) يبلّغ «index-empty» يعني «مفيش نتايج»
        // بدل «الفهرس فشل». الاستثناء بيسيب هنا، والمسار بيسمّيه index-failed:<الاستثناء> ويشغّل البديل.
        if (hits.isEmpty()) return emptyList()
        // الترتيب النهائي: الدرجة ÷ ln(أقسام الكتاب + 2). كتاب بـ١٧٬٨٥٣ قسمًا بياخد عقوبة ~٩.٨،
        // وكتاب بـ٤ أقسام عقوبة ~١.٨ — فالكتاب الصغير اللي فيه تطابق حقيقي بيطلع فوق العملاق اللي
        // فيه تطابق ضعيف. الأرقام في تعليق [SearchIndex.bookSections].
        // سؤال «معنى/تعريف X» بيترجّح له قسم عنوانه «تعريف/معنى/حقيقة/بيان».
        // قاعدة على **شكل السؤال**، مش على كلمة في المحتوى — والمقيس: سؤال «معنى كلمة الإخلاص»
        // كانت صحح إجابته `x0854#95` «بيان حقيقة الإخلاص» في المركز ٦، وبقت الأولى.
        // «حقيقة/بيان» مش تفضيل: العنوان الصح مفيهوش «تعريف» ولا «معنى»، فبصيغة تانية القاعدة بتفشل.
        val wantsMeaning = query != null && SHAPE_MEANING.containsMatchIn(query)
        val wantsWho = query != null && SHAPE_WHO.containsMatchIn(query)
        val ranked = if (hits.size <= 1) hits else hits
            .filter { (it.bookKey + "#" + it.ordinal) !in tocIds }
            .sortedByDescending { it.score / ln(index.bookSections(it.bookKey).toDouble() + 2.0) }
        // ترجيح شكل السؤال بعد الترتيب العادي: قسم عنوانه «تعريف/معنى/حقيقة/بيان» بيطلع الأول،
        // وباقي الصفوف بترتيبها — فمفيش صف بيتشال، الترتيب بس بيتغيّر.
        // تغطية العنوان: كام كلمة من السؤال موجودة في عنوان القسم. قاعدة على **السؤال** مش على
        // المحتوى: «فضل بيت المقدس» لازم يسبق «صخرة بيت المقدس» (٣ من ٣ مقابل ٢ من ٣).
        // المقيس على ٣٠ سؤالًا: ١٩/٣٠ ← ٢٣/٣٠، وصفر سؤال كان صح واتكسر.
        val qTerms = try { SearchNorm.terms(expanded) } catch (e: Throwable) {
            // تحليل السؤال فشل ⇒ ترتيب بلا كلمات السؤال. مش صفر نتايج، بس ترتيب أضعف — ولازم يتعدّ.
            ReadFail.fail("search.terms", expanded.take(40), e.javaClass.simpleName)
            emptyList<String>()
        }
        // وزن النُدرة (IDF): «أبو» في ٢٨٧٩٩ قسم و«هريرة» في ٣٧٦ — الكلمة النادرة هي اللي بتحدد
        // الموضوع، فوزنها أعلى. قاعدة على المحرك كله، مش على كلمة بعينها.
        val idf = HashMap<String, Double>(qTerms.size)
        for (t in qTerms) {
            if (t.isEmpty()) continue
            val df = try { index.docFreq(t) } catch (e: Throwable) {
                ReadFail.fail("search.df", t, e.javaClass.simpleName)
                0
            }
            idf[t] = if (df > 0) ln(1.0 + index.docCount.toDouble() / df) else 0.0
        }
        // تطبيع الجمع الصحيح (صرفي، مش جدول): غزوات ⇄ غزوة · مسلمون/مسلمين ⇄ مسلم.
        // الجمع المكسور (باب ⇄ أبواب) محتاج معجم ومش داخل هنا.
        fun foldPlural(w: String): String = when {
            w.length > 4 && w.endsWith("ات") -> w.dropLast(2) + "ه"
            w.length > 4 && (w.endsWith("ون") || w.endsWith("ين")) -> w.dropLast(2)
            else -> w
        }
        val cover = HashMap<String, Int>(hits.size)
        val wcover = HashMap<String, Double>(hits.size)
        for (h in hits) {
            val nt = try { SearchNorm.norm(h.title) } catch (e: Throwable) {
                ReadFail.fail("search.title", h.bookKey + " #" + h.ordinal, e.javaClass.simpleName)
                ""
            }
            val words = HashSet<String>()
            for (w in nt.split(' ')) if (w.isNotEmpty()) { words.add(w); words.add(foldPlural(w)) }
            var c = 0
            var wsum = 0.0
            for (t in qTerms) {
                if (t.isEmpty()) continue
                if (nt.contains(t) || words.contains(t) || words.contains(foldPlural(t))) {
                    c++
                    wsum += idf[t] ?: 0.0
                }
            }
            cover[h.bookKey + "#" + h.ordinal] = c
            wcover[h.bookKey + "#" + h.ordinal] = wsum
        }
        fun cov(h: SearchHit): Int = cover[h.bookKey + "#" + h.ordinal] ?: 0
        fun wcov(h: SearchHit): Double = wcover[h.bookKey + "#" + h.ordinal] ?: 0.0
        val shapeTitle = when {
            wantsMeaning -> TITLE_MEANING
            wantsWho -> TITLE_WHO
            else -> null
        }
        val ordered = if (shapeTitle == null)
            ranked.sortedWith(compareByDescending<SearchHit> { cov(it) }
                .thenByDescending { wcov(it) }
                .thenByDescending { it.score / ln(index.bookSections(it.bookKey).toDouble() + 2.0) })
        else
            ranked.sortedWith(compareByDescending<SearchHit> { shapeTitle.containsMatchIn(it.title) }
                .thenByDescending { cov(it) }
                .thenByDescending { wcov(it) }
                .thenByDescending { it.score / ln(index.bookSections(it.bookKey).toDouble() + 2.0) })
        // عنوان بلا متن: جسمه مكرر عنوانه أو رمز. الفلتر محتاج العنوان والجسم مع بعض، فبيتم هنا
        // بعد الترتيب على المرشحين اللي هيتعرضوا بس (مش على كل الـpool).
        val shown = ordered.filter { h ->
            val body = try { resolve(h.bookKey, h.ordinal)?.paras?.joinToString(" ") ?: "" } catch (e: Throwable) {
                // الجسم مش مقروء ⇒ فلتر «عنوان بلا متن» بيبقى أعمى ويسيب صفوف ماكانش لازم تطلع.
                ReadFail.fail("search.body", h.bookKey + " #" + h.ordinal, e.javaClass.simpleName)
                ""
            }
            !isHeadingOnly(h.title, body)
        }
        lastTermCount = qTerms.size
        lastTopCover = shown.firstOrNull()?.let { cov(it) } ?: -1
        val out = ArrayList<Row>(minOf(limit, shown.size))
        for (h in shown) {
            out.add(Row(h.bookKey, h.bookName, h.ordinal, h.title, h.snippet, h.score, h.matched))
            if (out.size >= limit) break
        }
        return out
    }

    /**
     * نص القسم اللي صف بيشاور عليه — للفتح ولعرض الموضع في سياقه.
     * `null` لو القسم مش متاح (حزمة مش مستوردة) — الشاشة بتقول كده، مش بتعرض نص مقطوع.
     */
    fun section(
        bookKey: String,
        ordinal: Int,
        resolve: (bookKey: String, ordinal: Int) -> LibSearch.Doc?
    ): List<String>? = try {
        resolve(bookKey, ordinal)?.paras
    } catch (e: Throwable) {
        // القسم مش مقروء ⇒ الشاشة بتقول «مش متاح»؛ والسبب لازم يتعدّ باسم القسم.
        ReadFail.fail("search.section", bookKey + " #" + ordinal, e.javaClass.simpleName)
        null
    }

    /** الفقرة اللي فيها أول كلمة مطابقة — عشان الفتح ينزل على نفس السطر اللي في المقتطف. */
    fun paragraphOf(snippet: String, paras: List<String>): Int {
        if (paras.isEmpty()) return 0
        val probe = snippet.replace("«", "").replace("»", "").replace("…", " ").trim()
        if (probe.isEmpty()) return 0
        val head = probe.split(' ').filter { it.length > 1 }.take(4).joinToString(" ")
        if (head.isEmpty()) return 0
        for ((i, p) in paras.withIndex()) if (p.contains(head)) return i
        val first = probe.split(' ').firstOrNull { it.length > 1 } ?: return 0
        for ((i, p) in paras.withIndex()) if (p.contains(first)) return i
        return 0
    }
}
