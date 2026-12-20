/* © زاد المسلم · 2026 */
package zadcore

/**
 * محرك أسئلة محسوب — أوفلاين، فوق المصحف والأحاديث المشحونة. **حساب مش توليد**: كل رقم هنا ناتج عدّ
 * على نص مشحون، وكل جواب معاه مواضعه وطريقة حسابه مكتوبة.
 *
 * أربع أنواع:
 *  ١) عددي: «كم مرة ذكر الصبر في القرآن» → رقم + المواضع.
 *  ٢) وجود/تصنيف: «آيات السجدة» · «السور المكية» → قائمة المواضع من بيانات المصحف نفسها.
 *  ٣) قوائم موضوعية: «أحاديث عن بر الوالدين» → مواضع + مراجع.
 *  ٤) مقارنة: «أكثر سورة فيها ذكر الرحمة» → الأعلى وعدده واللي بعده.
 *
 * اللي مش مفهوم أو مش محسوب: [AskAnswer.understood] = false و[AskAnswer.alternatives] فيه أقرب سؤالين.
 * مفيش تخمين رقم: أي نطاق مش موجود في البيانات بيرجّع «مش قادر أحسب ده» بدل رقم.
 *
 * التطبيع: [SearchNorm] نفسه اللي البحث الذكي بيستخدمه — مفيش نسخة تانية. المطابقة على **جذر الكلمة**
 * بعد التطبيع وشيل السوابق واللواحق وحروف العلة، فالصبر/الصابرين/صبروا بيقابلوا بعض.
 */

/** مصدر النصوص اللي المحرك بيقرأ منه. التطبيق بيركّبه على الباك + الأصول، والتست على نصوص اصطناعية. */
interface Reader {
    /** كل المسارات المتاحة (مش لازم تُقرأ كلها). */
    fun paths(): List<String>
    /** نص المسار، أو null لو مش موجود/تالف. */
    fun text(path: String): String?
    /**
     * هل المسار مقروء؟ الافتراضي بيجرّب النص — التطبيق بيجاوب من خريطة البصمات من غير فك ضغط.
     * 2026-12-12: من غير السؤال ده، [AskData.build] كان بيسكت على كل مسار مش حديث.
     */
    fun readable(path: String): Boolean = text(path) != null
    /** كتالوج الكتب (اسم للعرض + مسارات أجزائه + مفاتيح DB) — فاضي معناها نطاق «كتاب معيّن» مش مدعوم. */
    fun catalog(): List<AskBook> = emptyList()
}

/** كتاب في الكتالوج: اسمه اللي المستخدم بيكتبه، مسارات أجزائه، ومفاتيح DB.oi جوه كل جزء. */
class AskBook(val name: String, val paths: List<String>, val dbKeys: List<String> = emptyList(), val author: String = "")

/** أنواع الأسئلة الأربعة. [AskKind.values] هو عدد الأنواع المدعومة المقيس. */
enum class AskKind(val label: String) {
    COUNT("عددي"),
    CLASSIFY("وجود/تصنيف"),
    TOPIC("قوائم موضوعية"),
    COMPARE("مقارنة")
}

/** نطاق السؤال. */
enum class AskScope(val label: String) {
    QURAN("القرآن"),
    HADITH("الأحاديث"),
    BOOK("كتاب"),
    ALL("القرآن والأحاديث")
}

/** وحدة الرقم اللي بيترجع. */
enum class AskUnit(val label: String) {
    OCCURRENCE("مرة"),
    AYAH("آية"),
    HADITH("حديث"),
    SURAH("سورة"),
    SECTION("فصل"),
    PLACE("موضع")
}

/**
 * موضع واحد في الدليل. [surah]/[ayah] للفتح في المصحف، [book]/[num] للفتح في كتاب حديث،
 * و[ref] مفتاح ثابت للاختبار («2:153» · «bukhari:1»).
 */
class AskPos(
    val label: String,
    val ref: String,
    val text: String,
    val surah: Int = 0,
    val ayah: Int = 0,
    val book: String = "",
    val num: Int = 0
)

/** جواب واحد. */
class AskAnswer(
    val question: String,
    val kind: AskKind?,
    val scope: AskScope?,
    val number: Int,
    val unit: AskUnit?,
    val note: String,
    val method: String,
    val positions: List<AskPos>,
    val truncated: Boolean,
    val alternatives: List<String>,
    val understood: Boolean,
    /** إجابة إجمالية (عدد المصحف/الكتاب كله): رقم + سطر «إجمالي …»، وبلا قائمة مواضع بالتصميم. */
    val total: Boolean = false,
    /** اسم وحدة المواضع المعروضة: آية · حديث · سورة · فصل. */
    val posLabel: String = "موضع"
)

/** خطة السؤال بعد التحليل — نوع + موضوع + نطاق. */
class AskPlan(
    val kind: AskKind,
    val scope: AskScope,
    val topic: List<String>,
    val unit: AskUnit,
    val collection: String? = null,
    val book: String? = null,
    val classKey: String? = null
)

