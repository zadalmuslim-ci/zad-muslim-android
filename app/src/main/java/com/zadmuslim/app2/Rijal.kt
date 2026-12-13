/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.Json
import zadcore.NarratorKey

/**
 * حال الراوي من نصّ قاعدة الرواة المشحونة — حرفيًا وبلا استنتاج.
 *
 * القاعدة اللي الملف ده مبني عليها: **مفيش اختراع حال**. لو مفيش ترجمة للراوي في الملفات المشحونة،
 * أو الترجمة مفيهاش رتبة مكتوبة، بيرجّع null والشاشة بتقول «حال الرواة غير متاح في المصادر المشحونة».
 * ولو لقى رتبة، بيعرضها بالنصّ اللي في الملف ومعاه اسم الملف — مش استنتاج مني ولا تصنيف من عندي.
 *
 * الملفات دي مشحونة في الـAPK وموقّعة البصمة في Integrity.VOL_FILES:
 * تقريب التهذيب (٣ أجزاء) وتهذيب التهذيب (٦ أجزاء). الأول هو اللي فيه الرتب («ثقة» · «صدوق» · «ضعيف»)،
 * فبنقراه هو الأول، وباقي الملفات بتتحسب في [filesShipped] للقياس بس.
 *
 * **مفتاح الترجمة:** عنوان الترجمة في المصدر بيبدأ برقمها وينتهي بالرتبة والطبقة
 * («١ أحمد بن إبراهيم بن خالد الموصلي أبو علي نزيل بغداد صدوق من العاشرة»). قبل ١٢ ديسمبر ٢٠٢٦ كان
 * المفتاح هو العنوان كاملًا، فما كانش اسم سند بيطابقه أبدًا: صفر مطابقة في ١٬١٢١٬٦٩٩ موضع راوٍ.
 * المفتاح دلوقتي هو الاسم المطبَّع بلا الرقم، والترجمة معروفة برقمها لا بعنوانها.
 */
object Rijal {

    /**
     * ترجمة واحدة: رقمها في المصدر، واسمها، والرتبة كما وردت (أو null لو المصدر ما ذكرش رتبة)،
     * والملف، وأول النص للتحقق، وطريقة الوصول إليها ([BY_EXACT] نصًّا أو [BY_NAME] بالاسم).
     */
    class Hit(
        val num: Int,
        val name: String,
        val phrase: String?,
        val source: String,
        val entry: String,
        val by: String,
    )

    /** الاسم في السند مطابق حرفيًا لاسم الترجمة. */
    const val BY_EXACT = "exact"

    /** الاسم في السند بادئة فريدة لاسم ترجمة واحدة — **مطابقة بالاسم**، مش نص صريح. */
    const val BY_NAME = "name"

    /**
     * الاسم مش في فهرس الرتب، لكنه **جزء متصل** من عنوان ترجمة واحدة في تهذيب التهذيب المشحون.
     * دي مطابقة بالاسم كذلك، و**ما بترجّعش حال**: تهذيب التهذيب مش فيه ألفاظ الرتب، فالسطر
     * بيقول الترجمة رقمها ومصدرها، والحال بيفضل «مش في المصدر» (صفر اختراع حال).
     */
    const val BY_TAHDHIB = "tahdhib"

    /** الملفات اللي بنستخرج منها الحال، بالأولوية. */
    private val RANK_FILES = listOf(
        "data/dp/rijal_taqrib_1.js",
        "data/dp/rijal_taqrib_2.js",
        "data/dp/rijal_taqrib_3.js",
    )

    /**
     * ملفات الأسماء: تهذيب التهذيب (٦ أجزاء) — مشحون في الـAPK من الأول، وكان بيتحسب في
     * [filesShipped] للقياس بس. اتقيس 2026-12-13: فهرسته بتضيف ٢٧٬٤٩٤ موضع راوٍ متحل
     * (١٧٫٣١٪ → ١٩٫٥٨٪) بصفر ميجا زيادة في الحزمة.
     */
    private val NAME_FILES = listOf(
        "data/dp/rijal_tahdhib_1.js",
        "data/dp/rijal_tahdhib_2.js",
        "data/dp/rijal_tahdhib_3.js",
        "data/dp/rijal_tahdhib_4.js",
        "data/dp/rijal_tahdhib_5.js",
        "data/dp/rijal_tahdhib_6.js",
    )

