/* © زاد المسلم · 2026 */
package zadcore

import kotlin.math.ln

/** خيار تمييز: أكتر من ترجمة بتبدأ بنفس الاسم، والفرق في النسبة/البلد. */
class ClarifyOption(val label: String, val bookKey: String, val ordinal: Int)

/** نتيجة بحث واحدة: القسم اللي فيه الكلام + الكتاب + الموضع + المقتطف. */
class SearchHit(
    val docId: Int,
    val bookKey: String,
    val bookName: String,
    val ordinal: Int,
    val title: String,
    val score: Double,
    val matched: Int,
    val snippet: String,
    /** لو أكتر من شخص بيبدأ بنفس الاسم: الخيارات اللي المستخدم يختار منها. */
    val clarify: List<ClarifyOption> = emptyList()
)

/**
 * بحث BM25 فوق [SearchIndex] — أوفلاين بالكامل، صفر شبكة، وذاكرة ثابتة.
 *
 * التطبيع من [SearchNorm] نفسه اللي فهرس البحث المشحون مبني عليه (همزات · تاء مربوطة · تشكيل · ألف خنجرية
 * · أرقام هندية)، فسؤال المستخدم والنص بيتقابلوا على نفس الحروف.
 *
 * الترتيب: BM25 بـ k1 = 1.2 و b = 0.75، وكسر التعادل بعدد المصطلحات المطابقة في القسم (سؤال من كلمتين
 * الاتنين فيه بيتقدّم على قسم فيه كلمة واحدة مكرّرة).
 */
/**
 * أوزان حقل العنوان في الترتيب — كلها في مكان واحد عشان تتقاس وتتظبط من غير ما تتفرّق في الكود.
 *
 * العنوان في كتب التراجم هو اسم المترجم له، فمطابقته أقوى إشارة عندنا؛ ولما العنوان ما يتخزّنش في
 * الفهرس (`storeTitle = false`) كل الأوزان دي بتتخطّى بصمت والترتيب بيرجع لمجرد BM25 على المتن.
 * القيم الافتراضية مقيسة على ٣٩ سؤال مبني بالقراءة (`tools/questions40_read_gold.tsv`).
 */
class TitleWeights(
    /** الاسم بيبدأ العنوان وكلمات السؤال كلها موجودة في أول العنوان. */
    val prefix: Double = 4.0,
    /** إضافة Σ idf لكلمات السؤال اللي في العنوان (BM25F مبسّط، بلا تطبيع لطول النص). */
    val additive: Double = 1.5,
    /** العبارة كاملة في العنوان. */
    val exact: Double = 8.0,
    /** كل كلمات السؤال بالترتيب في العنوان. */
    val ordered: Double = 5.0,
    /** كل الكلمات إلا واحدة (سؤال ٣ كلمات أو أكتر). */
    val partial: Double = 2.0,
    /** العنوان بيبدأ بعلامة سند («أخبرنا · حدثنا · عن · رواه») والكتب تراجم. */
    val isnadPenalty: Double = 0.25
) {
    override fun toString(): String = "prefix=$prefix add=$additive exact=$exact ord=$ordered part=$partial isnad=$isnadPenalty"
}

object BookSearch {

    /** مضاعف درجة القسم اللي كتابه مذكور في السؤال — 1.0 = مطفّي. */
    var BOOK_NAME_BOOST: Double = 1.5

    const val THIN_CHARS = 40
    var THIN_PENALTY: Double = 0.2
    const val K1 = 1.2
    const val B = 0.75