/**
 * جذر الكلمة العربية للعدّ. مبني على [SearchNorm] (تطبيع واحد للتطبيق كله)، وبعده قواعد ثابتة:
 *  ١) أسماء الله بأشكالها (الله · بالله · والله · لله · تالله) → «اله».
 *  ٢) سابقة تعريف/عطف (وال · بال · كال · فال · لل · ال · و · ف) لو الباقي ٣ حروف أو أكتر.
 *  ٣) لاحقة (هما · هم · هن · ها · كم · كن · نا · ني · ات · ون · ين · ان · وا · ه · ك · ي) بنفس الشرط.
 *  ٤) وزن فاعل (صابر → صبر) ووزن فعال (كتاب → كتب).
 *  ٥) فعل مضارع/أمر من ٤ حروف (يصبر · اصبر · تصبر · نصبر → صبر).
 *  ٦) كلمة ٣ حروف آخرها علة (صلا → صل · صلوا → صل).
 *
 * الحدود المعروفة (مقيسة، مش مخفية): الصيام/صوم/صام بيفضلوا مفاتيح مختلفة، والرحيم مش بيدخل مع
 * الرحمة. الرقم في الجواب هو عدّ المفتاح ده بالظبط، والجواب بيطبع المفتاح ومواضعه، فالحساب مكشوف.
 * مفيش سابقة بحرف واحد ب/ك/ل: «كتاب» كانت هتبقى «تاب» والجذر يغلط.
 */
object ArWord {
    private val PREFIX = listOf("وال", "بال", "كال", "فال", "لل", "ال", "و", "ف")
    private val SUFFIX = listOf("هما", "هم", "هن", "ها", "كم", "كن", "نا", "ني", "ات", "ون", "ين", "ان", "وا", "ه", "ك", "ي")
    private val SPECIAL = mapOf(
        "الله" to "اله", "لله" to "اله", "بالله" to "اله", "والله" to "اله",
        "فالله" to "اله", "تالله" to "اله", "اللهم" to "اله",
        // أسماء الله: «الرحمن» مش عدّ لكلمة «رحمة»، و«الرحيم» كذلك. الرسم العثماني بيكتب «ٱلرَّحۡمَٰن» بألف
        // خنجرية، فبتوصل هنا «رحمان» — والمفتاح واحد للشكلين.
        "الرحمن" to "رحمن", "الرحمان" to "رحمن", "بالرحمن" to "رحمن", "بالرحمان" to "رحمن",
        "والرحمن" to "رحمن", "والرحمان" to "رحمن", "للرحمن" to "رحمن", "للرحمان" to "رحمن",
        "فالرحمن" to "رحمن", "فالرحمان" to "رحمن",
        "الرحيم" to "رحيم", "بالرحيم" to "رحيم", "والرحيم" to "رحيم"
    )

    /**
     * الرسم العثماني بيكتب الألف الطويلة في بعض الكلمات «ألف خنجرية» (U+0670) زي «مَلَٰٓئِكَة» — من غير
     * حرف ألف. [SearchNorm] بيشيلها كتشكيل، فالكلمة تطلع «مليكه» والموضوع «ملايكه» وما يتقابلوش. هنا
     * بنحوّلها لألف **قبل** التطبيع، والمطبع نفسه ما اتغيّرش (فهرس البحث المشحون مبني عليه).
     */
    fun pre(text: String): String = text.replace('\u0670', 'ا')

    /**
     * معجم الجذور المشحون (`ar-stems.tsv` — ١٤٥٬٨٩٠ مدخلًا: كلمة ← جذع + تكرار) بيركّبه التطبيق عند الإقلاع.
     * المحور في `core` بيفضل نقي وبلا قراءة ملفات: لو محدش ركّب معجم، السلوك القديم (قواعد بس) زي ما هو.
     * المدخل هنا مطبَّع بـ[SearchNorm]، فالمفاتيح بتتطبّع عند التحميل في الطرف اللي بيركّب.
     */
    @Volatile var lexicon: ((String) -> String?)? = null

    /** الجذر المعدود لكلمة واحدة (المدخل مفروض مطبَّع مسبقًا بـ[SearchNorm]). */
    fun root(word: String): String {
        val sp = SPECIAL[word]
        if (sp != null) return sp
        /* المعجم الأول، والقواعد بديل: الجذع المشحون أصح من إزالة سوابق/لواحق بالحدس. */
        val lex = lexicon?.invoke(word)
        if (!lex.isNullOrBlank()) return lex
        var w = word
        for (p in PREFIX) if (w.length - p.length >= 3 && w.startsWith(p)) { w = w.substring(p.length); break }
        for (s in SUFFIX) if (w.length - s.length >= 3 && w.endsWith(s)) { w = w.substring(0, w.length - s.length); break }
        if (w.length == 4 && w[1] == 'ا') w = "" + w[0] + w.substring(2)
        if (w.length >= 4 && w[2] == 'ا') w = w.substring(0, 2) + w.substring(3)
        if (w.length == 4 && (w[0] == 'ا' || w[0] == 'ي' || w[0] == 'ت' || w[0] == 'ن')) w = w.substring(1)
        if (w.length == 3 && (w[2] == 'ا' || w[2] == 'و' || w[2] == 'ي')) w = w.substring(0, 2)
        return if (w.length >= 2) w else word
    }

