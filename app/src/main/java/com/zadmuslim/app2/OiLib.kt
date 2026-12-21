package com.zadmuslim.app2

import zadcore.ReadFail
import zadcore.DisplayText

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag

import zadcore.DataJs
import zadcore.Json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The OpenITI library (252 books + 32 aliases = 284 catalogue rows), metadata from the derived oi_books.json asset, texts as lzma in the pack. FailClosed throughout. */
class OiBook(val key: String, val cat: String, val name: String, val note: String, val flag: String, val lic: String, val n: Int, val idxGroup: String?,
             val src: String = "oi", val shape: String = "", val glob: String = "", val files: List<String> = emptyList(),
             val ed: String = "", val parts: List<String> = emptyList(), val aka: List<String> = emptyList(),
             /** 2026-12-21: اسم المؤلف الصريح من الكتالوج (`author_ar`). كان بيتكتب في الملف ومحدش بيقراه. */
             val authorAr: String = "")
/** صف واردة للعرض بس مش هتتعرض — السبب مسجّل، والملف ما اتلمسش. */
class OiDropped(val key: String, val name: String, val why: String)

/**
 * 2026-12-21 (قرار main، مقيس على `oi_books.json` عند `02ed4e29`):
 *  - **288 صفًا بيوصلوا للمكتبة** بعد ما الـ`volume_of` (645) والـ`alias` (1) والـ`hidden` (5) بيتشالوا في `load`.
 *  - **7 منهم `files=[]`** — المستخدم بيدوس ويلاقي لا شيء: x022 · ibnqyasma · oja · ojk · olf · bk1681 · bagh.
 *  - **4 أسماء مكررة** بين الـ288 (الطب النبوي · رياض الصالحين · وفيات الأعيان · زاد المستقنع).
 * القاعدة: بلا ملفات ⇒ مش معروض. والاسم المكرر ⇒ واحد بس: الأكتر ملفات، وعند التساوي الأوضح نسبة
 * (`note` أطول)، و«الطب النبوي» استثناء مسمّى — `ibnqytibb` هو المنسوب لابن القيم (ت ٧٥١هـ).
 * الملف ما بيتعدلش: 288 − 7 = 281 معروضًا، وصفر اسم مكرر بينهم.
 */
fun oiDisplayBooks(books: List<OiBook>): Pair<List<OiBook>, List<OiDropped>> {
    fun better(a: OiBook, b: OiBook): Boolean {
        if (a.key == "ibnqytibb") return true
        if (b.key == "ibnqytibb") return false
        if (a.files.size != b.files.size) return a.files.size > b.files.size
        return a.note.length > b.note.length
    }
    val shown = ArrayList<OiBook>(books.size)
    val dropped = ArrayList<OiDropped>()
    for (b in books) {
        if (b.files.isEmpty()) { dropped.add(OiDropped(b.key, b.name, "no-files")); continue }
        val i = shown.indexOfFirst { it.name == b.name }
        if (i < 0) { shown.add(b); continue }
        val twin = shown[i]
        if (better(b, twin)) { dropped.add(OiDropped(twin.key, twin.name, "duplicate")); shown[i] = b }
        else dropped.add(OiDropped(b.key, b.name, "duplicate"))
    }
    return Pair(shown, dropped)
}

class OiLib(val cats: List<Pair<String, String>>, val catOrder: List<String>, val tibbStrip: String, val books: List<OiBook>,
            /** alias key -> the key of the book that stays in the library. A saved bookmark or a search hit on an old name still lands. */
            val aliases: Map<String, String> = emptyMap()) {
    /**
     * ٢١ ديسمبر ٢٠٢٦ (قرار main): مفاتيح المجلدات (`omk1` · `ojl2` · `ibnqysalat1`) بتتحلّ لكتابها.
     * **خريطة تالتة، مش `aliases` ومش `aliasNames`**: `aliasNames` بتغذّي أسماء البحث، ولو دخلتها
     * ١٢٥٠ وصلة هيبقى عندنا ١٢٥٠ اسم بحث زبالة. `book()` بس هو اللي بيقراها.
     */
    var volumeAliases: Map<String, String> = emptyMap()

    /** اللي اتشال من العرض وليه — مش حذف. لو محمد سأل عن كتاب مش لاقيه، الإجابة هنا. */
    var dropped: List<OiDropped> = emptyList()
    fun book(key: String?): OiBook? {
        if (key == null) return null
        val direct = books.firstOrNull { it.key == key }
        if (direct != null) return direct
        volumeAliases[key]?.let { v -> books.firstOrNull { it.key == v }?.let { return it } }
        val target = aliases[key] ?: return null
        return books.firstOrNull { it.key == target }
    }
    /** Every name a reader might search for, alias names included, with the book it opens. */
    fun searchNames(): List<Pair<String, OiBook>> {
        val out = ArrayList<Pair<String, OiBook>>(books.size + aliases.size)
        val seen = HashSet<String>(books.size)
        for (b in books) { out.add(Pair(b.name, b)); seen.add(b.name) }
        /* Other names a reader may type for the same book (an older title, a common spelling). */
        for (b in books) for (n in b.aka) { if (seen.add(n)) out.add(Pair(n, b)) }
        for ((k, t) in aliases) {
            val b = books.firstOrNull { it.key == t } ?: continue
            val n = aliasNames[k] ?: continue
            /* A book that stays already owns this name: the alias must not point the same search word at a second book. */
            if (!seen.add(n)) continue
            out.add(Pair(n, b))
        }
        return out
    }
    var aliasNames: Map<String, String> = emptyMap()
}

object Oi {
    private fun str(x: Any?): String? = zadcore.Jx.str(x)
    private fun num(x: Any?): Int? = zadcore.Jx.int(x)