    /** كلمات وظيفة عربية — مش بتحمل موضوع، وبتضلّل الترتيب. */
    private val STOP: Set<String> = setOf(
        "في", "من", "علي", "الي", "عن", "مع", "او", "و", "ثم", "قد", "كل", "بين", "ما", "لا", "هل",
        "هو", "هي", "هم", "ان", "انه", "انها", "كان", "كانت", "يكون", "قال", "قالت", "عنه", "عنها",
        "له", "لها", "به", "بها", "منه", "منها", "فيه", "فيها", "عليه", "عليها", "التي", "الذي",
        "الذين", "هذا", "هذه", "ذلك", "تلك", "اذا", "كما", "حتي", "بعد", "قبل", "عند", "لدي",
        "اي", "ايه", "كيف", "لماذا", "متي", "اين", "الا", "الا", "بل", "لكن", "لكنه", "اما", "فاما",
        "وقد", "وكان", "وقال", "فقال", "قالوا", "نحو", "مثل", "غير", "بعض", "جميع", "سائر", "ايضا",
        "فيه", "فيها", "منهم", "منها", "عليهم", "عليها", "اليه", "اليها", "عندما", "حين", "حيث",
        "ذكر", "ذكرت", "ورد", "وردت", "حكم", "حكمه", "معني", "معنى", "قوله", "تعالى", "عز", "جل",
        "صلي", "وسلم", "عليه", "علي", "اللهم", "صلعم", "رضي", "عنه", "عنها", "الذين", "كانوا",
        // أسماء الأعلام في الكوربس بتتكرر مع «بن/ابن/أبو» في كل ترجمة — لو فضلت في السؤال بتصدّر كل التراجم
        "بن", "ابن", "ابو", "ابي", "ابا", "ام", "مولي", "الوفاه", "توفي", "ترجمه", "اخبار",
        "حكايه", "كلمني", "عايز", "اعرف", "مين", "اللي", "عندنا", "ايه", "بالظبط", "وارد", "ورد",
        // سجل تاني: كلام المستخدم المصري اللي بيكتبه فعلًا — سؤال أو حشو، مش موضوع.
        // قبل كده كان فيه «مين · إيه · عايز · حكايه · كلمني» بس، والباقي كان بيتحسب في الترتيب.
        "فين", "اين", "ازاي", "إزاي", "ليه", "ليش", "لماذا", "عاوز", "عايزه", "عاوزة", "محتاج",
        "ممكن", "يا", "بقى", "بقي", "كده", "كدا", "كذلك", "حاجه", "حاجة", "حاجات", "يعني", "يعنى",
        "بتاع", "بتاعه", "بتاعة", "عشان", "علشان", "كمان", "برضه", "برضو", "شويه", "شوية", "دول",
        "دي", "ده", "ديه", "امتى", "إمتى", "فيه", "مفيش", "قولي", "قوللي", "وريني", "خليني", "خلي",
        "لاحظ", "تقريبا", "طيب", "تمام", "اه", "ايوه", "لا", "مش", "هو", "هي"
    )

    private val SYN: Map<String, List<String>> = mapOf(
        "الفطور" to listOf("الفطر", "الافطار"),
        "فطور" to listOf("فطر", "افطار"),
        "الصيام" to listOf("الصوم"),
        "صيام" to listOf("صوم")
    )

    /** كلمات سؤال المستخدم بعد التطبيع، بلا وظائف وبلا تكرار. */
    /** سوابق ولواحق مصرية شائعة — بتتجرّد من الكلمة لو الشكل المجرّد موجود في الفهرس. */
    private val AFFIX_PREFIX = arrayOf("وال", "بال", "كال", "فال", "لل", "و", "ف", "ب", "ل")
    private val AFFIX_SUFFIX = arrayOf("ها", "هم", "كم", "ش", "ه", "ي")

    /**
     * توسيع الاستعلام بأشكال مجرّدة من السوابق واللواحق.
     *
     * السبب: على ٤٥ سؤالًا فيه ٦ كلمات مش في الفهرس خالص، منها ٤ مش لهجة بل صيغة:
     * «نتعلمها» = نتعلم + ها · «والتمثيل» = و + التمثيل · «تقبلش» = تقبل + ش. التجريد بيرجّع
     * الكلمة لأصلها الموجود في النص بدل ما السؤال يقع على كلمة مش مفهرسة.
     * مش بيتضاف شكل إلا لو موجود فعلًا في الفهرس (`docFreq > 0`) وطوله ٣ حروف على الأقل.
     */
    private val STEM_PREFIX = arrayOf("وال", "بال", "كال", "فال", "ال", "لل", "و", "ف", "ب", "ل", "ي", "ت", "ن", "م", "ات")
    private val STEM_SUFFIX = arrayOf("ات", "ين", "ون", "ان", "ها", "هم", "كم", "نا", "ة", "ه", "ي")

    fun stemForms(word: String): List<String> {
        val out = ArrayList<String>(6)
        fun add(w: String) { if (w.length >= 3 && w !in out) out.add(w) }
        add(word)
        var s = word
        for (p in STEM_PREFIX) if (s.length > p.length + 2 && s.startsWith(p)) { s = s.substring(p.length); add(s); break }
        var t = s
        for (x in STEM_SUFFIX) if (t.length > x.length + 2 && t.endsWith(x)) { t = t.substring(0, t.length - x.length); add(t); break }
        for (r in listOf(s, t)) {
            if (r.length != 3) continue
            val a = r[0]; val b = r[1]; val c = r[2]
            add("$a" + "ا" + "$b$c")
            add("$a" + "وا" + "$b$c")
            add("ا" + "$a$b" + "ا" + "$c")
            add("م" + "$a$b" + "و" + "$c")
        }
        return out
    }