    /** كل ملفات الرواة المشحونة — للقياس والفحص، مش كلها فيها رتب. */
    val ALL_FILES: List<String> = listOf(
        "data/dp/rijal_taqrib_1.js",
        "data/dp/rijal_taqrib_2.js",
        "data/dp/rijal_taqrib_3.js",
        "data/dp/rijal_tahdhib_1.js",
        "data/dp/rijal_tahdhib_2.js",
        "data/dp/rijal_tahdhib_3.js",
        "data/dp/rijal_tahdhib_4.js",
        "data/dp/rijal_tahdhib_5.js",
        "data/dp/rijal_tahdhib_6.js",
    )

    /** السطر الصريح اللي بيتعرض لما مفيش حال — نص ثابت عشان التست يقيسه. */
    const val NOTICE: String = "حال الرواة غير متاح في المصادر المشحونة"

    /** رتب التقريب بصيغها. بنعرض اللي في النصّ بس؛ اللي مش في النص مش موجود. */
    private val RANKS: List<String> = listOf(
        "ثقه ثبت", "ثقه حافظ", "ثقه متقن", "ثقه", "صدوق يهم", "صدوق سيي الحفظ", "صدوق",
        "مقبول", "لين الحديث", "لين", "ضعيف الحديث", "ضعيف", "متروك", "كذاب", "ليس بثقه",
        "فيه نظر", "مجهول", "حسن الحديث", "ثبت",
    )

    private val PATTERNS: List<Regex> by lazy { RANKS.map { rankRegex(it) } }

    /**
     * مصدر ملفات التراجم: الافتراضي الحقيقي هو الحزمة المشحونة. التست بيحقن قارئًا من الشجرة
     * عشان يقيس نفس الكود على نفس الملفات بلا أندرويد.
     */
    @Volatile internal var reader: (String) -> String? = { BookPack.volumeJs(it) }

    /** تصفير الفهرس — للتست بس، عشان كل تست يقرا من قارئه. */
    internal fun resetForTest() {
        index = null
        sortedKeys = null
        tindex = null
    }

    @Volatile private var index: Map<String, Hit>? = null

    /** مفاتيح التراجم مرتّبة — مطابقة البادئة ببحث ثنائي، بلا مشي على ٦ آلاف مفتاح لكل راوٍ. */
    @Volatile private var sortedKeys: Array<String>? = null

    /** عدد التراجم اللي اتقرت فعلًا — صفر معناها مفيش مصدر، وده اللي الشاشة بتقوله. */
    fun entries(): Int = load().size

    fun available(): Boolean = load().isNotEmpty()

    /**
     * تحميل مسبق من خيط خلفي: أول فتح لراوي مش هيستنى قراءة الملفات على الـmain.
     * وبيبني فهرس الأسماء (تهذيب التهذيب) كمان، لأنه ١٢ م.ب من النصّ: بناءه على الـmain
     * كان هيوقف الشاشة، والبناء على خيط الخلفية هو الفرق بين بطاقة تفتح فورًا وبطاقة بتستنى.
     */
    fun warm(): Int {
        val n = load().size
        if (n > 0) tindex()
        return n
    }

    /** الملفات اللي فتحت فعلًا من المشحون — القياس بيطبع الأرقام دي. */
    fun filesShipped(): Int {
        var n = 0
        for (f in ALL_FILES) if (BookPack.volumeJs(f) != null) n++
        return n
    }

    fun lookup(name: String): Hit? {
        val idx = load()
        if (idx.isEmpty()) return null
        val k = key(name)
        if (k.isEmpty()) return null
        idx[k]?.let { return it }
        // «عبد الله بن يوسف» في السند مقابل «عبدالله بن يوسف» في الترجمة: بنجرب بلا «بن» كذلك.
        val short = k.replace(" بن ", " ").trim()
        idx[short]?.let { return it }
        return lookupByName(k) ?: lookupTahdhib(k)
    }

    /** المطابقة بالاسم وحدها: بادئة فريدة لترجمة واحدة، وإلا null. منفصلة عشان الواجهة تقول أي نوع مطابقة. */
    private fun lookupByName(k: String): Hit? {
        val idx = load()
        if (idx.isEmpty()) return null
        // الاسم في السند بييجي مختصرًا في الآخر («عمرو بن يحيى» والترجمة «عمرو بن يحيى بن عمارة…»).
        // البادئة بتتحسب بس لو فريدة: لو فيه ترجمتين بيبدأوا بنفس الاسم بنرجّع null، مش بنختار واحدة.
        if (k.split(' ').size < 2) return null
        val sk = sortedKeys ?: return null
        val pre = k + " "
        val i = lower(sk, pre)
        if (i >= sk.size || !sk[i].startsWith(pre)) return null
        if (i + 1 < sk.size && sk[i + 1].startsWith(pre)) return null
        val h = idx[sk[i]] ?: return null
        return Hit(h.num, h.name, h.phrase, h.source, h.entry, BY_NAME)
    }