    /** Parse the derived oi_books.json asset. Any wrong shape returns null. */
    fun load(js: String): OiLib? {
        val root = try { Json(js).parse() } catch (e: Exception) { Faults.bad("oi.load", Faults.MSG_LIB, e); return null }
        if (root !is Map<*, *>) return null
        val cats = root["cats"]; val strip = root["tibbStrip"]; val bs = root["books"]
        // 2026-12-14: `cats` و`tibbStrip` بقوا **اختياريين**. الشكل المشحون (`assets/oi_books.json`) فيه
        // `books` بس — ٣٢٢ كتابًا — والقارئ كان بيرفض الملف كله عشان حقلين مش موجودين، فكل شاشات الكتب
        // بتقول «الكتالوج تلف» في التطبيق (`Assets.oi` مصدره نفس الملف، `MainActivity.kt:214`). الشكل
        // المشحون هو الحقيقة: التصنيفات بتتشتق من `cat` في كل صف، وسطر الطِّب بيتخفي.
        if (bs !is List<*>) return null
        val catOrder = ArrayList<String>(); val catPairs = ArrayList<Pair<String, String>>()
        if (cats is Map<*, *>) {
            for ((k, v) in cats) {
                if (k !is String || v !is List<*> || v.size < 2) return null
                val a = str(v[0]); val b = str(v[1])
                if (a == null || b == null) return null
                catOrder.add(k); catPairs.add(Pair(a, b))
            }
        }
        val books = ArrayList<OiBook>()
        val aliasTargets = LinkedHashMap<String, String>()
        val aliasNames = LinkedHashMap<String, String>()
        val volumeTargets = LinkedHashMap<String, String>()
        for (x in bs) {
            if (x !is Map<*, *>) return null
            val key = str(x["key"]); val cat = str(x["cat"]); val name = str(x["name"]); val n = num(x["n"])
            if (key == null || cat == null || name == null || n == null) return null
            val idx = x["idx"]
            /* A deferred entry with no twin at all is neither an alias nor a live entry. It is dropped here,
               before it can reach the library, so the user never opens a page with nothing behind it. */
            if (x["hidden"] == true || str(x["hidden"]) == "true") continue
            /* An alias points at the copy that stays in the library; its own licence row keeps the attribution. */
            /* ٢١ ديسمبر ٢٠٢٦: صف المجلد بيقول لأي كتاب بينتمي (`volume_of`). بيروح لخريطة المجلدات بس —
               مش لـ`books` (مش كتاب) ومش لـ`aliasNames` (مش اسم بحث). */
            val volOf = str(x["volume_of"])
            if (volOf != null) { volumeTargets[key] = volOf; continue }
            val al = str(x["alias"])
            if (al != null) { aliasTargets[key] = al; aliasNames[key] = name; continue }
            val files = zadcore.Jx.strings(x["files"]) ?: emptyList()
            books.add(OiBook(key, cat, name, str(x["note"]) ?: "", str(x["flag"]) ?: "", str(x["lic"]) ?: "", n,
                /* 2026-12-13: the catalogue stores the literal text "None" for books with no index group,
                   so `idx is String` turned it into a group named "None" and every such book asked the index
                   for a group that cannot exist. A placeholder string is not a group name. */
                if (idx is String && idx != "None" && idx != "null") idx else null, str(x["src"]) ?: "oi", str(x["shape"]) ?: "", str(x["glob"]) ?: "",
                files, str(x["ed"]) ?: "", zadcore.Jx.strings(x["parts"]) ?: emptyList(),
                zadcore.Jx.strings(x["aka"]) ?: emptyList(), str(x["author_ar"]) ?: ""))
        }
        // التصنيفات الغايبة بتتشتق من الكتب نفسها، بنفس ترتيب ظهورها في الملف — والاتنين (catOrder وcatPairs)
        // بيتبنوا مع بعض عشان `cats[i]` يفضل مطابق لـ`catOrder[i]` في `OiLib.kt:468`.
        if (catOrder.isEmpty()) {
            for (b in books) {
                if (b.cat.isNotBlank() && !catOrder.contains(b.cat)) {
                    catOrder.add(b.cat); catPairs.add(Pair(catLabel(b.cat), b.cat))
                }
            }
        }
        val display = oiDisplayBooks(books)
        return OiLib(catPairs, catOrder, if (strip is String) strip else "", display.first, aliasTargets).also {
            it.dropped = display.second
            it.aliasNames = aliasNames
            it.volumeAliases = volumeTargets
        }
    }

    /**
     * اسم عربي لمفتاح التصنيف. المفاتيح في الملف المشحون لاتينية (`sunna` · `fiqh` · `tibb` …)، والمستخدم
     * عربي — فالعرض من الخريطة دي، والمفتاح الغريب بيتعرض كما هو بدل ما يختفي.
     */
    fun catLabel(key: String): String = when (key) {
        "sunna" -> "السنة"
        "ibnqy" -> "ابن قيم الجوزية"
        "fiqh" -> "الفقه"
        "hist" -> "التاريخ"
        "tafsir" -> "التفسير"
        "sira" -> "السيرة"
        "soul" -> "الرقائق والسلوك"
        "lugha" -> "اللغة"
        "tibb" -> "الطب النبوي"
        "adab" -> "الأدب"
        "aqida" -> "العقيدة"
        "tajwid" -> "التجويد"
        else -> key
    }

    /** Decompressed text of one lzma entry in the pack (single-file books and the fiqh extracts). */
    fun text(path: String): String? = lz(path)

    private fun lz(path: String): String? {
        val b = BookPack.volumeBytes(path) ?: return null
        val r = LazyData.decode(b)
        return if (r is LazyData.Result.Ok) String(r.bytes, Charsets.UTF_8) else null
    }

    /** Volume list of one book: "<key>_idx.lzma" (DB.oiIdx["<key>"]), a group in oi_index.js, or — when the book has
     *  no index at all — one volume per file, titled from the file's own section titles. */
    fun volumes(book: OiBook, oiIndexJs: String): List<BookVolume>? {
        /* A "group" book (the folk epics) keeps one key per part, not "<book><NN>": each part is its own
         * "<partkey>01.lzma" + "<partkey>_idx.lzma". Resolving the book's own key finds nothing. */
        if (book.parts.isNotEmpty()) groupVolumes(book).let { if (it.isNotEmpty()) return it }
        val grp = book.idxGroup
        if (grp == null) {
            val own = lz("data/oi_lz/${book.key}_idx.lzma")
            if (own == null) return ownVolumes(book)
            val root = try { DataJs.parse(own, "oiIdx[\"${book.key}\"]") } catch (e: Exception) { Faults.bad("oi.volumes.own", Faults.MSG_LIB, e); return null }
            val parsed = parseVolumes(root) ?: return null
            return extendWithFiles(book, parsed)
        }
        /* 2026-12-11 (fix 2): this used to hand the whole 19 MB text to DataJs.parse with the key in the name, which
           copies everything from that key to the end of the file into a new String before parsing the prefix - 440 ms
           and a 69 MB peak for every book the library opened, and LibTextSearch opens one per book in the list. The
           index now resolves that one group's slice (27 ms for the whole index, once) and parses only it. */
        val root = try { zadcore.DataJsIndex.value(oiIndexJs, "oiIdx", grp.removePrefix("group:")) } catch (e: Exception) { Faults.bad("oi.volumes.group", Faults.MSG_LIB, e); null }
        /* An index group that stops short of the files on disk must not hide a volume: same rule the per-book index
           already gets below. */
        parseVolumes(root)?.let { return extendWithFiles(book, it) }
        /* A group the index does not carry must not hide a book whose own files are in the pack. */
        val own2 = lz("data/oi_lz/${book.key}_idx.lzma")
        if (own2 != null) {
            val r2 = try { DataJs.parse(own2, "oiIdx[\"${book.key}\"]") } catch (e: Exception) { Faults.bad("oi.volumes.own2", Faults.MSG_LIB, e); null }
            parseVolumes(r2)?.let { return extendWithFiles(book, it) }
        }
        return ownVolumes(book)
    }