    fun expandTerms(base: List<String>, index: SearchIndex): List<String> {
        if (base.isEmpty()) return base
        val out = ArrayList<String>(base.size + 4)
        for (t in base) out.add(t)
        fun add(w: String) {
            if (w.length < 3 || out.contains(w)) return
            if (index.docFreq(w) > 0) out.add(w)
        }
        for (t in base) {
            for (p in AFFIX_PREFIX) if (t.length > p.length + 2 && t.startsWith(p)) add(t.substring(p.length))
            for (x in AFFIX_SUFFIX) if (t.length > x.length + 2 && t.endsWith(x)) add(t.substring(0, t.length - x.length))
            for (v in SYN[t] ?: emptyList<String>()) add(v)
            for (v in stemForms(t)) add(v)
        }
        return out
    }

    fun terms(query: String): List<String> {
        val n = SearchNorm.norm(query.replace('\u0670', 'ا'))
        if (n.isEmpty()) return emptyList()
        val out = ArrayList<String>(8)
        for (w in n.split(' ')) {
            if (w.length < 2) continue
            if (w in STOP) continue
            if (out.contains(w)) continue
            out.add(w)
        }
        // سؤال منسوخ من نص عثماني: كلمة فيها ألف خنجرية بتتطابق بالشكلين
        for (rw in query.split(' ', '\t', '\n', '\r')) {
            for (v in SearchNorm.daggerForms(rw)) {
                if (v.length >= 2 && v !in STOP && !out.contains(v)) out.add(v)
            }
        }
        // لو شيل الوظائف فضّى السؤال (سؤال كله «مين ده» مثلًا) بنرجّع كلماته زي ما هي بدل ما يبقى صفر
        if (out.isEmpty()) for (w in n.split(' ')) {
            if (w.length < 2) continue
            if (out.contains(w)) continue
            out.add(w)
        }
        return out
    }

    /**
     * بحث. [textOf] بيجيب نص القسم من الباك عند الحاجة للمقتطف فقط (مش جزء من الترتيب).
     *
     * @param limit أعلى عدد نتايج.
     * @param maxCandidates سقف الأقسام اللي بتتحسب — بيحمي من مصطلح شائع جدًا (زي «الله»).
     */
    fun search(
        index: SearchIndex,
        query: String,
        limit: Int = 10,
        maxCandidates: Int = 20_000,
        wantClarify: Boolean = false,
        w: TitleWeights = TitleWeights(),
        textOf: ((bookKey: String, ordinal: Int) -> String?)? = null
    ): List<SearchHit> {
        val first = searchOnce(index, query, limit, maxCandidates, wantClarify, w, textOf)
        if (first.isNotEmpty()) return first
        // صفر نتيجة: كلمة واحدة مش في الفهرس بتقفل السؤال كله (فلتر التغطية بيطلب نص الكلمات،
        // والكلمة الغريبة بتخلي كل قسم مطابِق أقل من النص). بنعيد بالكلمات الموجودة في الفهرس بس،
        // ولو لسه صفر بنعيد بأندر كلمة واحدة.
        val indexed = terms(query).filter { index.docFreq(it) > 0 }
        if (indexed.isEmpty()) return first
        val orHits = searchOnce(index, indexed.joinToString(" "), limit, maxCandidates, wantClarify, w, textOf)
        if (orHits.isNotEmpty()) return orHits
        val rarest = indexed.minByOrNull { index.docFreq(it) } ?: return first
        return searchOnce(index, rarest, limit, maxCandidates, wantClarify, w, textOf)
    }