    /** ترجمة تهذيب التهذيب: رقمها، وعنوانها، ومفتاحها المطبَّع، وملفها. */
    private class TEntry(val num: Int, val title: String, val key: String, val source: String)

    /** فهرس الأسماء: التراجم + قوايم الكلمات (كلمة ← أرقام التراجم اللي فيها). */
    private class TIndex(val entries: List<TEntry>, val postings: Map<String, IntArray>)

    @Volatile private var tindex: TIndex? = null

    /**
     * فهرس تهذيب التهذيب: التراجم بأرقامها، وقوايم كلمات عشان البحث يبدأ من أندر كلمة.
     * مش بنخزّن نصوص التراجم: البطاقة بتعرض رقم الترجمة ومصدرها بس، والحال مش من هنا.
     */
    private fun tindex(): TIndex {
        tindex?.let { return it }
        synchronized(this) {
            tindex?.let { return it }
            val entries = ArrayList<TEntry>(1 shl 13)
            val seen = HashSet<String>(1 shl 13)
            val post = HashMap<String, MutableList<Int>>(1 shl 16)
            for (f in NAME_FILES) {
                val js = reader(f) ?: continue
                val start = js.indexOf('{')
                if (start < 0) continue
                val root = try {
                    Json(js.substring(start)).parsePrefix()
                } catch (e: Exception) {
                    ErrLog.log("RIJAL", "name file unreadable " + f + ": " + e.javaClass.simpleName)
                    null
                } ?: continue
                val pairs = ArrayList<Pair<String, String>>(1 shl 13)
                collect(root, pairs, 0)
                val label = f.substringAfterLast('/')
                for ((n, _) in pairs) {
                    // تراجم تهذيب التهذيب بتبدأ برقمها؛ العناوين اللي مش كده («الجزء ١ — ٢»)
                    // مش تراجم، ولو دخلت الفهرس بتخلق مطابقات وهمية.
                    val (num, nm0) = splitTitle(n) ?: continue
                    // عنوان الترجمة في تهذيب التهذيب بيبدأ بأكواد التخريج («١ د فق أبي داود وابن ماجة…»)،
                    // والكود مش جزء من الاسم: لو دخل المفتاح، اسم سند ممكن يطابق عنوان ترجمة تانية
                    // بسبب الكود. بنشيل الكلمات القصيرة اللي في الأول (حرف أو حرفين) وبس.
                    val nm = dropLeadingCodes(nm0)
                    val k = key(nm)
                    if (k.length < 3 || !seen.add(k)) continue
                    val id = entries.size
                    entries.add(TEntry(num, nm, k, label))
                    for (w in k.split(' ').toSet()) post.getOrPut(w) { ArrayList() } .add(id)
                }
            }
            val packed = HashMap<String, IntArray>(post.size)
            for ((w, l) in post) packed[w] = l.toIntArray()
            val built = TIndex(entries, packed)
            tindex = built
            return built
        }
    }

    /** يشيل أكواد التخريج اللي في أول عنوان الترجمة (كلمات حرف أو حرفين)، وبيسيب الاسم. */
    private fun dropLeadingCodes(title: String): String {
        val w = title.split(' ').filter { it.isNotBlank() }.toMutableList()
        while (w.size > 1 && w[0].length <= 2) w.removeAt(0)
        return w.joinToString(" ")
    }

    /**
     * مطابقة الاسم على تهذيب التهذيب: الاسم لازم يكون **جزء متصل** من عنوان ترجمة **واحدة**.
     * لو لقى أكتر من ترجمة بيرجّع null — مش بيختار ولا بيرجّح (نفس قاعدة البادئة الفريدة).
     */
    private fun lookupTahdhib(k: String): Hit? {
        val w = k.split(' ').filter { it.isNotEmpty() }
        if (w.size < 2) return null
        val t = tindex()
        if (t.entries.isEmpty()) return null
        // قوايم «بن» و«عبد» فيها آلاف؛ بنبدأ من أندر كلمة في الاسم.
        var list: IntArray? = null
        for (tok in w.toSet()) {
            val l = t.postings[tok] ?: return null
            if (list == null || l.size < list.size) list = l
        }
        val ids = list ?: return null
        val needle = " " + k + " "
        var found: TEntry? = null
        for (id in ids) {
            val e = t.entries[id]
            if ((" " + e.key + " ").contains(needle)) {
                if (found != null) return null
                found = e
            }
        }
        val e = found ?: return null
        return Hit(e.num, e.title, null, e.source, e.title, BY_TAHDHIB)
    }