    private fun parseVolumes(root: Any?): List<BookVolume>? {
        if (root !is List<*>) return null
        val out = ArrayList<BookVolume>()
        for (v in root) {
            if (v !is Map<*, *>) return null
            val id = num(v["id"]); val s = v["secs"]
            if (id == null || s !is List<*>) return null
            val secs = ArrayList<String>(); for (t in s) { if (t !is String) return null; secs.add(t) }
            out.add(BookVolume(id, "", secs))
        }
        return out
    }

    /** An index that stops short of the volume files on disk is extended from the files themselves,
     *  so a volume that exists in the pack is never invisible just because the index forgot it. */
    private fun extendWithFiles(book: OiBook, vols: List<BookVolume>): List<BookVolume> {
        var next = (vols.maxOfOrNull { it.id } ?: 0) + 1
        val extra = ArrayList<BookVolume>()
        while (extra.size < 200) {
            val s = sections(book, next) ?: break
            extra.add(BookVolume(next, "", s.mapIndexed { i, x -> x.title.ifBlank { "مقطع ${i + 1}" } }))
            next++
        }
        return if (extra.isEmpty()) vols else vols + extra
    }

    /** No index file: the volume list is built from the volume files themselves (their own titles). */
    private fun ownVolumes(book: OiBook): List<BookVolume>? {
        val out = ArrayList<BookVolume>()
        for (id in 1..maxOf(book.n, 1)) {
            val secs = sections(book, id) ?: continue
            out.add(BookVolume(id, partLabel(book, id), secs.mapIndexed { i, x -> x.title.ifBlank { "مقطع ${i + 1}" } }))
        }
        return if (out.isEmpty()) null else out
    }

    /** Sections of one volume: DB.oi["<key><n>"]=[[title, text], ...] from "<key><NN>.lzma", or a single-file book
     *  held in DB.fiqhBooks["<sub>"]={secs:[{t,x}]} inside "<key>.lzma". */
    /** مراسي `ms01`…`ms172` جوّه متن السير: مش في ملف المصدر ولا ليها حواشي، فهي علامات معلّقة
     *  بتظهر للمستخدم نصًا («أحداثms01سيرة»). بتتشال وتتحول لمسافة، لأنها كانت فاصل كلمة،
     *  وبعدها المسافات المزدوجة بتتوحّد. مقتصرة على السير: أي كتاب تاني مش متأثر. */
    // 2026-12-12: نسخة واحدة من الفلتر. `MS_ANCHOR` كان تطبيق تاني لنفس القاعدة، فبقى التفويض
    // على `DisplayText.of` (core) — مصدر واحد يعدّل، والسلوك نفسه لأن القاعدة انتقلت هناك بالحرف.
    fun stripAnchors(text: String): String = DisplayText.of(text)

    /**
     * العنوان كما يُعرض — **نفس فلتر المتن** بالحرف.
     *
     * 2026-12-14: العنوان كان بيفوت الفلتر (المتن بس هو اللي بيعدي `stripAnchors` في `sectionsRaw`)،
     * فعلامات المسح بتوصل للمستخدم في فهرس الكتاب: `سورة النجم ms10220` · `فصل في إحضار ms073 الأطباء`.
     * مقيس على المشحون (١٬٠٤٢ ملف · ٨٢٦٬٩٣١ عنوان): 7,198 عنوان فيهم `ms`+أرقام (0.870%)، وكلهم
     * محاطين بمسافتين ⇒ شيل العلامة بمسافة آمن. **العرض بس — `oi_lz` ما بيتغيّرش.**
     */
    fun shownTitle(title: String): String {
        if ("ms" !in title) return title
        var t = title
        // بالعكس عشان الإزاحات تفضل صح بعد كل شيل.
        MS_ONLY.findAll(title).toList().asReversed().forEach { m ->
            val before = title.getOrNull(m.range.first - 1)
            val after = title.getOrNull(m.range.last + 1)
            t = when {
                // محاط بمسافتين (١٠٠٪ من الـ7,198): يتشال هو والمسافة اللي بعده ⇒ «ما جاء» مش «ماجاء».
                before == ' ' && after == ' ' -> t.removeRange(m.range.first, m.range.last + 2)
                // ملزوق بحرفين: مسافة مكانه عشان الكلمتين ما يتلزقوش.
                before?.isLetterOrDigit() == true && after?.isLetterOrDigit() == true ->
                    t.replaceRange(m.range, " ")
                else -> t.removeRange(m.range)
            }
        }
        return t
    }

    /** علامة المسح وحدها — **مش** `DisplayText.of` كله. */
    private val MS_ONLY = Regex("ms[0-9]+")

    /** الأقسام كما تُعرض: كل نص يعدّي تفكيك وسوم ويكي مصدر (Markers)، وبعده ضم وقت العرض. */
    fun sections(book: OiBook, volId: Int): List<BookSection>? {
        // القصّ قبل resolve: resolve بيغيّر الطول، والإزاحات محسوبة على النص الخام.
        val resolved = sectionsRaw(book, volId)
            ?.mapIndexed { i, s -> Markers.resolve(Footnotes.cut(book.key, volId, i, s)) }
            ?: return null
        // 2026-12-13 (قرار الوكيل): ضم وقت العرض — سلسلة عناوين بتتضم لمتنها، وعنوان طويل بيتعرض
        // كنص. صفر حرف من المحتوى بيتغيّر؛ عدد الحواشي بيتجمع، و`full` بياخد آخر جزء (متن القسم).
        val joined = OiSectionJoin.join(resolved.map { it.title to it.text })
        return joined.map { j ->
            val notes = j.sources.sumOf { resolved[it].notes }
            val full = j.sources.lastOrNull()?.let { resolved[it].full }
            // 2026-12-14: **العنوان** كان بيوصل للمستخدم بعلامات المسح زي `ms2817` — `stripAnchors`
            // بتتطبق على المتن بس (`sectionsRaw`)، والعنوان كان بيعدي زي ما هو. مقيس على المشحون
            // (١٬٠٤٢ ملف · ٨٢٦٬٩٣١ عنوان): **7,198 عنوان فيه `ms`+أرقام** (0.870%)، وكلهم محاطين
            // بمسافتين (٠ ملزوق بحرف) ⇒ شيل العلامة بمسافة آمن. الإصلاح في العرض بس: `oi_lz` ما بيتغيّرش.
            BookSection(shownTitle(j.title), j.text, notes, full)
        }
    }