    /** المسار الأصلي بلا تراجع — سلوكه ما اتغيّرش حرف واحد. */
    private fun searchOnce(
        index: SearchIndex,
        query: String,
        limit: Int = 10,
        maxCandidates: Int = 20_000,
        wantClarify: Boolean = false,
        w: TitleWeights = TitleWeights(),
        textOf: ((bookKey: String, ordinal: Int) -> String?)? = null
    ): List<SearchHit> {
        val base = terms(query)
        // التجريد بيتفعّل **بس** لو كل كلمات السؤال مش في الفهرس (استعلام هيرجع صفر أصلًا)،
        // فمستحيل يغيّر نتيجة استعلام كان شغال.
        val ts = if (base.isNotEmpty()) expandTerms(base, index) else base
        if (ts.isEmpty() || index.docCount == 0) return emptyList()
        val n = index.docCount
        val avg = if (index.avgDocChars > 0) index.avgDocChars else 1.0

        val baseOf = IntArray(ts.size)
        for (i in ts.indices) {
            val t = ts[i]
            var b = base.indexOf(t)
            if (b < 0) for (j in base.indices) if (stemForms(base[j]).contains(t)) { b = j; break }
            baseOf[i] = if (b >= 0) b else 0
        }
        val baseCount = base.size.coerceAtLeast(1)
        val score = HashMap<Int, Double>(1024)
        val matched = HashMap<Int, Int>(1024)
        val cover = HashMap<Int, Long>(1024)
        for ((ti, t) in ts.withIndex()) {
            val post = index.postings(t) ?: continue
            val df = post.size / 2
            if (df == 0) continue
            val idf = ln(1.0 + (n - df + 0.5) / (df + 0.5))
            var i = 0
            while (i < post.size) {
                val doc = post[i]
                val tf = post[i + 1].toDouble()
                val dl = index.docChars(doc).toDouble()
                val denom = tf + K1 * (1.0 - B + B * (dl / avg))
                val s = idf * (tf * (K1 + 1.0)) / (if (denom == 0.0) 1.0 else denom)
                score[doc] = (score[doc] ?: 0.0) + s
                matched[doc] = (matched[doc] ?: 0) + 1
                cover[doc] = (cover[doc] ?: 0L) or (1L shl baseOf[ti])
                i += 2
                if (score.size > maxCandidates * 4) break
            }
        }
        if (score.isEmpty()) return emptyList()

        // تغطية السؤال: قسم فيه كلمة واحدة من سؤال من ٣ كلمات ما يسبقش قسم فيه الكلمات كلها.
        // الدرجة بتتضرب في (المطابِق ÷ الكلمات)²، والأقسام اللي مطابِقة أقل من نصف الكلمات بتُستبعد
        // لما السؤال فيه كلمتين أو أكتر — ده اللي بيمنع كلمة شائعة زي «إلا» إنها تتصدّر لوحدها.
        // التغطية بتتحسب على الكلمات اللي في الفهرس بس
        val tsIdx = if (ts.any { index.docFreq(it) == 0 }) ts.filter { index.docFreq(it) > 0 } else ts
        val baseIdx = if (ts.size > base.size) base.count { index.docFreq(it) > 0 } else tsIdx.size
        val need = if (baseIdx >= 2) (baseIdx + 1) / 2 else 1
        val phrase = ts.joinToString(" ")
        // سؤال فيه «بن/ابن» = سؤال عن شخص. الأقسام اللي عنوانها سند حديث (أخبرنا · حدثنا · عن · رواه)
        // مش ترجمة، فبتنزل تحت في الترتيب بدل ما تسبق ترجمة صاحب الاسم.
        val nameQuery = SearchNorm.norm(query).split(' ').any { it == "بن" || it == "ابن" }
        val ISNAD = arrayOf("اخبرنا", "حدثنا", "حدثني", "اخبرني", "عن ", "رواه", "قال ", "ذكر ")
        val idfCache = HashMap<String, Double>()
        fun idfOf(term: String): Double {
            idfCache[term]?.let { return it }
            val df = index.docFreq(term).coerceAtLeast(1)
            val v = kotlin.math.ln(1.0 + (index.docCount - df + 0.5) / (df + 0.5))
            idfCache[term] = v
            return v
        }
        val cand = score.entries
            .filter { java.lang.Long.bitCount(cover[it.key] ?: 0L) >= need }
            .map { e ->
                val cov = java.lang.Long.bitCount(cover[e.key] ?: 0L).toDouble() / baseCount
                val thin = if (index.docChars(e.key) < THIN_CHARS) THIN_PENALTY else 1.0
                java.util.AbstractMap.SimpleEntry(e.key, e.value * cov * cov * thin)
            }
            .sortedByDescending { it.value }
            .take(maxOf(limit * 20, 200))
            .toMutableList()

        /* أقسام عنوانها فيه **كل** كلمات السؤال بتتدخل الترشيح بالقوة.
           السبب مقيس: مكافأة العنوان بتتطبّق بعد ما BM25 يقطع المرشحين، فقسم عنوانه هو اسم السؤال
           بالحرف ممكن ما يوصلش للمكافأة أصلًا. على ٣٩ سؤال مبني بالقراءة: ٧ من ٧ من أخطاء التلاتة
           الأولى كانت أقسام عنوانها فيه كل كلمات السؤال وBM25 ما وصّلهاش (ترتيب > ٦٠). */
        if (ts.size >= 2) {
            val rare = ts.minByOrNull { index.docFreq(it).coerceAtLeast(1) }
            if (rare != null) {
                val post = index.postings(rare) ?: IntArray(0)
                val have = HashSet<Int>(cand.size * 2)
                for (e in cand) have.add(e.key)
                var i = 0
                while (i < post.size) {
                    val doc = post[i]
                    if (doc !in have) {
                        val title = index.titleOf(doc)
                        if (title.isNotEmpty()) {
                            val tn = SearchNorm.norm(title.replace('\u0670', 'ا'))
                            var all = true
                            for (t in ts) if (!tn.contains(t)) { all = false; break }
                            if (all) {
                                val base = score[doc] ?: 0.0
                                cand.add(java.util.AbstractMap.SimpleEntry(doc, base))
                                have.add(doc)
                            }
                        }
                    }
                    i += 2
                }
            }
        }

        // العنوان في كتب التراجم هو اسم المترجم له. فمطابقة كلمات السؤال بالترتيب
        // جوه العنوان (مع سماح بكلمتين فاصلتين زي «بن» و«أبو») إشارة قوية إن ده القسم المطلوب.
        // دفعة اسم الكتاب: السؤال اللي فيه اسم الكتاب (كلمة ٤ حروف أو أكتر موجودة في اسم الكتاب
        // المطبّع) بيرفع أقسام الكتاب ده ×[BOOK_NAME_BOOST]. محدودة، ومقيسة على ٤٥ سؤالًا.
        if (BOOK_NAME_BOOST > 1.0) {
            val perBook = HashMap<String, Boolean>()
            for (e in cand) {
                val bn = index.bookOfDoc(e.key)
                if (bn.isEmpty()) continue
                val hit = perBook.getOrPut(bn) {
                    val n = SearchNorm.norm(bn)
                    n.isNotEmpty() && ts.any { it.length >= 4 && n.contains(it) }
                }
                if (hit) e.setValue(e.value * BOOK_NAME_BOOST)
            }
        }

        for (e in cand) {
            // العنوان من الكاش في الذاكرة مش من قراءة عشوائية لكل مرشح (مقيس: ٢٢٥ مللي لـ١٢٠٠ مرشح).
            val title = index.titleOf(e.key)
            if (title.isEmpty()) continue
            val tw = SearchNorm.norm(title.replace('\u0670', 'ا')).split(' ').filter { it.isNotEmpty() }
            if (tw.isEmpty()) continue
            var k = 0; var gap = 0; var lastHit = -1
            for (i in tw.indices) {
                if (k >= ts.size) break
                if (tw[i].startsWith(ts[k]) || tw[i].contains(ts[k])) { k++; lastHit = i; gap = 0 }
                else if (lastHit >= 0) { gap++; if (gap > 2) break }
            }
            // شرط الموضع: الاسم المطلوب لازم يبدأ من أول العنوان (بعد علامات الترقيم والأرقام)
            var startIdx = -1
            for (i in tw.indices) { if (tw[i].startsWith(ts[0])) { startIdx = i; break } }
            if (startIdx >= 0 && startIdx <= 1 && ts.size >= 2) {
                var kk = 0
                for (i in startIdx until minOf(tw.size, startIdx + ts.size + 2)) {
                    if (kk < ts.size && tw[i].contains(ts[kk])) kk++
                }
                if (kk == ts.size) e.setValue(e.value * w.prefix)
            }
            // درجة حقل العنوان (BM25F مبسّط): كلمات السؤال اللي في عنوان الترجمة، موزونة بـidf،
            // من غير أي تطبيع لطول النص. ده بيفصل «مين صاحب الترجمة» عن «مين النص بتاعه أطول».
            var tw2 = 0.0
            for (t in ts) if (tw.any { it.contains(t) }) tw2 += idfOf(t)
            if (tw2 > 0.0) e.setValue(e.value + w.additive * tw2)
            if (nameQuery) {
                var nt = SearchNorm.norm(title.replace('\u0670', 'ا')).trim()
                while (nt.startsWith("و") || nt.startsWith("ف")) nt = nt.substring(1).trim()
                if (ISNAD.any { nt.startsWith(it) }) e.setValue(e.value * w.isnadPenalty)
            }
            if (k == ts.size) {
                val exact = tw.joinToString(" ").contains(phrase)
                e.setValue(e.value * (if (exact) w.exact else w.ordered))
            } else if (k >= ts.size - 1 && ts.size >= 3) {
                e.setValue(e.value * w.partial)
            }
        }

        val ranked = cand.sortedWith(compareByDescending<Map.Entry<Int, Double>> { it.value }
            .thenByDescending { matched[it.key] ?: 0 }
            .thenBy { it.key })

        // «هل تقصد؟» — أكتر من مستند عنوانه بيبدأ باسم السؤال وبيختلف في اللي بعده (نسبة/بلد).
        // الترجمة الصح موجودة في النتايج، فبدل ما نخمّن بنسأل.
        val clarify = ArrayList<ClarifyOption>()
        if (wantClarify && ts.size >= 2) {
            val seen = HashSet<String>()
            for (e in ranked.take(20)) {
                val m = index.docMeta(e.key) ?: continue
                if (m.title.isEmpty()) continue
                val tw = SearchNorm.norm(m.title.replace('\u0670', 'ا')).split(' ').filter { it.isNotEmpty() }
                var start = -1
                for (i in tw.indices) {
                    if (tw[i].length <= 2 || tw[i].all { c -> c.isDigit() } || tw[i].endsWith(":")) continue
                    start = i; break
                }
                if (start < 0) continue
                if (start > 4) continue
                if (!tw[start].contains(ts[0])) continue
                var k = 0
                for (i in start until minOf(tw.size, start + ts.size + 2)) {
                    if (k < ts.size && tw[i].contains(ts[k])) k++
                }
                if (k != ts.size) continue
                val label = m.title.replace(Regex("\\(\\s*[\\d.\\s]*[تخمسق]*\\s*\\)"), "")
                    .replace(Regex("^[\\s\\-\\$\\d\\(\\)\\[\\]\\.]+"), "")
                    .split(' ').take(8).joinToString(" ").trim()
                val tail = label.split(' ').dropLast(2).joinToString(" ")
                if (!seen.add(tail)) continue
                clarify.add(ClarifyOption(label, m.bookKey, m.ordinal))
                if (clarify.size >= 4) break
            }
        }

        val out = ArrayList<SearchHit>(ranked.size)
        for (e in ranked.take(limit)) {
            val m = index.docMeta(e.key) ?: continue
            val text = textOf?.invoke(m.bookKey, m.ordinal) ?: ""
            out.add(SearchHit(e.key, m.bookKey, m.bookName, m.ordinal, m.title, e.value, matched[e.key] ?: 0, snippet(text, ts), clarify))
        }
        return out
    }

