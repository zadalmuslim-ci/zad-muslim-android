/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail

/**
 * فهرس واحد لكل محتوى التطبيق — الدمج الشامل.
 *
 * قبل كده كل شاشة كانت بتدور في مصدرها بس: «كمّل الآية» بيدور في القرآن، «بنك المعرفة» في الكتب،
 * والأذكار والأدعية والسيرة والقصص مفيش فيهم بحث خالص. اللي عنده كلمة ومش عارف هي فين كان لازم يفتح
 * شاشة شاشة. الملف ده بيحوّل كل شاشة لمصدر في فهرس واحد.
 *
 * **مصدر واحد للحقيقة (2026-12-11):** قايمة المصادر كانت مكتوبة هنا بالإيد، فكانت شاشة جديدة تتسجّل في
 * [Registry] وتغيب عن البحث. دلوقتي المصادر بتتقرا من [Registry] نفسها — الشاشة بتعلن مصدرها في
 * سطر تسجيلها ([ScreenDef.search])، والفهرس بيبني من السجل. مفيش قايمة تانية تتزامن معاه.
 *
 * وكل شاشة مسجّلة — بمصدر أو بغيره — بتدخل الفهرس بعنوانها، فأي شاشة جديدة بتظهر في «بحث شامل»
 * تلقائيًا من غير أي كود إضافي. والشاشات اللي ليها نص محفوظ في `screens_snap.json` بيتفهرس نصها كمان.
 *
 * القيود اللي مبني عليها:
 *  - أوف لاين بالكامل: بيقرأ من [Data] المشحون جوّه الـAPK. صفر بايت جديد وصفر شبكة.
 *  - مش بيعمل نسخة من النص للعرض: النص الأصلي زي ما هو، والتطبيع للبحث بس.
 *  - البناء مرة واحدة وبيتخزن؛ البحث نفسه خطي على قايمة مطبَّعة، فمفيش فهرس مقلوب بيتاكل في الرام.
 */
internal class IndexHit(
    val source: String,
    val route: String,
    val routeArg: Int,
    val title: String,
    val text: String,
    val norm: List<String>,
)

internal object ZadIndex {

    /** مصدر في الفهرس: مفتاحه في [Data]، الاسم اللي بيظهر للمستخدم، والشاشة اللي بيوصلها. */
    internal class Src(val key: String, val label: String, val route: String)

    /** اسم مجموعة الشاشات في الفهرس — الشاشة بتظهر بعنوانها تحت الاسم ده. */
    const val SCREENS = "الشاشات"

    /**
     * السجل مرة واحدة: [Registry.all] بيبني ٦٨٦ كائن، ومش معقول يتبني مع كل حرف في البحث.
     *
     * مش قارئ [Registry.extra] بقصد: ده قناة حقن للتستات (`openSabotage`/`openOne` في UiTest)، مش شاشات
     * إنتاج — كل شاشة حقيقية بتتسجّل في [Screens]/[Registry.all]. مش عيب، ولو حد حب يشوف الإضافات في البحث
     * يبقى ده قرار منتج مش إصلاح.
     *
     * 2026-12-12: بيقرا [Registry.homeEntries] مش [Registry.all] — الشاشتين المخفيين (`situation` ·
     * `ayahNow`) اتشالوا من المداخل، والقايمة واحدة في مكان واحد ([Registry.HOME_HIDDEN]). شاشة مخفية
     * من الرئيسية وظاهرة في البحث لسه بتوصل للمستخدم، فالإخفاء واحد في الاتنين.
     */
    private val registered: List<ScreenDef> by lazy { Registry.homeEntries(Registry.all()) }

    /**
     * كل مصادر المحتوى، متقراة من [Registry]: كل شاشة بتعلن مصدرها في سطر تسجيلها.
     * [route] بتاع كل مصدر هو معرّف الشاشة نفسها، فمفيش مصدر بيشاور على شاشة مش موجودة.
     */
    private val sources: List<Src> by lazy {
        val out = ArrayList<Src>()
        val seen = HashSet<String>()
        for (d in registered) {
            val s = d.search ?: continue
            if (!seen.add(s.label)) continue
            out.add(Src(s.key, s.label, d.id))
        }
        out.add(Src("@screens", SCREENS, ""))
        out
    }

    /** أسماء المصادر بترتيب العرض — الشاشة بترسمها كشرائح، فالـprobe بيقيسها. */
    fun labels(): List<String> = sources.map { it.label }

    fun routes(): Set<String> = sources.map { it.route }.filter { it.isNotEmpty() }.toSet()