    private fun sectionsRaw(book: OiBook, volId: Int): List<BookSection>? {
        val k = partKey(book, volId)
        val js = lz(volumePath(book, volId))
        if (js != null) {
            // The volume file names its own sections: numbered key first, then the bare key for the
            // single-volume books that store it that way. `contains` picks the key without a second parse,
            // so a miss does not log a fault the way a failed DataJs.parse would.
            // 2026-12-14: الترتيب مقصود — السبب المكتوب أولًا، وبعده المفتاح اللي الملف بيحمله.
            // (أ) مفتاح مجرّد في كتاب متعدد المجلدات (`DB.oi["ojc"]` والقارئ بيطلب `ojc7`) = عيب مسجّل،
            //     مش «أول مجلد شغال»: Faults.bad والنتيجة null.
            // (ب) مفتاح مرقّم مختلف عن المحسوب (`z04801` في الملف والقارئ بيطلب `z0481`) = هوية الملف،
            //     فبيتقرا من بايتاته — ٢٠١ مجلد من ٧٥٤ كانوا ما بيفتحوش قبل كده.
            val key = OiPaths.dbKeys(book, volId).firstOrNull { js.contains("oi[\"$it\"]") }
                ?: run {
                    val why = OiPaths.keyFault(book, volId, js)
                    if (why != null) {
                        Faults.bad("oi.sections.key", Faults.MSG_BOOK_BAD, IllegalStateException(why))
                        return null
                    }
                    OiPaths.storedKey(js) ?: return null
                }
            val secs = Books.sections(js, "oi[\"$key\"]") ?: return null
            if (book.key == "dalil140") return secs.map { BookSection(dalilTitle(it.title, it.text), it.text) }
            // 2026-12-13 (main): العيب كان شرط فئة — `stripAnchors` للسير بس، فـ`ms####` و`PageV`
            // بيتسرّبوا في كل الفئات التانية. القاعدة بقت على كل الفئات: البيانات بتتنضّف في الباني،
            // والعرض بيمنع أي كتاب جديد بوسم من إنه يظهر للمستخدم.
            return secs.map { BookSection(it.title, stripAnchors(it.text)) }
        }
        val single = lz("data/oi_lz/$k.lzma") ?: return null
        return Books.fiqhSections(single)
    }

    fun partKey(book: OiBook, volId: Int): String = OiPaths.partKey(book, volId)
    fun partLabel(book: OiBook, volId: Int): String = OiPaths.partLabel(book, volId)
    fun volumePath(book: OiBook, volId: Int): String = OiPaths.volumePath(book, volId)

    /** A book the app cannot open yet because its files live in the content pack. Asked only while nothing the app
     *  has open carries them, so a book that opens is never marked, and nothing is hidden: the row stays and says so. */
    fun needsPack(book: OiBook): Boolean {
        val paths = if (book.src == "direct") book.files else listOf(volumePath(book, 1))
        if (paths.isEmpty()) return false
        // 2026-12-14 (قرار main): مفيش حاجة مفتوحة ⇒ «مش متحمّل بعد»، مش «الكتاب محتاج باك».
        if (BookPack.nothingOpen) return false
        return paths.any { !BookPack.readableNow(it) }
    }

    /** Volume list of a "group" book: one volume per part, titled from that part's own "_idx" file. */
    private fun groupVolumes(book: OiBook): List<BookVolume> {
        val out = ArrayList<BookVolume>()
        for (id in 1..maxOf(book.n, book.parts.size)) {
            val k = partKey(book, id)
            val idxJs = lz("data/oi_lz/${k}_idx.lzma")
            val parsed = if (idxJs != null) {
                try { parseVolumes(DataJs.parse(idxJs, "oiIdx[\"$k\"]")) } catch (e: Exception) { Faults.bad("oi.volumes.part", Faults.MSG_LIB, e); null }
            } else null
            val titles = parsed?.firstOrNull()?.secs ?: sections(book, id)?.mapIndexed { i, x -> x.title.ifBlank { "مقطع ${i + 1}" } }
            if (titles == null) continue
            out.add(BookVolume(id, partLabel(book, id), titles))
        }
        return out
    }

    /* Display-only title fix from the corrected tree (js/oi.js hSecs): stored text is never touched. */
    private fun preview(body: String): String {
        var t = body.replace(Regex("^[|\\s\\[\\]«»()_]+"), "").replace(Regex("\\s+"), " ").trim()
        if (t.length > 40) t = t.take(40).replace(Regex("\\s\\S*$"), "") + "…"
        return t
    }
    private fun dalilTitle(title: String, body: String): String {
        val t = title.trim()
        if (Regex("^\\d+\\s+-\\s*$").matches(t)) { val q = preview(body); return if (q.isEmpty()) "حديث" else q }
        val m = Regex("^(\\d+)-$").find(t)
        if (m != null) { val q = preview(body); return "حديث " + m.groupValues[1] + (if (q.isEmpty()) "" else ": " + q) }
        if (t.isEmpty()) { val q = preview(body); return if (q.isEmpty()) "بلا عنوان" else q }
        return title
    }
}

internal sealed class OiView {
    object Cats : OiView()
    object Search : OiView()
    object AllBooks : OiView()
    class Cat(val cat: String, val books: List<OiBook>) : OiView()
    class Book(val cat: String, val books: List<OiBook>, val b: OiBook, val vols: List<BookVolume>?) : OiView()
    class Sections(val cat: String, val books: List<OiBook>, val b: OiBook, val v: BookVolume, val secs: List<BookSection>?) : OiView()
    class Reader(val cat: String, val books: List<OiBook>, val b: OiBook, val v: BookVolume, val s: BookSection) : OiView()
}

/**
 * 2026-12-12: فتح جزء واحد بيفك ويحوّل كل قسم جواه (٣٥٧٥ قسم في أكبر جزء في الشجرة). الشغل ده كان
 * بيشتغل جوّه معالج الدوسة وجوّه التركيب، على الـmain thread، وبيتكرر مع كل رجوع. بقى بيشتغل على
 * الـIO dispatcher، والشاشة بتعرض صف تحميل لحد ما يوصل. المحتوى والترتيب وفلتر الأقسام الفاضية
 * والحواشي ما اتغيّرش: نفس النداء، نفس النتيجة، خيط تاني.
 */
internal data class VolumeSections(val secs: List<BookSection>?, val loaded: Boolean)

/** الدرز الوحيد اللي التست بيقيسه: [block] ممنوع يشتغل على خيط المنادي. */
internal suspend fun <T> onIo(block: () -> T): T = withContext(Dispatchers.IO) { block() }

internal suspend fun loadVolumeSections(b: OiBook, v: Int): List<BookSection>? = onIo {
    if (b.src == "direct") Direct.sections(b, BookVolume(v, "", emptyList())) else Oi.sections(b, v)
}

/** أقسام جزء واحد محسوبة بره الـmain thread؛ [VolumeSections.loaded] بيبقى true لما النتيجة توصل. */
@Composable
private fun rememberVolumeSections(b: OiBook, v: Int): VolumeSections {
    val st = produceState(VolumeSections(null, false), b, v) {
        value = VolumeSections(loadVolumeSections(b, v), true)
    }
    return st.value
}