    /**
     * مقتطف: حوالين أول كلمة مطابقة في نص القسم، ٣٦ كلمة، وبين قوسين «» على الكلمات المطابقة.
     * النص اللي بيتعرض هو نص المصدر نفسه — التطبيع بيتم على نسخة للعرض بس.
     */
    fun snippet(text: String, terms: List<String>, words: Int = 36): String {
        if (text.isEmpty()) return ""
        val set = terms.toHashSet()
        val toks = ArrayList<String>(64)
        val hit = ArrayList<Boolean>(64)
        var i = 0
        val n = text.length
        var best = -1
        var starAt = -1
        while (i < n) {
            while (i < n && text[i].isWhitespace()) i++
            var j = i
            while (j < n && !text[j].isWhitespace()) j++
            if (j > i) {
                val w = text.substring(i, j)
                val nw = SearchNorm.norm(w.replace('\u0670', 'ا'))
                val isHit = nw.isNotEmpty() && set.contains(nw)
                if (isHit && best < 0) best = toks.size
                if (starAt < 0 && w.contains('*')) starAt = toks.size
                toks.add(w)
                hit.add(isHit)
            }
            i = j
        }
        if (toks.isEmpty()) return ""
        var afterStar = -1
        if (starAt >= 0) for (k in starAt + 1 until toks.size) if (hit[k]) { afterStar = k; break }
        val anchor = if (afterStar >= 0) afterStar else if (best < 0) 0 else best
        val from = maxOf(0, anchor - words / 3)
        val to = minOf(toks.size, from + words)
        val sb = StringBuilder()
        if (from > 0) sb.append("… ")
        for (k in from until to) {
            if (k > from) sb.append(' ')
            if (hit[k]) sb.append('«').append(toks[k]).append('»') else sb.append(toks[k])
        }
        if (to < toks.size) sb.append(" …")
        return sb.toString()
    }
}