    /** أول موضع في مصفوفة مرتّبة لمفتاح ≥ [x]. */
    private fun lower(sk: Array<String>, x: String): Int {
        var lo = 0
        var hi = sk.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (sk[mid] < x) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** رقم الترجمة واسمها من عنوانها: «١٢٣ أحمد بن … صدوق من العاشرة» → (١٢٣، «أحمد بن …»). */
    private fun splitTitle(title: String): Pair<Int, String>? {
        val t = title.trim()
        var i = 0
        while (i < t.length && (t[i] in '0'..'9' || t[i] in '٠'..'٩')) i++
        if (i == 0) return null
        var num = 0
        for (c in 0 until i) {
            val ch = t[c]
            val d = if (ch in '0'..'9') ch - '0' else ch - '٠'
            if (d < 0 || d > 9) return null
            num = num * 10 + d
        }
        val nm = t.substring(i).trim()
        if (nm.isEmpty() || num <= 0) return null
        return Pair(num, nm)
    }

    /** سطر الشاشة تحت الراوي: حال من المصدر، أو السطر الصريح. */
    fun lineFor(name: String): String {
        val h = lookup(name) ?: return "حال هذا الراوي غير متاح في المصادر المشحونة"
        // الترجمة موجودة في تهذيب التهذيب، والحال مش فيه: بنقول الترجمة، وما بنقولش حال.
        if (h.by == BY_TAHDHIB) return tahdhibLine(h.source, h.num)
        val phrase = h.phrase ?: return "حال هذا الراوي غير متاح في المصادر المشحونة"
        // المطابقة بالاسم استنتاج، والفرق بيبان للمستخدم: التراجم بتتطابق بالاسم مش بسرد صريح.
        val how = if (h.by == BY_NAME) " (مطابقة بالاسم: الترجمة رقم " + h.num + ")" else ""
        return "من نصّ " + h.source + how + ": «" + phrase + "»"
    }

    /** سطر الترجمة اللي في تهذيب التهذيب: رقمها وملفها صريحين، والحال «مش في المصدر». */
    fun tahdhibLine(source: String, num: Int): String =
        "الترجمة في " + source + " رقم " + num + " (مطابقة بالاسم) — الحال مش في المصدر"

    /**
     * مفتاح الترجمة والبحث: [NarratorKey] مش التطبيع وحده.
     *
     * التطبيع بيسيب إعراب الاسم («أبي هريرة» ≠ «أبو هريرة»)، فتراجم كتير كانت ما بتطابقش أسماء الأسانيد
     * وهي نفس الشخص. المفتاح الموحَّد بيردّ الحالات لكلمة واحدة (وقياسه في NarratorKeyTest).
     */
    private fun key(name: String): String = NarratorKey.of(name)
    /** مفتاح مطابقة مرن: أ/ا وى/ي وة/ه واحدة، والتشكيل مش موجود في الطرفين. */
    private fun rankRegex(r: String): Regex {
        val sb = StringBuilder()
        for (c in r) {
            when (c) {
                'ا' -> sb.append("[اأإآٱ]")
                'ه' -> sb.append("[هة]")
                'ي' -> sb.append("[يى]")
                else -> sb.append(Regex.escape(c.toString()))
            }
        }
        return Regex("(?:^|[\\s:،.()\\-])(?:" + sb.toString() + ")(?:$|[\\s:،.()\\-])")
    }

    private fun stripTashkeel(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            val t = c.code
            if (t in 0x064B..0x065F || t == 0x0670 || t == 0x0640 || t in 0x06D6..0x06ED) continue
            sb.append(c)
        }
        return sb.toString()
    }