    /** الجذر بعد التطبيع مباشرة — للاستخدام من خارج المحرك. */
    fun rootOf(word: String): String = root(SearchNorm.norm(pre(word)))
}

/** محلّل السؤال: نص عربي حر → [AskPlan]. نقي: مفيش قراءة بيانات ولا آثار جانبية. */
object AskParse {
    /** كلمات وظيفة/سؤال/نطاق مش موضوع. مطبَّعة بـ[SearchNorm] (ة→ه · أإآ→ا · ى→ي). */
    private val STOP: Set<String> = setOf(
        "في", "من", "علي", "الي", "عن", "هذه", "هذا", "هذي", "التي", "الذي", "الذين", "ما", "لا", "ثم",
        "قد", "كل", "بين", "مع", "او", "و", "هو", "هي", "ان", "انا", "كان", "كانت", "يكون", "هل", "يا",
        "اي", "ايه", "ايات", "ايه", "حديث", "احاديث", "سوره", "سور", "مره", "مرات", "ذكر", "ذكرت",
        "ورد", "وردت", "تكرر", "تكررت", "عدد", "كم", "كتاب", "الكتب", "المكتبه", "موضوع", "حول",
        "فيها", "فيه", "عليها", "عليه", "به", "له", "لي", "بها", "لها", "اللي", "ايه", "قائمه", "مواضع",
        "اذكر", "هات", "اعرض", "السجده", "سجده", "المكيه", "المدنيه", "مكيه", "مدنيه", "اكثر", "اكتر",
        "القران", "المصحف", "الكريم", "الحديث", "الشريف", "صحيح", "سنن", "كتاب", "الايات", "الاحاديث"
    )
    private val COLL: Map<String, String> = mapOf(
        "البخاري" to "bukhari", "بخاري" to "bukhari",
        "مسلم" to "muslim",
        "الترمذي" to "tirmidhi", "ترمذي" to "tirmidhi",
        "رياض" to "riyad", "الصالحين" to "riyad",
        "الاربعين" to "arbaeen", "النوويه" to "arbaeen"
    )
    private val LIST_MARK = listOf("اذكر", "هات", "اعرض", "قائمه", "الايات اللي", "الايات التي", "ايه الايات", "ما ورد", "مواضع", "احاديث عن", "ايات عن", "احاديث في", "ايات في", "احاديث فيها", "ايات فيها", "احاديث تتكلم عن")

    fun plan(question: String, books: List<AskBook> = emptyList()): AskPlan? {
        val n = SearchNorm.norm(question)
        if (n.isBlank()) return null
        val toks = n.split(' ').filter { it.isNotEmpty() }
        val raw = question.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val joined = " " + toks.joinToString(" ") + " "
        fun has(w: String) = toks.contains(w)
        fun hasPhrase(p: String) = joined.contains(" " + p + " ")

        // ١) النطاق
        var scope = AskScope.ALL
        var collection: String? = null
        var book: AskBook? = null
        var scoped = false
        for (t in toks) if (t == "القران" || t == "المصحف") { scope = AskScope.QURAN; scoped = true; break }
        if (!scoped) for (t in toks) { val c = COLL[t]; if (c != null) { collection = c; scope = AskScope.HADITH; scoped = true; break } }
        if (!scoped && books.isNotEmpty()) {
            var bestLen = 0
            for (b in books) {
                val bn = SearchNorm.norm(b.name)
                if (bn.length >= 6 && n.contains(bn) && bn.length > bestLen) { book = b; bestLen = bn.length }
            }
            if (book != null) { scope = AskScope.BOOK; scoped = true }
        }
        if (!scoped) scope = if (has("حديث") || has("احاديث")) AskScope.HADITH else if (has("ايه") || has("ايات") || has("الايه") || has("الايات") || has("سوره") || has("سور") || has("السور")) AskScope.QURAN else AskScope.ALL

        // ٢) النوع
        val classKey = when {
            hasPhrase("السور المكيه") || hasPhrase("سور مكيه") || hasPhrase("السور المكية") -> "makkia"
            hasPhrase("السور المدنيه") || hasPhrase("سور مدنيه") || hasPhrase("السور المدينة") -> "madania"
            hasPhrase("ايات السجده") || hasPhrase("آيات السجدة") || hasPhrase("ايه السجده") -> "sajda"
            (has("مكيه") || has("مكية")) && (has("سوره") || has("سور") || has("السور")) -> "makkia"
            (has("مدنيه") || has("مدينة")) && (has("سوره") || has("سور") || has("السور")) -> "madania"
            has("سجده") && (has("ايه") || has("ايات")) -> "sajda"
            else -> null
        }
        val kind: AskKind = when {
            classKey != null -> AskKind.CLASSIFY
            has("اكثر") || has("اكتر") -> AskKind.COMPARE
            has("كم") || has("عدد") -> AskKind.COUNT
            LIST_MARK.any { hasPhrase(it) } -> AskKind.TOPIC
            else -> null
        } ?: return null

        // ٣) الوحدة
        val unit = when {
            has("مره") || has("مرات") -> AskUnit.OCCURRENCE
            has("ايه") || has("ايات") -> AskUnit.AYAH
            has("حديث") || has("احاديث") -> AskUnit.HADITH
            has("سوره") || has("سور") -> AskUnit.SURAH
            else -> when (scope) { AskScope.QURAN -> AskUnit.AYAH; AskScope.HADITH -> AskUnit.HADITH; else -> AskUnit.PLACE }
        }

        // ٤) الموضوع: الكلمات الباقية بعد كلمات الوظيفة والنطاق
        val bookWords = HashSet<String>()
        if (book != null) for (w in SearchNorm.norm(book.name).split(' ')) if (w.isNotEmpty()) bookWords.add(w)
        val topic = ArrayList<String>()
        for ((i, t) in toks.withIndex()) {
            if (t in STOP || t in bookWords) continue
            if (COLL.containsKey(t)) continue
            if (t.length < 2) continue
            if (t.all { it in '0'..'9' }) continue
            topic.add(if (i < raw.size && SearchNorm.norm(raw[i]) == t) raw[i] else t)
        }
        if (kind == AskKind.CLASSIFY) return AskPlan(kind, AskScope.QURAN, emptyList(), unit, classKey = classKey)
        if (topic.isEmpty() && unit != AskUnit.AYAH && unit != AskUnit.SURAH && unit != AskUnit.HADITH) return null
        if (kind == AskKind.TOPIC && topic.isEmpty()) return null
        return AskPlan(kind, scope, topic, unit, collection = collection, book = book?.name)
    }
}