    /**
     * كل شاشة مسجّلة: معرّفها وعنوانها. دي القايمة اللي بتضمن إن أي شاشة جديدة بتظهر في البحث —
     * بتتبني من [Registry] مباشرة، فمفيش شاشة محتاجة تسجيل في مكان تاني.
     */
    fun titleRoutes(): List<Pair<String, String>> = registered.map { it.id to it.title }

    /** عدد الشاشات المسجّلة — بيتطبع في شاشة البحث كرقم مقيس. */
    fun screenCount(): Int = registered.size

    /** هل المعرّف ده شاشة مسجّلة فعلًا؟ (نتيجة بحث بترجع لشاشة مش موجودة = رابط ميت) */
    fun hasRoute(id: String): Boolean = titleRoutes().any { it.first == id }

    private const val MAX_HITS = 60000
    private const val MIN_TEXT = 8
    private const val MAX_TEXT = 4000
    private val TITLE_KEYS = setOf("t", "n", "title", "name", "h", "c", "q", "باب")

    private val lock = Any()

    @Volatile private var all: List<IndexHit>? = null
    @Volatile private var bySource: Map<String, List<IndexHit>> = emptyMap()

    private fun arabicLetters(s: String): Int {
        var n = 0
        for (c in s) if (c in '\u0621'..'\u064A' || c in '\u0671'..'\u06D3') n++
        return n
    }

    private fun add(out: MutableList<IndexHit>, src: Src, arg: Int, title: String, raw: String) {
        if (out.size >= MAX_HITS) return
        val t = raw.trim()
        if (t.length < MIN_TEXT || t.length > MAX_TEXT) return
        if (arabicLetters(t) < 4) return
        out.add(IndexHit(src.label, src.route, arg, title.trim().take(120), t, zadcore.SearchNorm.forms(t)))
    }

    /** عنوان الشاشة بيدخل الفهرس بلا شروط طول: «أدوات» عنوان قصير وسليم، ومش عايزين شاشة تختفي عشانه. */
    private fun addTitle(out: MutableList<IndexHit>, id: String, title: String) {
        val t = title.trim()
        if (t.isEmpty()) return
        out.add(IndexHit(SCREENS, id, 1, "", t, zadcore.SearchNorm.forms(t)))
    }

    /** بيمشي على أي شكل JSON (map/list) وبياخد كل نص عربي. الشكل مش متعاقد عليه، فالمشي عام ومحصَّن. */
    private fun walk(node: Any?, src: Src, arg: Int, title: String, out: MutableList<IndexHit>, depth: Int) {
        if (depth > 7 || out.size >= MAX_HITS) return
        when (node) {
            is Map<*, *> -> {
                var head = title
                for ((k, v) in node) {
                    val ks = k?.toString() ?: ""
                    if (v is String && ks in TITLE_KEYS) { head = v.trim(); break }
                }
                for ((k, v) in node) {
                    val ks = k?.toString() ?: ""
                    when {
                        v is String -> if (ks !in TITLE_KEYS) add(out, src, arg, head, v)
                        v is Map<*, *> || v is List<*> -> walk(v, src, arg, head, out, depth + 1)
                    }
                }
            }
            is List<*> -> for (x in node) when {
                x is String -> add(out, src, arg, title, x)
                x is Map<*, *> || x is List<*> -> walk(x, src, arg, title, out, depth + 1)
            }
            else -> {}
        }
    }

    /** نص الشاشات المحفوظ في `screens_snap.json`: بيتفهرس مرة واحدة، وكل سطر بيرجع لشاشته. */
    private fun snapHits(out: MutableList<IndexHit>, registered: Set<String>) {
        val m = runCatching { Snaps.map }
            .onFailure {
                // 2026-12-14: فشل قراءة لقطات الشاشات كان بيقلّل نتايج البحث بلا ما حد يعرف.
                ReadFail.fail("search.snap", "screens_snap.json", it.message ?: it.javaClass.simpleName)
                ErrLog.log("search.snap", it.message ?: it.javaClass.simpleName)
            }
            .getOrNull() ?: return
        for ((id, entry) in m) {
            val sid = id?.toString() ?: continue
            if (sid !in registered) continue
            val lines = Casts.listOr((entry as? Map<*, *>)?.get("l")) ?: continue
            val src = Src("@snap", SCREENS, sid)
            for (x in lines) {
                val t = x?.toString() ?: continue
                add(out, src, 1, "", t)
            }
            if (out.size >= MAX_HITS) return
        }
    }