/** Library screen: 10 categories + the 5 legacy books, then book -> parts -> sections -> text. */
@Composable
fun OiLibScreen(lib: OiLib?, oiIndexJs: String, tag: String, startBook: OiBook? = null, onImport: () -> Unit = {}) {
    // حالة الخطأ بقت شاشة مصمّمة، مش سطر على صفحة فاضية: عنوان كبير + كارت بيقول إيه اللي فشل وليه.
    // (اللقطة اللي وصلت كانت شاشة فاضية تمامًا، وده اللي بيخلّي المستخدم يفتكر إن المكتبة بلا كتب.)
    if (lib == null) {
        val dd = ZadIdentity.current
        val pp = SkinC.skinCPalette(Theme22Material.active().mode == "dark")
        Column(Modifier.fillMaxSize().padding(horizontal = dpx(dd.rowPadDp))) {
            ZadLargeTitle("المكتبة", dd, pp, tag = "${tag}_title", sub = "فهرس الكتب المشحون مع التطبيق")
            ZadCard(dd, pp, Modifier.fillMaxWidth()) {
                ZadType("تعذّر قراءة فهرس المكتبة", ZadIdentity.Role.TITLE, dd, pp.ink, tag = "${tag}_bad")
                ZadType(
                    "الفهرس ملف مشحون مع التطبيق ولازم يتقرأ قبل عرض التصنيفات. دي حالة خطأ في القراءة، مش مكتبة بلا كتب.",
                    ZadIdentity.Role.CAPTION, dd, pp.inkMuted, maxLines = 4,
                    modifier = Modifier.padding(top = dpx(ZadIdentity.space(1))),
                    tag = "${tag}_bad_note",
                )
            }
        }
        return
    }
    // keyed on the index text: it lands after the first frame, and the view must be rebuilt with its volumes (fix 5)
    var view by remember(oiIndexJs) {
        mutableStateOf<OiView>(if (startBook == null) OiView.Cats
            else OiView.Book(startBook.cat, lib.books.filter { it.cat == startBook.cat }, startBook, Oi.volumes(startBook, oiIndexJs)))
    }
    // 2026-12-13: طلب «متابعة قراءة الكتاب» من الرئيسية. بيتنفّذ مرة واحدة بعد التركيب، والأقسام
    // بتتحمّل بره الـmain thread بـ[loadVolumeSections] زي باقي الشاشة — مش في الـcomposition.
    val resumePos = remember { BookOpen.consume() }
    LaunchedEffect(resumePos) {
        val p = resumePos ?: return@LaunchedEffect
        val b = lib.book(p.key) ?: return@LaunchedEffect
        val vs = if (b.src == "direct") Direct.volumes(b) else Oi.volumes(b, oiIndexJs)
        val v = vs?.firstOrNull { it.id == p.vol } ?: return@LaunchedEffect
        val secs = loadVolumeSections(b, v.id) ?: return@LaunchedEffect
        val s = secs.getOrNull(p.sec) ?: return@LaunchedEffect
        view = OiView.Reader(b.cat, lib.books.filter { it.cat == b.cat }, b, v, s)
    }
    // ٣٤٣ كتاب: التصنيف والعدّ بيتعملوا مرة واحدة، مش مرة لكل صف تصنيف (كان ٣٤٣٠ مقارنة).
    val byCat = remember(lib) { lib.books.groupBy { it.cat } }
    val catCounts = remember(lib) { IntArray(lib.catOrder.size) { i -> byCat[lib.catOrder[i]]?.size ?: 0 } }
    fun vols(b: OiBook) = if (b.src == "direct") Direct.volumes(b) else Oi.volumes(b, oiIndexJs)
    val d = ZadIdentity.current
    val p = SkinC.skinCPalette(Theme22Material.active().mode == "dark")
    // هوية كل غلاف (درجة لون · زخرفة · موضع نص) محسوبة مرة واحدة من الكتالوج كله، مش لكل صف.
    // والوضع الغامق/الفاتح بيتقرا من السمة النشطة: الغلاف هو هو في الاتنين، الأرضية والحبر بس بيتقلبوا.
    val darkMode = Theme22Material.active().mode == "dark"
    val coverArt = remember(lib) { BookCoverArt.assign(lib.books) }
    // تبويبات المكتبة (قرار الوكيل 2026-12-10): التصنيفات · الكتب · بحث النص. الاختيار محفوظ،
    // وكل تبويب بموضع تمرير مستقل عشان التبديل ما يرجّعش القايمة لأولها.
    var tab by remember { mutableIntStateOf(if (startBook == null) LibTabs.read() else 0) }
    val catsScroll = rememberLazyListState()
    val searchList = rememberLazyListState()
    val searchState = remember { LibSearchState(searchList) }
    fun goTab(i: Int) {
        tab = i
        // 2026-12-13 (G212): نتيجة الحفظ مستهلكة — التبويب بيتغيّر على الشاشة، وفشل الحفظ بيتسجل.
        if (!LibTabs.write(i)) ErrLog.log("STATE", "libtab not saved: " + i)
        view = when (i) {
            0 -> OiView.Cats
            1 -> OiView.AllBooks
            else -> OiView.Search
        }
    }
    Column(Modifier.fillMaxSize()) {
        LibTabBar(tab, { goTab(it) }, tag)
        // 2026-12-11: ٢٨١ كتاب في الكتالوج مش موجودين في ملفات النسخة دي — سطر واحد صادق بدل كتالوج بيدّعي كتبًا مش موجودة.
        MissingBooksRow(tag)
        when (val cur = view) {
            is OiView.Cats -> LazyColumn(
                Modifier.fillMaxSize(),
                state = catsScroll,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = dockReserve()),
            ) {
                item(key = "lib_title") {
                    ZadLargeTitle(
                        "المكتبة", d, p,
                        tag = "${tag}_title",
                        sub = ar(lib.books.size) + " كتابًا في " + ar(lib.catOrder.size) + " تصنيفًا",
                    )
                }
                item(key = "lib_text_search") {
                    ZadTextButton({ goTab(2) }, Modifier.testTag("${tag}_text_search")) {
                        Text("بحث داخل الكتب")
                    }
                }
                // 2026-12-13 (توصيل — الموجة ١): ملاحظاتي · دفتري · الأفكار · الوسوم · قوالب الخطط.
                // الخمسة كانوا بيتخزنوا ومحدش بيقراهم. القارئ هنا: عدد وآخر عنوان لكل واحد، والضغط يفتح الشاشة.
                item(key = "my_lib") {
                    ZadGroup(d, p, title = "مكتبتي", tag = "${tag}_mine") {
                        val mine = remember {
                            listOf(
                                MineRow("notes", "ملاحظاتي وقوائمي", UserDataDigest.count("notes"), UserDataDigest.last("notes")?.title),
                                MineRow("journal", "دفتري الخاص", UserDataDigest.count("journal"), UserDataDigest.last("journal")?.title),
                                MineRow("ideas", "صندوق الأفكار", UserDataDigest.count("ideas"), UserDataDigest.last("ideas")?.title),
                                MineRow("noteTags", "ملاحظاتي بالوسوم", UserDataDigest.count("noteTags"), UserDataDigest.last("noteTags")?.title),
                                MineRow("plans", "قوالب الخطط", UserDataDigest.count("plans"), UserDataDigest.last("plans")?.title),
                                MineRow("hcards", "بطاقات الحفظ الجاهزة", UserDataDigest.count("hcards"), UserDataDigest.last("hcards")?.title),
                                MineRow("cards", "بطاقات للمشاركة", UserDataDigest.count("cards"), UserDataDigest.last("cards")?.title),
                                MineRow("marks", "مظلَّلاتي", UserDataDigest.count("marks"), UserDataDigest.last("marks")?.title),
                                MineRow("highs", "مظلَّلاتي المحفوظة", UserDataDigest.count("highs"), UserDataDigest.last("highs")?.title),
                                MineRow("imgindex144", "فهرس الصور الداخلية", UserDataDigest.count("imgindex144"), UserDataDigest.last("imgindex144")?.title),
                                MineRow("b2QuoteCard", "بطاقات الاقتباس", UserDataDigest.count("b2QuoteCard"), UserDataDigest.last("b2QuoteCard")?.title),
                                MineRow("b3Cert", "بطاقة شكر", UserDataDigest.count("b3Cert"), UserDataDigest.last("b3Cert")?.title),
                                MineRow("b3Shared", "الجهاز المشترك", UserDataDigest.count("b3Shared"), UserDataDigest.last("b3Shared")?.title),
                                MineRow("b3Teacher", "سجل الطالب", UserDataDigest.count("b3Teacher"), UserDataDigest.last("b3Teacher")?.title),
                                MineRow("b8Quote", "اقتباس اليوم", UserDataDigest.count("b8Quote"), UserDataDigest.last("b8Quote")?.title),
                                MineRow("ahMarks", "آياتي المظلَّلة", UserDataDigest.count("ahMarks"), UserDataDigest.last("ahMarks")?.title),
                                MineRow("b10vnote", "ملاحظات على الآيات", UserDataDigest.count("b10vnote"), UserDataDigest.last("b10vnote")?.title),
                            )
                        }
                        mine.forEachIndexed { i, m ->
                            ZadRow(
                                d = d, p = p,
                                icon = ZadIcons.BOOK,
                                title = m.title,
                                sub = if (m.count == 0) "مفيش قيود بعد" else ar(m.count) + " قيد" + (m.lastTitle?.let { " · آخر: " + it } ?: ""),
                                tag = "${tag}_mine_" + m.id,
                                onClick = { Nav.go(m.id, 1) },
                                showDivider = i != mine.lastIndex,
                            )
                        }
                    }
                }
                // أول تشغيل: تعليم مش إخفاء. البانر بيقول إن المكتبة كاملة بعد الاستيراد، والدوس بيفتح شاشة الاستيراد.
                // 2026-12-21 (قرار main): البانر كان بيقرا `Packs.corpusReady`، وشاشة الاستيراد بتقرا
                // `CorpusImport.needed` (اللي بيحسبها `CorpusImport.check` من `contentVolumes(ctx)`).
                // مصدرين لحقيقة واحدة ⇒ البانر بيقول «استورد» والكتب جوّه التطبيق. دلوقتى مصدر واحد.
                if (CorpusImport.needed) item(key = "pack_banner") {
                    ZadGroup(d, p, tag = "${tag}_pack_banner") {
                        ZadRow(
                            d = d, p = p,
                            icon = ZadIcons.BOOK,
                            title = "المكتبة كاملة بعد استيراد حزمة المحتوى (${CorpusImport.sizeLine()})",
                            sub = "استيراد حزمة المحتوى",
                            tag = "${tag}_pack_banner_btn",
                            onClick = { onImport() },
                            showDivider = false,
                        )
                    }
                }
                // كارت واحد للتصنيفات كلها (شكل قوائم النظام)، مش كارت لكل تصنيف.
                item(key = "cats") {
                    ZadGroup(d, p, title = "التصنيفات", tag = "${tag}_cats") {
                        lib.catOrder.forEachIndexed { i, c ->
                            val title = lib.cats[i].first
                            val count = catCounts[i]
                            ZadRow(
                                d = d, p = p,
                                icon = ZadIcons.BOOK,
                                title = title,
                                sub = ar(count) + " " + plural(count, "كتاب", "كتابان", "كتب"),
                                tag = "${tag}_cat_$i",
                                onClick = { view = OiView.Cat(c, byCat[c] ?: emptyList()) },
                                showDivider = i < lib.catOrder.size - 1,
                            )
                        }
                    }
                }
                item(key = "legacy") {
                    val legacy = byCat["legacy"] ?: emptyList()
                    legacy.forEachIndexed { i, b ->
                        ListItem(headlineContent = { Text(b.name) },
                            modifier = Modifier.zadClickable { view = OiView.Book("legacy", legacy, b, vols(b)) }.testTag("${tag}_legacy_$i"))
                    }
                }
            }
            is OiView.AllBooks -> Column(Modifier.fillMaxSize()) {
                ZadLargeTitle(
                    "كل الكتب", d, p,
                    tag = "${tag}_allbooks_title",
                    sub = ar(lib.books.size) + " كتابًا",
                )
                // نفس الشبكة، وكل كتاب بتاجه `_all_` زي القايمة القديمة بالحرف.
                BookCoversGrid(
                    books = lib.books,
                    art = coverArt,
                    d = d, dark = darkMode,
                    tagOf = { i, _ -> "${tag}_all_$i" },
                    onOpen = { _, b -> view = OiView.Book(b.cat, byCat[b.cat] ?: emptyList(), b, vols(b)) },
                )
            }
            is OiView.Cat -> Column(Modifier.fillMaxSize()) {
                ZadTextButton({ view = OiView.Cats }, Modifier.testTag("${tag}_back")) { Text("المكتبة") }
                // 2026-12-14: `tibbStrip` بقى اختياريًا (الشكل المشحون مش فيه)، فالسطر بيتخفي بدل ما يتعرض فاضي.
                if (cur.cat == "tibb" && lib.tibbStrip.isNotBlank()) Text(lib.tibbStrip, Modifier.testTag("${tag}_tibb"))
                // 2026-12-12 (أمر محمد: «كل كتب هيبقى ليه غلاف واضح في البرنامج»): الكتب بتتعرض أغطية مولّدة
                // من بياناتها، مش صفوف نصّية. نفس التاجين القديمين (`_book_` و`_need_`) على الغلاف نفسه،
                // فالضغط ومسار الاستيراد ما اتغيروش والتستات القايمة على التاجين تفضل شغالة.
                BookCoversGrid(
                    books = cur.books,
                    art = coverArt,
                    d = d, dark = darkMode,
                    tagOf = { i, b -> if (Oi.needsPack(b)) "${tag}_need_$i" else "${tag}_book_$i" },
                    onOpen = { _, b ->
                        if (Oi.needsPack(b)) onImport() else view = OiView.Book(cur.cat, cur.books, b, vols(b))
                    },
                )
            }
            is OiView.Book -> Column(Modifier.fillMaxSize()) {
                ZadTextButton({ view = OiView.Cat(cur.cat, cur.books) }, Modifier.testTag("${tag}_back2")) { Text("الكتب") }
                // غلاف الكتاب المكبّر: نفس هوية الغلاف اللي في الشبكة، بحجم يقرأ منه العنوان كامل.
                BookCover(
                    book = cur.b,
                    art = coverArt[cur.b.key] ?: BookCoverArt.Art(BookCoverArt.ilmOf(cur.b.cat), cur.b.name),
                    d = d, dark = darkMode, big = true,
                    modifier = Modifier.padding(start = dpx(d.rowPadDp), bottom = dpx(ZadIdentity.space(2)))
                        .fillMaxWidth(0.42f),
                    tag = "${tag}_cover",
                )
                Text(cur.b.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("${tag}_bookname"))
                if (cur.b.ed.isNotEmpty()) Text(cur.b.ed, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("${tag}_ed"))
                if (cur.b.flag.isNotEmpty()) Text(cur.b.flag, Modifier.testTag("${tag}_flag"))
                Text(cur.b.lic, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("${tag}_lic"))
                val vols = cur.vols
                // 2026-12-11: قبل أي محاولة فتح — لو ملفات الكتاب مش مقروءة دلوقتي (`Books.readableNow` عن طريق
                // `Oi.needsPack`)، الشاشة بتقول إن الكتاب بييجي مع حزمة المحتوى وبتدي زر استيراد. من غير الشرط ده
                // كان ممكن الفهرس يوري أجزاء والضغط عليها يطلّع «الجزء مش متاح» — رسالة متأخرة بدل سبب واضح.
                // الحساب مش متخزّن في remember عن قصد: استيراد الحزمة والشاشة مفتوحة لازم يغيّر الرسالة فورًا.
                val needsPack = Oi.needsPack(cur.b)
                if (vols == null || needsPack) Column(Modifier.testTag("${tag}_missing")) {
                    Text(if (needsPack) "هذا الكتاب بييجي مع حزمة المحتوى" else "هذا الكتاب يوصل مع حزمة المحتوى")
                    ZadTextButton({ onImport() }, Modifier.testTag("${tag}_missing_import")) { Text("استيراد حزمة المحتوى") }
                }
                else LazyColumn {
                    items(vols.size, key = { vols[it].id }) { i ->
                        ListItem(headlineContent = { Text("الجزء ${Digits.num(vols[i].id)}") }, supportingContent = { Text("${Digits.num(vols[i].secs.size)}") },
                            modifier = Modifier.zadClickable { view = OiView.Sections(cur.cat, cur.books, cur.b, vols[i], null) }.testTag("${tag}_part_${vols[i].id}"))
                    }
                }
            }
            is OiView.Sections -> Column(Modifier.fillMaxSize()) {
                ZadTextButton({ view = OiView.Book(cur.cat, cur.books, cur.b, vols(cur.b)) }, Modifier.testTag("${tag}_back3")) { Text("الأجزاء") }
                val load = rememberVolumeSections(cur.b, cur.v.id)
                val all = load.secs
                if (!load.loaded) Text("بيتم تحميل الجزء…", Modifier.testTag("${tag}_loading"))
                else if (all == null) Text("ملف الجزء ده مش متاح دلوقتي", Modifier.testTag("${tag}_missing2"))
                else {
                    // 2026-12-12: قسم متنُه كله حاشية محقق بيفضى بعد القصّ. القياس على الهيد بعد إصلاح
                    // نهاية الحاشية: EMPTIED=0 في سير أعلام النبلاء — الفلتر ده شبكة أمان عشان قسم فيه
                    // حاشية ما يختفيش من القايمة لو القاعدة اتغيّرت تاني.
                    // 2026-12-21 (طلب main): الضم قبل الإخفاء — نفس القاعدة المكتوبة في `Books.joinHeadings`.
                    // كان القارئ الحى بيستخدم `visibleSections` لوحدها، فـ٧٦١ عنوانًا متنه في القسم اللي بعده
                    // كان بيتشال من القايمة بدل ما يتضم — والعنوان كان بيضيع للمستخدم. الضم مش حذف: النص ما بيتغيّرش.
                    val joined = remember(all) { Books.joinHeadings(all) }
                    val shown = remember(joined) { Books.visibleSections(joined) }
                    val hidden = joined.size - shown.size
                    // 2026-12-21 (قرار main): سطر واحد — والنص والتاج بيختلفوا لو مصدر الكتاب ناقص في الشجرة.
                    if (hidden > 0) Text(Books.hiddenLine(hidden, cur.b.key), Modifier.testTag(Books.hiddenTag(tag, cur.b.key)))
                    LazyColumn {
                        items(shown.size, key = { it }) { i -> ListItem(headlineContent = { Text(DisplayText.of(shown[i].title).ifBlank { "${cur.b.name}، مقطع ${i + 1}" }) },
                            modifier = Modifier.zadClickable { view = OiView.Reader(cur.cat, cur.books, cur.b, cur.v, shown[i]) }.testTag("${tag}_sec_$i")) }
                    }
                }
            }
            is OiView.Search -> LibTextSearchPane(lib, oiIndexJs, tag, searchState)
            is OiView.Reader -> Column(Modifier.fillMaxSize()) {
                ZadTextButton({ view = OiView.Sections(cur.cat, cur.books, cur.b, cur.v, null) }, Modifier.testTag("${tag}_back4")) { Text("الفصول") }
                Text(DisplayText.of(cur.s.title).ifBlank { "${cur.b.name}، مقطع" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("${tag}_title"))
                // 2026-12-12: حواشي المحقق بتتقصّ من العرض، والعلامة بتقول إن فيه حواشي — **بالاسم بالحرف**
                // («حواشي المحقق» مش «ملاحظات»)، والدوسة بترجّع النص الكامل. إخفاء ٤٣٪ في صمت = تضليل.
                var showNotes by remember(cur.s) { mutableStateOf(false) }
                if (cur.s.notes > 0) {
                    ZadTextButton({ showNotes = !showNotes }, Modifier.testTag("${tag}_notes")) {
                        Text(Footnotes.label(cur.b.key) + " (" + ar("${cur.s.notes}") + ")" + if (showNotes) " — إخفاء" else "")
                    }
                }
                val paras = (if (showNotes) (cur.s.full ?: cur.s.text) else cur.s.text).split("\n")
                // فهرس الجزء (من الفهرس المشحون أو ملف الكتاب المباشر) لأبواب خريطة الكتاب.
                // 2026-12-13: خريطة الأبواب كانت بتاخد الأقسام **الخام**، وقايمة الأقسام تحت بتاخد
                // المفلتر (`shown`) — فاختيار باب من الخريطة بيوصل لقسم متنه فاضي. الفلتر بقى واحد.
                val volNow = rememberVolumeSections(cur.b, cur.v.id)
                val chapterSecs = readerChapters(volNow.secs)
                // 2026-12-14 (جرد الأقسام بلا متن): خريطة الأبواب كانت بتتعرض فاضية في تلات حالات
                // مختلفة: لسه بتتحمّل · ملف الجزء مش مقروء · الجزء مفيهوش أبواب. الاتنين الأولانين خطأ،
                // والتالت مش خطأ — والمستخدم ماكانش يقدر يفرّق. كل واحدة بقى ليها سطرها.
                if (!volNow.loaded) {
                    Text("بيتم تحميل فهرس الأبواب…", Modifier.testTag("${tag}_chapters_loading"))
                } else if (chapterSecs == null) {
                    // التسجيل في LaunchedEffect مش في التركيب: كتابة في التركيب بتتنفّذ مع كل إعادة تركيب
                    // فالعدّاد يتضاعف بلا فائدة. مفتاحه الكتاب + الجزء فيتسجّل مرة لكل جزء.
                    LaunchedEffect(cur.b.key, cur.v.id) {
                        ReadFail.fail("oilib.chapters", cur.b.key + " · " + cur.v.id, "VOLUME_UNREADABLE")
                    }
                    Text(
                        "فهرس الأبواب مش متاح — ملف الجزء ده مش مقروء، والنص اللي فوق لسه معروض. ارجع للأجزاء وافتحه تاني.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("${tag}_chapters_unreadable"),
                    )
                } else if (chapterSecs.isEmpty()) {
                    Text("الجزء ده مفيهوش أبواب مسمّاة — النص كامل فوق.", Modifier.testTag("${tag}_chapters_none"))
                }
                // 2026-12-13: حفظ الموضع لكل مقطع بيتفتح — عشان «متابعة قراءة الكتاب» ترجع لنفس المكان.
                // بيتكتب بس لما قايمة أقسام الجزء تكون وصلت، وإلا الفهرس بيبقى -1 ونحفظ صفر بالغلط.
                LaunchedEffect(cur.b.key, cur.v.id, chapterSecs) {
                    val list = chapterSecs ?: return@LaunchedEffect
                    val idx = list.indexOfFirst { it.title == cur.s.title && it.text == cur.s.text }
                    BookResume.write(BookResume.Pos(cur.cat, cur.b.key, cur.v.id, if (idx < 0) 0 else idx, cur.s.title))
                }
                BookReaderSurface(paras, bookKey = "oi:" + cur.b.key + ":" + cur.v.id + ":" + cur.s.title,
                    source = cur.b.name + " · " + cur.s.title,
                    chapters = chapterSecs?.map { DisplayText.of(it.title) to it.text.length } ?: emptyList(),
                    chapterAt = chapterSecs?.indexOfFirst { it.title == cur.s.title } ?: -1,
                    onChapter = { i -> chapterSecs?.getOrNull(i)?.let { s -> view = OiView.Reader(cur.cat, cur.books, cur.b, cur.v, s) } },
                    tag = tag)
            }
        }
    }
}