/** آية في الفهرس. */
class AskAyah(val surah: Int, val name: String, val ayah: Int, val type: String, val text: String)
/** حديث في الفهرس. [book] مفتاح المجموعة (bukhari · muslim · tirmidhi · arbaeen · riyad). */
class AskHadith(val book: String, val bookName: String, val num: Int, val kitab: String, val bab: String, val text: String)
/** سورة في الفهرس. */
class AskSurah(val n: Int, val name: String, val type: String, val total: Int)

/** فهرس المحرك: المصحف كامل + مجموعات الحديث + الكتالوج. بيتقرأ مرة ويتعاد استخدامه. */
class AskIndex internal constructor(
    val ayahs: List<AskAyah>,
    val surahs: List<AskSurah>,
    val hadiths: List<AskHadith>,
    val sujud: Set<String>,
    val books: List<AskBook>,
    val collections: Map<String, String>,
    val sources: List<String>,
    internal val reader: Reader
) {
    val isEmpty: Boolean get() = ayahs.isEmpty() && hadiths.isEmpty()
}

/** بناء الفهرس من [Reader]. أي ملف مش موجود/تالف بيتخطى ويظهر في [AskIndex.sources] كـ«ناقص: مسار». */
object AskData {
    private val HAD = Regex("(?:window\\.)?(HAD_[A-Z0-9_]+)\\s*=\\s*")

    fun build(reader: Reader): AskIndex {
        val ayahs = ArrayList<AskAyah>(6236)
        val surahs = ArrayList<AskSurah>(114)
        val hadiths = ArrayList<AskHadith>(60000)
        val books = reader.catalog()
        val collections = LinkedHashMap<String, String>()
        val sources = ArrayList<String>()

        val qjs = reader.text("quran.js")
        if (qjs != null) {
            val q = try { Quran.parse(qjs) } catch (e: Exception) { null }
            if (q != null) {
                for (s in q) {
                    surahs.add(AskSurah(s.n, s.name, s.type, s.total))
                    for ((i, v) in s.verses.withIndex()) ayahs.add(AskAyah(s.n, s.name, i + 1, s.type, v))
                }
                sources.add("quran.js")
            } else sources.add("ناقص: quran.js")
        } else sources.add("ناقص: quran.js")

        var sujud: Set<String> = emptySet()
        val pjs = reader.text("quran_pages.json")
        if (pjs != null) {
            sujud = parseSujda(pjs)
            if (sujud.isNotEmpty()) sources.add("quran_pages.json") else sources.add("ناقص: quran_pages.json")
        }

        for (p in reader.paths()) {
            if (!isHadithPath(p)) continue
            val js = reader.text(p) ?: continue
            val rows = parseHadith(p, js)
            if (rows.isEmpty()) { sources.add("ناقص: " + p); continue }
            for (r in rows) { hadiths.add(r); collections[r.book] = r.bookName }
            sources.add(p)
        }
        // 2026-12-12: كل مسار مطلوب ومش مقروء بيتسجل باسمه. الحلقة فوق بتتخطى أي مسار مش `isHadithPath`
        // بـ`continue` صامت، فكتالوج كتاب كامل (٢٠ مسار) كان بيقرا صفر جزء و`sources` بيقول «ناقص ٠».
        for (p in reader.paths()) {
            if (sources.contains(p) || sources.contains("ناقص: " + p)) continue
            if (!reader.readable(p)) sources.add("ناقص: " + p)
        }
        return AskIndex(ayahs, surahs, hadiths, sujud, books, collections, sources, reader)
    }