    /**
     * الرتبة كما كتبها المصدر — **الجملة كاملة** من أول لفظ الرتبة لآخر الترجمة.
     *
     * قبل كده كانت بترجّع لفظ الرتبة وحده: «ثقة» من نص «ثقة إلا في عكرمة» بتقلب المعنى.
     * الجملة كاملة (بحد ١٢٠ حرفًا) بتحفظ الاستثناء والشرط زي ما المصدر قالهم.
     */
    private fun rankIn(text: String): String? {
        val flat = stripTashkeel(text)
        for (p in PATTERNS) {
            val m = p.find(flat) ?: continue
            var from = m.range.first
            while (from < flat.length && (flat[from] == ':' || flat[from] == '،' || flat[from] == '.' || flat[from].isWhitespace())) from++
            var to = minOf(flat.length, from + 120)
            if (to < flat.length) {  // ما نقطعش كلمة في نص المصدر
                val sp = flat.lastIndexOf(' ', to)
                if (sp > from) to = sp
            }
            var g = flat.substring(from, to).trim().trim(':', '،', '.', '(', ')', '-')
            if (g.isEmpty()) continue
            if (to < flat.length) g = g + "…"
            return g
        }
        return null
    }

    private fun load(): Map<String, Hit> {
        index?.let { return it }
        synchronized(this) {
            index?.let { return it }
            val out = HashMap<String, Hit>(1 shl 13)
            for (f in RANK_FILES) {
                val js = reader(f) ?: continue
                // الملف بيبدأ بـ `DB.dp["rijal_taqrib_1"]={` — أول قوس مربع في السطر ده مش بداية الـJSON،
                // والبحث عن `{` أو `[` كان بيوقّف على `["rijal_taqrib_1"]` فالفهرس كان بيفضل فاضي.
                val start = js.indexOf('{')
                if (start < 0) continue
                val root = try {
                    Json(js.substring(start)).parsePrefix()
                } catch (e: Exception) {
                    // ملف رتب مش بيتقرأ = رجال غايبين من الفهرس بلا أثر.
                    ErrLog.log("RIJAL", "rank file unreadable " + f + ": " + e.javaClass.simpleName)
                    null
                } ?: continue
                val pairs = ArrayList<Pair<String, String>>(1 shl 13)
                collect(root, pairs, 0)
                val label = f.substringAfterLast('/')
                for ((n, t) in pairs) {
                    val (num, nm) = splitTitle(n) ?: continue
                    val k = key(nm)
                    if (k.isEmpty() || out.containsKey(k)) continue
                    // الترجمة بتتسجّل حتى لو المصدر ما ذكرش رتبة: الاسم والرقم حقيقة من المصدر،
                    // والرتبة null معناها «المصدر ما قالش»، والواجهة بتقول السطر الصريح.
                    // الرتبة في تقريب التهذيب مكتوبة في **عنوان** الترجمة («… صدوق من العاشرة»)،
                    // والجسم فيه سنة الوفاة. الكود كان بيدوّر في الجسم بس، فـ٧ من كل ١٠ تراجم
                    // كانت بتطلع «غير متاح» ورتبتها مكتوبة في المصدر. العنوان الأول، والجسم بديل.
                    out[k] = Hit(num, nm, rankIn(nm + " " + t), label, t.take(240), BY_EXACT)
                }
            }
            index = out
            sortedKeys = out.keys.sorted().toTypedArray()
            return out
        }
    }

    /** المشي العام على شكل الملف: بناخد كل زوج (اسم، نص) ونسيب الشكل نفسه مش متعاقد عليه. */
    private fun collect(node: Any?, out: MutableList<Pair<String, String>>, depth: Int) {
        if (depth > 6 || out.size > 400000) return
        when (node) {
            is Map<*, *> -> {
                var name: String? = null
                var text: String? = null
                for ((k, v) in node) {
                    val ks = k?.toString() ?: ""
                    if (v is String && name == null && ks in NAME_KEYS) { name = v; continue }
                    if (v is String && text == null && v.length > 8 && ks !in NAME_KEYS) text = v
                }
                if (name != null && text != null) out.add(Pair(name, text))
                else for ((_, v) in node) if (v is Map<*, *> || v is List<*>) collect(v, out, depth + 1)
            }
            is List<*> -> {
                if (node.size == 2 && node[0] is String && node[1] is String) {
                    val a = node[0] as String
                    val b = node[1] as String
                    if (a.isNotBlank() && b.length > 8) out.add(Pair(a, b))
                } else for (x in node) if (x is Map<*, *> || x is List<*>) collect(x, out, depth + 1)
            }
            else -> {}
        }
    }

    private val NAME_KEYS = setOf("n", "name", "k", "t", "title", "اسم")
}