/** الكتب اللي الكتالوج بيذكرها ومش موجودة في ملفات النسخة دي (من MISSING_BOOKS.txt المشحون مع الأصول). */
/** صف «مكتبتي»: المعرّف والعنوان والعدد وآخر عنوان — بيتقرا مرة واحدة عند فتح المكتبة. */
private class MineRow(val id: String, val title: String, val count: Int, val lastTitle: String?)

object MissingBooks {
    @Volatile private var cache: List<String>? = null

    fun list(ctx: android.content.Context): List<String> {
        cache?.let { return it }
        val out = Guard.safe("missing-books", emptyList<String>()) {
            AssetIo.open(ctx, "MISSING_BOOKS.txt").use { readCapped(it, MAX_STAMP_BYTES).toString(Charsets.UTF_8) }
                .lines().map { it.trim() }.filter { it.isNotEmpty() }
        }
        cache = out
        return out
    }
}

/** سطر واحد + زرار بيفتح القائمة جوّه نفس الشاشة (مفيش شاشة جديدة، ومفيش كتاب بيتشال من الكتالوج بصمت). */
@Composable
private fun MissingBooksRow(tag: String) {
    val ctx = LocalContext.current
    val missing = remember { MissingBooks.list(ctx) }
    if (missing.isEmpty()) return
    val d = ZadIdentity.current
    val p = SkinC.skinCPalette(Theme22Material.active().mode == "dark")
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = dpx(d.rowPadDp))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ZadType("${ar(missing.size)} كتاب مش متاحين في النسخة دي", ZadIdentity.Role.CAPTION, d, p.inkMuted, tag = "${tag}_missing")
            ZadTextButton({ open = !open }, Modifier.testTag("${tag}_missing_btn")) {
                Text(if (open) "اخفِ القائمة" else "اعرض القائمة")
            }
        }
        if (open) LazyColumn(Modifier.fillMaxWidth().height(dpx(DesignTokens.MISSING_LIST_H_DP)).testTag("${tag}_missing_list")) {
            items(missing) { b -> ZadType(b, ZadIdentity.Role.CAPTION, d, p.inkMuted, modifier = Modifier.padding(vertical = dpx(DesignTokens.MISSING_ROW_PAD_DP))) }
        }
    }
}

/**
 * فهرس أبواب القارئ = **نفس** قايمة الأقسام المعروضة، بنفس الفلتر (`Books.visibleSections`).
 *
 * 2026-12-13: الخريطة كانت بتاخد الأقسام الخام والقايمة بتاخد المفلتر، فالباب اللي متنه فاضي
 * (فاصل أو عنوان فقط) بيظهر في الخريطة وبيوصل لقسم فاضي. دالة واحدة عشان الفلتر ما يتفرّقش تاني.
 */
fun readerChapters(secs: List<BookSection>?): List<BookSection>? =
    // 2026-12-21: نفس ترتيب الشاشة بالحرف — ضم أولًا وبعدين إخفاء — عشان الخريطة والقايمة ما يفترقوش تاني.
    secs?.let { Books.visibleSections(Books.joinHeadings(it)) }