    /** مسار حديث؟ data/had_*.js · had_*.js · riyad.js */
    fun isHadithPath(p: String): Boolean {
        val f = p.substringAfterLast('/')
        return (f.startsWith("had_") || f == "riyad.js") && f.endsWith(".js")
    }

    /** مفتاح المجموعة من مسارها: data/had_bukhari.js → bukhari. */
    fun collectionKey(p: String): String {
        val f = p.substringAfterLast('/').removeSuffix(".js")
        return if (f.startsWith("had_")) f.removePrefix("had_") else f
    }

    private fun parseSujda(js: String): Set<String> {
        val out = HashSet<String>()
        val root = try { Jx.map(Json(js).parse()) } catch (e: Exception) { null } ?: return out
        for ((k, v) in root) {
            val key = k as? String ?: continue
            val a = Jx.list(v) ?: continue
            if (a.size < 5) continue
            if ((Jx.int(a[4]) ?: 0) == 1) out.add(key)
        }
        return out
    }

    /** مجموعتا الأشكال المشحونة: window.HAD_X {name,kits,babs,h} و DB.riyad {chapters,hadiths,src}. */
    fun parseHadith(path: String, js: String): List<AskHadith> {
        val key = collectionKey(path)
        val riyad = js.indexOf("DB.riyad=")
        if (riyad >= 0) {
            val root = try { Jx.map(Json(js.substring(riyad + "DB.riyad=".length)).parsePrefix()) } catch (e: Exception) { null } ?: return emptyList()
            val chapters = Jx.list(root["chapters"]) ?: emptyList<Any?>()
            val names = HashMap<Int, String>()
            for (c in chapters) { val m = Jx.map(c) ?: continue; val id = Jx.int(m["id"]) ?: continue; names[id] = Jx.str(m["title"]) ?: "" }
            val out = ArrayList<AskHadith>()
            for (h in Jx.list(root["hadiths"]) ?: emptyList<Any?>()) {
                val m = Jx.map(h) ?: continue
                val num = Jx.int(m["id"]) ?: continue
                val ch = Jx.int(m["ch"]) ?: 0
                val t = Jx.str(m["t"]) ?: continue
                out.add(AskHadith(key, "رياض الصالحين", num, names[ch] ?: "", "", t))
            }
            return out
        }
        val m = HAD.find(js) ?: return emptyList()
        val root = try { Jx.map(Json(js.substring(m.range.last + 1)).parsePrefix()) } catch (e: Exception) { null } ?: return emptyList()
        val name = Jx.str(root["name"]) ?: key
        val kits = Jx.strings(root["kits"]) ?: emptyList()
        val babs = Jx.strings(root["babs"]) ?: emptyList()
        val out = ArrayList<AskHadith>()
        for (r in Jx.list(root["h"]) ?: emptyList<Any?>()) {
            val a = Jx.list(r) ?: continue
            if (a.size < 4) continue
            val num = Jx.int(a[0]) ?: continue
            val kit = Jx.int(a[1]) ?: 0
            val bab = Jx.int(a[2]) ?: 0
            val t = Jx.str(a[3]) ?: continue
            out.add(AskHadith(key, name, num, kits.getOrNull(kit) ?: "", babs.getOrNull(bab) ?: "", t))
        }
        return out
    }
}

/** إحصاء قياس: بيتشغّل على أي [Reader] (الباك الحقيقي أو نصوص اصطناعية). */
class AskMeasure(
    val total: Int,
    val understood: Int,
    val byKind: Map<String, Int>,
    val failed: List<String>,
    val buildMs: Long,
    val askMs: Long,
    val ayahs: Int,
    val hadiths: Int,
    val sources: List<String>
)

/** المحرك نفسه: كل جواب من عدّ على نص، ومفيش رقم من غير دليل أو طريقة حساب. */
object QAsk {
    /** سقف المواضع اللي بترجع في جواب واحد؛ العدد الكلي بيتحسب كامل مهما كان السقف. */
    const val MAX_POS = 500

    /** ١٢٣٤ → «١٢٣٤» بالأرقام العربية الهندية، للجملة المعروضة. */
    fun arNum(n: Int): String {
        val neg = n < 0
        var v = if (neg) -n else n
        if (v == 0) return "٠"
        val sb = StringBuilder()
        while (v > 0) { sb.append(('٠' + (v % 10))); v /= 10 }
        if (neg) sb.append('-')
        return sb.reverse().toString()
    }

    /**
     * جملة القطع: لازم تقول الرقم الكامل والمعروض والسبب — ممنوع «٥٠٠» تطلع كأنها الجواب.
     * مثال: «٢٧٤١ مرة، معروض أول ٥٠٠ آية — القائمة بتتقطع عند ٥٠٠».
     */
    fun truncNote(number: Int, unit: AskUnit?, shown: Int, posLabel: String): String {
        val u = unit?.label ?: ""
        return arNum(number) + " " + u + "، معروض أول " + arNum(shown) + " " + posLabel +
            " — القائمة بتتقطع عند " + arNum(MAX_POS)
    }

    fun supportedKinds(): Int = AskKind.values().size

