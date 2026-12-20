/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.Json
import zadcore.SearchNorm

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
 */
object Rijal {

    /** ترجمة واحدة: الرتبة كما وردت، والملف اللي جاية منه، وأول النص للتحقق. */
    class Hit(val phrase: String, val source: String, val entry: String)

    /** الملفات اللي بنستخرج منها الحال، بالأولوية. */
    private val RANK_FILES = listOf(
        "data/dp/rijal_taqrib_1.js",
        "data/dp/rijal_taqrib_2.js",
        "data/dp/rijal_taqrib_3.js",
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

    @Volatile private var index: Map<String, Hit>? = null

    /** عدد التراجم اللي اتقرت فعلًا — صفر معناها مفيش مصدر، وده اللي الشاشة بتقوله. */
    fun entries(): Int = load().size

    fun available(): Boolean = load().isNotEmpty()

    /** تحميل مسبق من خيط خلفي: أول فتح لراوي مش هيستنى قراءة الملفات على الـmain. */
    fun warm(): Int = load().size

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
        return idx[short]
    }

    /** سطر الشاشة تحت الراوي: حال من المصدر، أو السطر الصريح. */
    fun lineFor(name: String): String {
        val h = lookup(name) ?: return "حال هذا الراوي غير متاح في المصادر المشحونة"
        return "من نصّ " + h.source + ": «" + h.phrase + "»"
    }

    private fun key(name: String): String = SearchNorm.norm(name).trim()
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

    private fun rankIn(text: String): String? {
        val flat = stripTashkeel(text)
        for (p in PATTERNS) {
            val m = p.find(flat) ?: continue
            val g = m.groupValues[0].trim().trim(':', '،', '.', '(', ')', '-')
            if (g.isNotEmpty()) return g
        }
        return null
    }

    private fun load(): Map<String, Hit> {
        index?.let { return it }
        synchronized(this) {
            index?.let { return it }
            val out = HashMap<String, Hit>(1 shl 15)
            for (f in RANK_FILES) {
                val js = BookPack.volumeJs(f) ?: continue
                val start = js.indexOfFirst { it == '{' || it == '[' }
                if (start < 0) continue
                val root = try {
                    Json(js.substring(start)).parsePrefix()
                } catch (e: Exception) {
                    // ملف رتب مش بيتقرأ = رجال غايبين من الفهرس بلا أثر.
                    ErrLog.log("RIJAL", "rank file unreadable " + f + ": " + e.javaClass.simpleName)
                    null
                } ?: continue
                val pairs = ArrayList<Pair<String, String>>(1 shl 14)
                collect(root, pairs, 0)
                val label = f.substringAfterLast('/')
                for ((n, t) in pairs) {
                    val k = key(n)
                    if (k.isEmpty() || out.containsKey(k)) continue
                    val rank = rankIn(t) ?: continue
                    out[k] = Hit(rank, label, t.take(240))
                }
            }
            index = out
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