    /**
     * «حدث في اليوم» و«الحقائق»: كل مدخل بمصدره، وكل نتيجة بترجع لشاشته.
     *
     * 2026-12-12 (قرار المالك): قبل كده الشاشتين كانوا بيدخلوا الفهرس بعنوانهم بس — يعني اللي بيدوّر
     * على نص الحدث ما كانش يلاقيه. القايمة بتيجي من المحرّك لو محمّل، وإلا بتتفكّ من الأصل المشحون.
     * **فاضي = عطل مسجَّل، مش صفر صامت**: لو الاتنين فشلوا بيتكتب سطر في ErrLog.
     */
    private fun dailyHits(out: MutableList<IndexHit>, src: Src, rows: List<Pair<String, String>>) {
        if (rows.isEmpty()) {
            ErrLog.log("IDX", "daily source empty: " + src.key)
            return
        }
        for ((title, body) in rows) add(out, src, 1, title, body)
    }

    /** بيبني الفهرس مرة واحدة. بينده من على IO مش من الـmain. */
    fun ensure(): List<IndexHit> {
        all?.let { return it }
        synchronized(lock) {
            all?.let { return it }
            val out = ArrayList<IndexHit>(8192)
            for (src in sources) {
                if (out.size >= MAX_HITS) break
                if (src.key.startsWith("@")) continue  // مجموعات مش محتوى: بتتملى تحت
                when (src.key) {
                    "quran" -> for (si in Data.quran.indices) {
                        val sr = Data.quran[si]
                        for (vi in sr.verses.indices) add(out, src, si + 1, "سورة ${sr.name} · آية ${vi + 1}", sr.verses[vi])
                        if (out.size >= MAX_HITS) break
                    }
                    "azkar" -> {
                        val cats = Data.azkar["cats"] as? Map<*, *> ?: emptyMap<Any?, Any?>()
                        for ((cat, items) in cats) walk(items, src, 1, cat?.toString() ?: "", out, 0)
                    }
                    "dua" -> walk(Data.dua["items"], src, 1, "", out, 0)
                    "asma" -> walk(Data.asma, src, 1, "", out, 0)
                    "cities" -> walk(Data.cities, src, 1, "", out, 0)
                    "riyad" -> walk(Data.riyad, src, 1, "", out, 0)
                    "onthisday" -> {
                        val rows = OnThisDay.all().ifEmpty { OnThisDay.parse(DataStore.txtG(OnThisDay.FILE) ?: "") }
                        dailyHits(out, src, rows.map { it.title to it.text + " — المصدر: " + it.source + " " + it.sourceRef })
                    }
                    "facts" -> {
                        val rows = DailyFacts.all().ifEmpty { DailyFacts.parse(DataStore.txtG(DailyFacts.FILE) ?: "") }
                        dailyHits(out, src, rows.map { it.title to it.text + " — المصدر: " + it.source + " " + it.sourceRef })
                    }
                    else -> walk(Data.content[src.key], src, 1, "", out, 0)
                }
            }
            val ids = HashSet<String>(registered.size)
            for (d in registered) {
                // 2026-12-12 (قرار المالك): اختصارات `LegacyRoutes` تفضل جدول تحويل ومبتظهرش في نتايج
                // البحث — نتيجتها بتفتح صفحة وسيطة («هذا المدخل يفتح القسم الحالي») مش اللي المستخدم طلبه.
                if (LegacyRoutes.destinations.containsKey(d.id)) continue
                ids.add(d.id)
                addTitle(out, d.id, d.title)
            }
            snapHits(out, ids)
            val grouped = LinkedHashMap<String, MutableList<IndexHit>>()
            for (h in out) grouped.getOrPut(h.source) { ArrayList() }.add(h)
            bySource = grouped
            all = out
            return out
        }
    }

    class Result(val source: String, val route: String, val total: Int, val hits: List<IndexHit>)

    /**
     * بحث واحد على كل المصادر. بيرجّع لكل مصدر أقرب [perSource] نتيجة، وأقصر النصوص الأول
     * (النص القصير اللي فيه الكلمة أدق من صفحة طويلة فيها الكلمة مرة واحدة).
     */
    fun search(query: String, perSource: Int = 5, maxSources: Int = 32): List<Result> {
        val q = zadNormAyah(query.trim())
        if (q.length < 2) return emptyList()
        ensure()
        val res = ArrayList<Result>()
        for (src in sources) {
            val list = bySource[src.label] ?: continue
            var total = 0
            val matched = ArrayList<IndexHit>(64)
            for (h in list) {
                if (!h.norm.any { it.contains(q) }) continue
                total++
                if (matched.size < 400) matched.add(h)
            }
            if (total == 0) continue
            matched.sortBy { it.text.length }
            // مجموعة الشاشات مالهاش شاشة واحدة: كل نتيجة بترجع لشاشتها، و«افتح القسم» بيفتح أولها.
            val route = if (src.route.isNotEmpty()) src.route else (matched.firstOrNull()?.route ?: "")
            res.add(Result(src.label, route, total, matched.take(perSource)))
            if (res.size >= maxSources) break
        }
        return res
    }
}