    fun ask(index: AskIndex, question: String): AskAnswer {
        val plan = AskParse.plan(question, index.books)
        if (plan == null) return AskAnswer(question, null, null, -1, null, NOT_COMPUTED, "", emptyList(), false, nearest(null), false)
        return when (plan.kind) {
            AskKind.CLASSIFY -> classify(index, question, plan)
            AskKind.COUNT -> count(index, question, plan)
            AskKind.TOPIC -> listOf(index, question, plan)
            AskKind.COMPARE -> compare(index, question, plan)
        }
    }

    /** نقطة القياس: فهرس من [reader] + مجموعة أسئلة → إحصاءات. */
    fun measure(reader: Reader, questions: List<String>): AskMeasure {
        val t0 = System.currentTimeMillis()
        val index = AskData.build(reader)
        val t1 = System.currentTimeMillis()
        var ok = 0
        val by = LinkedHashMap<String, Int>()
        for (k in AskKind.values()) by[k.label] = 0
        val failed = ArrayList<String>()
        for (q in questions) {
            val a = ask(index, q)
            if (a.understood && a.number >= 0) {
                ok++
                val k = a.kind?.label
                if (k != null) by[k] = (by[k] ?: 0) + 1
            } else failed.add(q)
        }
        return AskMeasure(questions.size, ok, by, failed, t1 - t0, System.currentTimeMillis() - t1,
            index.ayahs.size, index.hadiths.size, index.sources)
    }

    const val NOT_COMPUTED = "مش قادر أحسب ده من النص المشحون."

    private fun no(q: String, scope: AskScope?, kind: AskKind?): AskAnswer =
        AskAnswer(q, kind, scope, -1, null, NOT_COMPUTED, "", emptyList(), false, nearest(scope), false)

    /** أقرب سؤالين مفهومين — أمثلة من الأنواع الأربعة، بيفضّل نفس النطاق. */
    fun nearest(scope: AskScope?): List<String> {
        val all = listOf(
            "كم مرة ذكر الصبر في القرآن" to AskScope.QURAN,
            "كم آية فيها ذكر الملائكة" to AskScope.QURAN,
            "آيات السجدة" to AskScope.QURAN,
            "السور المكية" to AskScope.QURAN,
            "أحاديث عن بر الوالدين" to AskScope.HADITH,
            "كم حديث في صحيح البخاري" to AskScope.HADITH,
            "أكثر سورة فيها ذكر الرحمة" to AskScope.QURAN
        )
        val pick = all.filter { it.second == scope }.map { it.first }
        return (if (pick.size >= 2) pick else all.map { it.first }).take(2)
    }

    /** جذور كلمات النص بالترتيب — كلمة بكلمة، عشان العدّ يبقى عدّ كلمات مش عدّ آيات. */
    fun wordRoots(text: String): List<String> {
        val n = SearchNorm.norm(ArWord.pre(text))
        if (n.isEmpty()) return emptyList()
        val out = ArrayList<String>(n.length / 4 + 2)
        var i = 0
        val len = n.length
        while (i < len) {
            while (i < len && n[i] == ' ') i++
            var j = i
            while (j < len && n[j] != ' ') j++
            if (j > i) out.add(ArWord.root(n.substring(i, j)))
            i = j
        }
        return out
    }

    private fun rootsOf(topic: List<String>): List<String> {
        val out = ArrayList<String>(topic.size)
        for (t in topic) { val r = ArWord.root(SearchNorm.norm(ArWord.pre(t))); if (r.isNotEmpty()) out.add(r) }
        return out
    }

    private fun classify(index: AskIndex, q: String, p: AskPlan): AskAnswer {
        val key = p.classKey ?: return no(q, AskScope.QURAN, p.kind)
        if (key == "sajda") {
            if (index.sujud.isEmpty()) return no(q, AskScope.QURAN, p.kind)
            val keys = index.sujud.sortedWith(compareBy({ it.substringBefore(':').toIntOrNull() ?: 0 }, { it.substringAfter(':').toIntOrNull() ?: 0 }))
            val pos = ArrayList<AskPos>()
            for (k in keys) {
                val s = k.substringBefore(':').toIntOrNull() ?: continue
                val a = k.substringAfter(':').toIntOrNull() ?: continue
                val name = index.surahs.firstOrNull { it.n == s }?.name ?: ""
                val text = index.ayahs.firstOrNull { it.surah == s && it.ayah == a }?.text ?: ""
                pos.add(AskPos("سورة $name · آية $a", k, text, surah = s, ayah = a))
            }
            return AskAnswer(q, p.kind, AskScope.QURAN, pos.size, AskUnit.AYAH, "من ${index.ayahs.size} آية",
                "الحساب: عدّ الآيات المعلَّمة بسجدة في خريطة المصحف (quran_pages.json)، والمواضع من نص quran.js.",
                pos.take(MAX_POS), pos.size > MAX_POS, emptyList(), true, false, "آية")
        }
        if (index.surahs.isEmpty()) return no(q, AskScope.QURAN, p.kind)
        val want = if (key == "makkia") "مكيه" else "مدنيه"
        val list = index.surahs.filter { SearchNorm.norm(it.type).contains(want) }
        if (list.isEmpty()) return no(q, AskScope.QURAN, p.kind)
        val pos = list.take(MAX_POS).map { AskPos("سورة ${it.name} · ${it.total} آية", "${it.n}:0", "", surah = it.n) }
        return AskAnswer(q, p.kind, AskScope.QURAN, list.size, AskUnit.SURAH, "من ${index.surahs.size} سورة",
            "الحساب: عدّ السور اللي نوعها «${list[0].type}» في بيانات quran.js.", pos, list.size > MAX_POS, emptyList(), true, false, "سورة")
    }

    private fun count(index: AskIndex, q: String, p: AskPlan): AskAnswer {
        val roots = rootsOf(p.topic)
        when (p.scope) {
            AskScope.QURAN -> {
                if (index.ayahs.isEmpty()) return no(q, AskScope.QURAN, p.kind)
                if (roots.isEmpty() && p.unit == AskUnit.OCCURRENCE) return no(q, AskScope.QURAN, p.kind)
                if (roots.isEmpty()) {
                    return if (p.unit == AskUnit.SURAH)
                        AskAnswer(q, p.kind, AskScope.QURAN, index.surahs.size, AskUnit.SURAH, "إجمالي المصحف كله", "الحساب: عدد السور في quran.js.", emptyList(), false, emptyList(), true, true)
                    else AskAnswer(q, p.kind, AskScope.QURAN, index.ayahs.size, AskUnit.AYAH, "إجمالي المصحف كله", "الحساب: عدد الآيات في quran.js.", emptyList(), false, emptyList(), true, true)
                }
                var docs = 0
                var occ = 0
                val pos = ArrayList<AskPos>()
                for (a in index.ayahs) {
                    val wr = wordRoots(a.text)
                    if (!containsAll(wr, roots)) continue
                    docs++
                    occ += hits(wr, roots)
                    if (pos.size < MAX_POS) pos.add(AskPos("سورة ${a.name} · آية ${a.ayah}", "${a.surah}:${a.ayah}", a.text, surah = a.surah, ayah = a.ayah))
                }
                val number = if (p.unit == AskUnit.OCCURRENCE) occ else docs
                val unit = if (p.unit == AskUnit.OCCURRENCE) AskUnit.OCCURRENCE else AskUnit.AYAH
                var note = if (p.unit == AskUnit.OCCURRENCE) "في $docs آية" else "فيها $occ مرة"
                val cut = docs > MAX_POS
                if (cut) note = truncNote(number, unit, pos.size, "آية")
                return AskAnswer(q, p.kind, AskScope.QURAN, number, unit, note,
                    methodQuran(roots, index.ayahs.size), pos, cut, emptyList(), true, false, "آية")
            }
            AskScope.HADITH, AskScope.ALL -> {
                val pool = if (p.collection != null) index.hadiths.filter { it.book == p.collection } else index.hadiths
                if (p.scope == AskScope.HADITH && pool.isEmpty()) return no(q, AskScope.HADITH, p.kind)
                if (roots.isEmpty()) {
                    val lbl = if (p.collection != null && pool.isNotEmpty()) "إجمالي «" + pool[0].bookName + "» كله" else "إجمالي الأحاديث المشحونة كلها"
                    return AskAnswer(q, p.kind, p.scope, pool.size, AskUnit.HADITH, lbl, "الحساب: عدد الأحاديث في المجموعات المشحونة.", emptyList(), false, emptyList(), true, true)
                }
                var docs = 0
                var occ = 0
                val pos = ArrayList<AskPos>()
                for (h in pool) {
                    val wr = wordRoots(h.text)
                    if (!containsAll(wr, roots)) continue
                    docs++
                    occ += hits(wr, roots)
                    if (pos.size < MAX_POS) pos.add(AskPos(h.bookName + " · حديث " + h.num, h.book + ":" + h.num, snippet(h.text), book = h.book, num = h.num))
                }
                var number = docs
                var note = "فيها $occ مرة"
                var method = methodHadith(roots, pool.size)
                if (p.scope == AskScope.ALL && roots.isNotEmpty()) {
                    var qd = 0
                    var qo = 0
                    for (a in index.ayahs) { val wr = wordRoots(a.text); if (!containsAll(wr, roots)) continue; qd++; qo += hits(wr, roots) }
                    number = qd + docs
                    note = "فيها " + (qo + occ) + " مرة — منها $qd آية و$docs حديث"
                    method = "الحساب: مطابقة جذور «" + roots.joinToString(" ") + "» على ${index.ayahs.size} آية و${pool.size} حديث."
                }
                val cut = docs > MAX_POS
                if (cut) note = truncNote(number, AskUnit.HADITH, pos.size, "حديث")
                return AskAnswer(q, p.kind, p.scope, number, AskUnit.PLACE, note, method, pos, cut, emptyList(), true, false, "حديث")
            }
            AskScope.BOOK -> return bookCount(index, q, p, roots)
        }
    }

    private fun bookCount(index: AskIndex, q: String, p: AskPlan, roots: List<String>): AskAnswer {
        val b = index.books.firstOrNull { it.name == p.book } ?: return no(q, AskScope.BOOK, p.kind)
        if (roots.isEmpty()) return no(q, AskScope.BOOK, p.kind)
        var docs = 0
        var occ = 0
        var sections = 0
        val pos = ArrayList<AskPos>()
        for (path in b.paths) {
            val js = index.reader.text(path) ?: continue
            for (sec in sectionsOf(js, b)) {
                sections++
                val wr = wordRoots(sec.second)
                if (!containsAll(wr, roots)) continue
                docs++
                occ += hits(wr, roots)
                if (pos.size < MAX_POS) pos.add(AskPos(sec.first, path + "#" + sec.first, snippet(sec.second)))
            }
        }
        if (sections == 0) return no(q, AskScope.BOOK, p.kind)
        return AskAnswer(q, p.kind, AskScope.BOOK, if (p.unit == AskUnit.OCCURRENCE) occ else docs,
            if (p.unit == AskUnit.OCCURRENCE) AskUnit.OCCURRENCE else AskUnit.SECTION,
            "في $docs فصل من $sections",
            "الحساب: عدّ كلمات من جذور «" + roots.joinToString(" ") + "» في متن «" + b.name + "» كله ($sections فصل).",
            pos, docs > MAX_POS, emptyList(), true, false, "فصل")
    }

    private fun listOf(index: AskIndex, q: String, p: AskPlan): AskAnswer {
        val a = count(index, q, p)
        if (!a.understood) return a
        return AskAnswer(q, AskKind.TOPIC, a.scope, a.number, a.unit, a.note, a.method, a.positions, a.truncated, emptyList(), true)
    }

    private fun compare(index: AskIndex, q: String, p: AskPlan): AskAnswer {
        val roots = rootsOf(p.topic)
        if (roots.isEmpty() || index.ayahs.isEmpty()) return no(q, AskScope.QURAN, p.kind)
        val scores = LinkedHashMap<Int, Int>()
        val per = HashMap<Int, MutableList<AskAyah>>()
        for (a in index.ayahs) {
            val wr = wordRoots(a.text)
            if (!containsAll(wr, roots)) continue
            scores[a.surah] = (scores[a.surah] ?: 0) + hits(wr, roots)
            per.getOrPut(a.surah) { ArrayList() }.add(a)
        }
        if (scores.isEmpty()) return no(q, AskScope.QURAN, p.kind)
        val ordered = scores.entries.sortedByDescending { it.value }
        val top = ordered[0]
        val name = index.surahs.firstOrNull { it.n == top.key }?.name ?: ""
        val pos = (per[top.key] ?: emptyList()).take(MAX_POS).map {
            AskPos("سورة ${it.name} · آية ${it.ayah}", "${it.surah}:${it.ayah}", it.text, surah = it.surah, ayah = it.ayah)
        }
        val next = ordered.drop(1).take(2).joinToString(" · ") { e ->
            val n = index.surahs.firstOrNull { it.n == e.key }?.name ?: ""
            "سورة $n: ${e.value}"
        }
        return AskAnswer(q, AskKind.COMPARE, AskScope.QURAN, top.value, AskUnit.OCCURRENCE,
            "سورة $name" + (if (next.isNotEmpty()) " — التالية: $next" else ""),
            "الحساب: عدّ كلمات جذور «" + roots.joinToString(" ") + "» في كل سورة على حدة، والأعلى هو الجواب.",
            pos, (per[top.key]?.size ?: 0) > MAX_POS, emptyList(), true, false, "آية")
    }

    private fun containsAll(words: List<String>, roots: List<String>): Boolean {
        for (r in roots) if (!words.contains(r)) return false
        return true
    }

    private fun hits(words: List<String>, roots: List<String>): Int {
        var n = 0
        for (w in words) if (roots.contains(w)) n++
        return n
    }

    private fun snippet(t: String): String {
        val s = t.trim()
        return if (s.length <= 160) s else s.substring(0, 160) + "…"
    }

    private fun methodQuran(roots: List<String>, n: Int): String =
        "الحساب: مطابقة جذور «" + roots.joinToString(" ") + "» على $n آية بعد التطبيع، والعدّ لكل كلمة مطابقة."

    private fun methodHadith(roots: List<String>, n: Int): String =
        "الحساب: مطابقة جذور «" + roots.joinToString(" ") + "» على $n حديث، والعدّ لكل كلمة مطابقة."

    /** فصول كتاب: DB.oi["key"] = [[title,text],...] أو الخريطة كلها لو المفاتيح مش معروفة. */
    private fun sectionsOf(js: String, b: AskBook): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val roots = ArrayList<Any?>()
        if (b.dbKeys.isEmpty()) {
            val m = try { Jx.map(DataJs.parse(js, "oi")) } catch (e: Exception) { null }
            if (m != null) roots.addAll(m.values)
        } else for (k in b.dbKeys) {
            val v = try { DataJs.parse(js, "oi[\"" + k + "\"]") } catch (e: Exception) { null }
            if (v != null) roots.add(v)
        }
        for (r in roots) for (s in Jx.list(r) ?: emptyList<Any?>()) {
            val a = Jx.list(s) ?: continue
            if (a.size < 2) continue
            val t = Jx.str(a[0]) ?: continue
            val x = Jx.str(a[1]) ?: ""
            out.add(Pair(t, x))
        }
        return out
    }
}
