package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

import zadcore.DataJs
import zadcore.Jx

/** Typed access to the old tree's book files (DB.<name>= JS data). No unsafe casts: every shape is checked and a wrong shape returns null (FailClosed). */
class BookVolume(val id: Int, val name: String, val secs: List<String>)
/**
 * 2026-12-11 (G107): العنوان المقطوع — قاعدة رفض، مش تخمين.
 *
 * سببها مقيس على الـ١٠٤ ملف المشحونة (٣٠٠٧٨٧ قسم): حقل العنوان في قسم كبير من الأقسام
 * هو سطر من المتن اتقصّ عند سقف. العنوان المقطوع بيتعرف بشكل قاطع، بلا ذكاء اصطناعي وبلا تخمين:
 *   ١) بينتهي بحرف جر أو أداة معلّقة («إلى» «على» «من» «في» «عن» «أن» «إن» «ثم» «أو» «و»)
 *      — الجار بلا معمول. المثال اللي كشف العيب: «وصلى الله … دائما أبدا إلى».
 *   ٢) بينتهي بـ«بن» أو «ابن» — اسم اتقطع قبل اسم الأب.
 *   ٣) بينتهي بـ«قال:» أو «قال» — ده سطر متن مش عنوان.
 *   ٤) فيه «#» — علامة mARkdown اتسرّبت للعنوان.
 * القاعدة دي **بترفض العرض مش بتحذف نصًا**: المتن بيفضل كامل، والعنوان المقطوع مبينعرضش
 * كعنوان، والقائمة بتاخد أول سطر من المتن. صفر نص بيتغيّر وصفر نص بيتحذف.
 */
object CutTitle {
    private val DANGLING = setOf("إلى", "على", "من", "في", "عن", "أن", "إن", "ثم", "أو", "و")
    private val CUT_TAIL = setOf("بن", "ابن", "قال", "قال:")

    fun isCut(raw: String): Boolean {
        val t = raw.trim()
        if (t.isEmpty()) return false
        if (t.contains('#')) return true
        val last = t.split(' ', '\n', '\t').lastOrNull { it.isNotBlank() }?.trim() ?: return false
        return last in DANGLING || last in CUT_TAIL
    }
}

class BookSection(val title: String, val text: String, val notes: Int = 0, val full: String? = null) {
    /* 2026-12-12: [notes] عدد حواشي المحقق المقصوصة من [text]، و[full] النص قبل القصّ — الدوسة بترجّعه.
       الأصفار والنل الافتراضية بتخلي كل مواضع الإنشاء القديمة زي ما هي. */
    /* 2026-12-11 (G107): العنوان الفاضي مش عيب، العيب إن السطر في القائمة يطلع فاضي —
       وكمان العنوان المقطوع مش عنوان. الاتنين بيرجعوا لأول سطر من المتن، والمتن بيفضل كامل. */
    val shownTitle: String = if (CutTitle.isCut(title)) "" else title
    val label: String = shownTitle.ifBlank { text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty() }
}

object Books {
    private fun num(x: Any?): Int? = zadcore.Jx.int(x)

    /**
     * 2026-12-13 (قرار main): قسم متنـه فاضي (فاصل/عنوان فقط) ما يتعرضش كأنه متن — يتشال من **العرض**
     * ويفضل في الملف. نفس القاعدة اللي في `OiLib.kt:478` بالحرف: متن غير فاضي أو حواشي محققة.
     * المقيس: ١٨٣٬٨٤٠ قسم بمتن فاضي في ٢٢٥ كتاب، ومنهم ٥٠٪ فاضي في المصدر نفسه كمان.
     */
    fun visibleSections(secs: List<BookSection>): List<BookSection> =
        secs.filter { it.text.isNotBlank() || it.notes > 0 }

    /**
     * 2026-12-21 (قرار main): كتب مصدرها ناقص في الشجرة — مفاتيحها **سوابق** مش أسماء كاملة.
     * المفتاح بييجي `ojx` مرة و`ojx01` مرة، فالمقارنة الحرفية بتفشل على واحد منهم.
     * المقيس على `oi_books.json` (٩٤١ مفتاحًا): السوابق دي بتمسك **٦** مفاتيح بالظبط
     * (`x059` · `ojx` · `ojx01` · `x05901` · `x05902` · `x05903`)، والمقارنة بالاسم الكامل
     * بتمسك **٢** بس — يعني ٤ كانوا بيعدّوا كأن مصدرهم موجود.
     */
    val THIN_SOURCE: List<String> = listOf("dthw", "dshf", "mtah", "x059", "ojx")

    fun isThinSource(key: String): Boolean = THIN_SOURCE.any { key.startsWith(it) }

    /** سطر الأبواب المخفية. كتاب ناقص المصدر ليه كلام مختلف: النص مش موجود أصلًا، مش «عنوان بلا نص». */
    fun hiddenLine(n: Int, key: String): String =
        // 2026-12-22 (وكيل التستات): `n.toString()` كان بيرسم أرقام لاتينية (7) في سطر عربي
        // المستخدم بيقراه، والتطبيق كله بيرسم أرقام عربية-هندية (٧) عبر `ar()`. العيب ده كان
        // مُختبَر ومُسجّل: BooksThinSourceTest بيثبّت «٧ عنوانًا بلا نص» و«٧ بابًا مخفيًا».
        if (isThinSource(key)) ar(n) + " بابًا مخفيًا — النص مش موجود في المصدر"
        else ar(n) + " عنوانًا بلا نص — مخفي"

    fun hiddenTag(tag: String, key: String): String =
        if (isThinSource(key)) tag + "_thin" else tag + "_hidden_count"


    /**
     * 2026-12-13 (جرد التوصيل، هاش 660ef8fa): **ضم العنوان للقسم اللي بعده**.
     *
     * العيب المقيس على أصل «البداية والنهاية» (٢١ ملفًا، ٢٠ جزءًا، ٣٬٨٦٩ قسمًا): **٧٦١ قسمًا متنه فاضي**،
     * و٧٥٨ منهم متنهم في القسم اللي بعدهم بالحرف (مثال: «قصة نوح عليه السلام» فاضي ← «قصته مع قومه
     * والطوفان الذي حل بمن كفر منهم» ٣٩٬٦٥١ حرفًا). يعني القارئ كان بيفتح ٧٦١ صفحة فاضية.
     *
     * القاعدة (ضم، مش حذف ومش تأليف):
     *  · العنوان اللي متنه فاضي بيتضم لعنوان القسم اللي بعده، **ومتن القسم اللي بعده مبيتغيّرش حرف**.
     *  · عنوانين ورا بعضهم فاضيين = التاني عنوان فرعي: بيتضمّوا في عنوان واحد مفصول بـ`—`
     *    (نص العنوانين محفوظ، مفيش واحد بيتبلع).
     *  · عناوين فاضية في آخر الجزء بلا متن بعدها: بتفضل أقسام زي ما هي هنا، و[visibleSections] هي
     *    اللي بتخفيها بعد كده — لأن مفيش متن يتضم أصلًا.
     * الثابت اللي بيتقاس: مجموع حروف المتن قبل = بعده، وعدد الأقسام بينزل بعدد الضمّات بس.
     *
     * الترتيب في الشاشة: [joinHeadings] الأول وبعدين [visibleSections]، عشان الإخفاء ما يبقاش بيلغي الضم.
     */
    fun joinHeadings(secs: List<BookSection>): List<BookSection> {
        val out = ArrayList<BookSection>(secs.size)
        var pending: ArrayList<String>? = null
        for (s in secs) {
            if (s.text.isBlank()) {
                val p = pending ?: ArrayList<String>(2).also { pending = it }
                val t = s.title.ifBlank { s.label }
                if (t.isNotBlank()) p.add(t)
                continue
            }
            val p = pending
            if (p == null) out.add(s)
            else {
                out.add(BookSection(p.joinToString(" — "), s.text, s.notes, s.full))
                pending = null
            }
        }
        pending?.forEach { out.add(BookSection(it, "")) }
        return out
    }

    /** Volume list from an index file such as bid_index.js (DB.bidIdx). */
    fun volumes(js: String, name: String): List<BookVolume>? {
        val root = try { DataJs.parse(js, name) } catch (e: Exception) { Faults.bad("books.volumes", Faults.MSG_BOOK_BAD, e); return null }
        if (root !is List<*>) return null
        val out = ArrayList<BookVolume>()
        for (v in root) {
            if (v !is Map<*, *>) return null
            val id = num(v["id"]); val n = v["name"]; val s = v["secs"]
            if (id == null || n !is String || s !is List<*>) return null
            val secs = ArrayList<String>(); for (x in s) { if (x !is String) return null; secs.add(x) }
            out.add(BookVolume(id, n, secs))
        }
        return out
    }

    /** Sections of a single-file book held in DB.fiqhBooks["<sub>"]={secs:[{t,x}]} (no volume numbers). */
    fun fiqhSections(js: String): List<BookSection>? {
        val i = js.indexOf("DB.fiqhBooks[")
        if (i < 0) return null
        val q = js.indexOf('"', i); if (q < 0) return null
        val q2 = js.indexOf('"', q + 1); if (q2 < 0) return null
        val sub = js.substring(q + 1, q2)
        val root = try { DataJs.parse(js, "fiqhBooks[\"$sub\"]") } catch (e: Exception) { Faults.bad("books.fiqhSections", Faults.MSG_BOOK_BAD, e); return null }
        val secs = Jx.list(Jx.map(root)?.get("secs")) ?: return null
        val out = ArrayList<BookSection>()
        for (s in secs) {
            val m = Jx.map(s) ?: return null
            val t = Jx.str(m["t"]) ?: return null
            out.add(BookSection(t, Jx.str(m["x"]) ?: ""))
        }
        return out
    }

    /** Sections of one volume file such as bid01.js (DB.bid[1]= [[title, text], ...]). */
    fun sections(js: String, name: String): List<BookSection>? {
        val root = try { DataJs.parse(js, name) } catch (e: Exception) { Faults.bad("books.sections", Faults.MSG_BOOK_BAD, e); return null }
        if (root !is List<*>) return null
        val out = ArrayList<BookSection>()
        for (s in root) {
            if (s !is List<*> || s.size < 2) return null
            val t = s[0]; val b = s[1]
            if (t !is String || b !is String) return null
            out.add(BookSection(t, b))
        }
        return out
    }
}

/** Where the volume files come from. Pack first, then the byte-identical asset copies of volumes the pack does not carry. FailClosed: any error is null. */
object BookPack {
    @Volatile var reader: zpk.ZpkReader? = null
    /** Extra pack for the volumes the main pack does not carry (zadlib_vol2.pack). */
    @Volatile var volReader: zpk.ZpkReader? = null
    /** Bundled pack with the non-volume content (zadlib_apk.pack). */
    @Volatile var gapReader: zpk.ZpkReader? = null
    /** Imported OpenITI corpus (zad_corpus.pack, filesDir). */
    @Volatile var corpusReader: zpk.ZpkReader? = null
    /** The six OpenITI books added later (oi_new6.pack). */
    @Volatile var newReader: zpk.ZpkReader? = null
    /** The fatawa pack (fatawa_plain.pack): plain, not sealed, so it opens without the keyring. */
    @Volatile var fatawaReader: zpk.ZpkReader? = null
    /** حزمة الكتب الأساسية — **متقفلة من ١٢ ديسمبر ٢٠٢٦**: `zad_core.pack` اتشال، والكتب بقت في
     *  `assets/vol/data/oi_lz` (٣٩١ ملف) ببصماتها في `Integrity`. الخانة دي بتفضل `null` دايمًا، و`readers`
     *  بيفلترها بـ`listOfNotNull`، فمفيش مسار بيقف عليها. سايبينها لأن `BookOpenMatrix` بيسألها وهي
     *  المكان الوحيد اللي بيسمّي «الحزمة الأساسية» لو رجعت يومًا. */
    @Volatile var coreReader: zpk.ZpkReader? = null
    @Volatile var assetLoader: ((String) -> String?)? = null
    /** نفس عقد `assetLoader` بس بالبايتات — المسار اللي `volumeBytes` بيحتاجه. حزمة `.lzma` مش نص. */
    @Volatile var assetBytesLoader: ((String) -> ByteArray?)? = null
    /** Root assets loader (files shipped at the assets root, e.g. had_arbaeen.js). */
    @Volatile var rootLoader: ((String) -> String?)? = null
    /**
     * ترتيب الأولوية، وكل خانة فيه قرار مكتوب:
     *  ١. `coreReader` (zad_core.pack) — **متقفلة**: الباك اتشال ١٢ ديسمبر، والخانة `null`، فالترتيب
     *     الفعلي بيبدأ من الباكات الصغيرة وبعدين `assetBytesLoader` (الشجرة) اللي بقت مصدر الكتب.
     *  ٢. الباكات القديمة (gap/vol/main) — فاضية دلوقتي، وسايبينها في مكانها لأن لسه فيه مسارات بتشاور عليها.
     *  ٣. `newReader` و`fatawaReader` — حزم صغيرة ثابتة المحتوى.
     *  ٤. `corpusReader` **الأخير قبل الـassets**: الكوربس أكبر حزمة وأقلها تحديثًا (٣٣٩ ميجا مش بتتعاد كل يوم)،
     *     وفي ١١ ديسمبر ظهر إن نسخته من التفسير كانت قديمة وهي اللي بتظهر بدل الـasset المحدَّث. أي كتاب
     *     بيتحدّث لازم يبقى في حزمة **قبل** الكوربس، وإلا التحديث مش بيوصل.
     */
    private val readers get() = listOfNotNull(coreReader, gapReader, volReader, reader, newReader, fatawaReader, corpusReader)
    fun volumeBytes(path: String): ByteArray? {
        for (r in readers) {
            if (!r.has(path)) continue
            return try { r.readAll(path) } catch (e: zpk.ZpkTooLargeException) {
                // 2026-12-11 (V5): كتاب فوق سقف ذاكرة الجهاز — سطر بيقول السبب، مش «الملف تالف».
                Faults.bad("books.volumeBytes", Faults.MSG_BOOK_TOO_LARGE, e)
                null
            } catch (e: Exception) {
                Faults.bad("books.volumeBytes", Faults.MSG_BOOK_BAD, e)
                null
            }
        }
        // 2026-12-11: مفيش حزمة فيها الملف — الأصول مصدر محتوى زي أي مصدر. قبل كده كان بيرجع null
        // و١٥ كتاب نسختهم الوحيدة في الأصول كانوا بيفتحوا شاشة فاضية.
        val a = assetBytesLoader ?: return null
        return try { a(path) } catch (e: Exception) {
            ErrLog.log("BOOKS", "asset bytes failed: " + path)
            null
        }
    }
    /**
     * 2026-12-14 (قرار main): «مفيش حزمة مفتوحة ولا أصول» حالة تالتة، مش «الكتاب محتاج الباك».
     *
     * قبل كده أي كتاب مساره مش في حزمة مفتوحة كان بيتحسب `needsPack`، والحالة دي بتحصل قبل ما الحزم
     * تتفتح أصلًا (أو في تست وحدة بلا سياق أندرويد) ⇒ كل كتب المكتبة تتحسب مقفولة، والفهرس يرجع صفر
     * مستندات (`libSearchDocs` بتعمل `continue` على كل كتاب).
     */
    val nothingOpen: Boolean get() = readers.isEmpty() && assetBytesLoader == null

    /** Can this file be read right now from anything the app already has open (its own packs, or the imported
     *  corpus)? The library asks this before a tap, to say which books arrive with the content pack. */
    fun readableNow(path: String): Boolean {
        for (r in readers) { if (r.has(path)) return true }
        // What the APK itself ships is already listed by Integrity, so this is a lookup, not a file read:
        // asking the loader would decode a whole volume for every row of the library list.
        // 2026-12-13: `data/had_*.js` بقت في HADITH_FILES (مسار قراءة الحديث المبصوم). من غير السطر ده
        // ٣٢ كتاب حديث مشحون كانوا بيتقرأوا كأنهم مش في التطبيق، لأن الدالة بتسأل FILES بس.
        return Integrity.FILES.containsKey(path) || Integrity.VOL_FILES.containsKey("vol/" + path) ||
            Integrity.HADITH_FILES.containsKey(path)
    }
    fun volumeJs(path: String): String? {
        for (r in readers) {
            if (!r.has(path)) continue
            return try { String(r.readAll(path), Charsets.UTF_8) } catch (e: zpk.ZpkTooLargeException) {
                Faults.bad("books.volumeJs", Faults.MSG_BOOK_TOO_LARGE, e)
                null
            } catch (e: Exception) {
                Faults.bad("books.volumeJs", Faults.MSG_BOOK_BAD, e)
                null
            }
        }
        val a = assetLoader ?: return null
        // **`vol/` prefix:** الأجزاء المشحونة في الأصول بتتحط تحت `vol/<path>`، و`oi_books.json` بيشاور على
        // `<path>` من غير البادئة. [readableNow] و[has] كانوا بيعرفوا الفرق، و`volumeJs` ما كانش بيعرفه —
        // فكل كتاب `src=direct` ملفه في `vol/` كان بيرجع `null` وساعتها شاشته تقول «مش قادر أفتح الكتاب».
        for (cand in listOf(path, "vol/" + path)) {
            try {
                return a(cand)
            } catch (e: Exception) {
                Faults.bad("books.volumeJs", Faults.MSG_BOOK_BAD, e)
            }
        }
        return null
    }
}

private sealed class BookView {
    object Volumes : BookView()
    class Sections(val v: BookVolume, val secs: List<BookSection>?) : BookView()
    class Reader(val v: BookVolume, val s: BookSection) : BookView()
}

/** Template for a book: volumes -> sections -> text. Data is typed and checked; a missing pack file shows one plain line. */
@Composable
fun BookScreen(idxJs: String, idxName: String, volPath: (Int) -> String, volName: (Int) -> String, tag: String) {
    val d = ZadIdentity.current
    val p = zadPalette(d)

    val vols = remember { Books.volumes(idxJs, idxName) }
    var view by remember { mutableStateOf<BookView>(BookView.Volumes) }
    if (vols == null) { Text("تعذّر قراءة فهرس الكتاب", Modifier.testTag("${tag}_bad")); return }
    fun load(v: BookVolume): List<BookSection>? = Books.sections(BookPack.volumeJs(volPath(v.id)) ?: "", volName(v.id))
    when (val cur = view) {
        is BookView.Volumes -> ZadListState(
            count = vols.size,
            modifier = Modifier.fillMaxSize(),
            emptyTitle = "مفيش أجزاء في هذا الكتاب",
            emptyBody = "ملف بيانات الجزء مش موجود — استورد حزمة المحتوى",
            emptyAction = { Nav.go("corpusImport", 1) },
            emptyActionLabel = "استورد حزمة المحتوى",
        ) {
        LazyColumn(Modifier.fillMaxSize()) {
            items(vols.size, key = { vols[it].id }) { i ->
                val v = vols[i]
                ZadListRow(d, p, v.name, "${v.secs.size}", tag = "${tag}_vol_${v.id}",
                    onClick = { view = BookView.Sections(v, load(v)) }, showDivider = i != vols.size - 1)
            }
        }
        }
        is BookView.Sections -> Column(Modifier.fillMaxSize()) {
            ZadTextButton({ view = BookView.Volumes }, Modifier.testTag("${tag}_back")) { Text("الأجزاء") }
            // 2026-12-13: الأقسام الفاضية بتتشال من القايمة (مش من الملف) — قسم بلا متن بيفتح قارئ فاضي.
            // 2026-12-13: الضم الأول (عنوان في قسم ومتنه في اللي بعده) وبعدين فلترة visibleSections،
            // عشان الإخفاء ما يبقاش بيلغي الضم. بعد الضم مفيش قسم فاضي إلا اللي في آخر الجزء.
            val secs = cur.secs?.let { Books.visibleSections(Books.joinHeadings(it)) }
            if (secs == null) Text("ملف بيانات هذا الجزء غير متاح الآن", Modifier.testTag("${tag}_missing"))
            else LazyColumn {
                items(secs.size, key = { it }) { i -> ZadListRow(d, p, secs[i].label, tag = "${tag}_sec_$i",
                    onClick = { view = BookView.Reader(cur.v, secs[i]) }, showDivider = i != secs.size - 1) }
            }
        }
        is BookView.Reader -> Column(Modifier.fillMaxSize()) {
            ZadTextButton({ view = BookView.Sections(cur.v, load(cur.v)) }, Modifier.testTag("${tag}_back2")) { Text("الفصول") }
            // G107: قسم بلا علامة عنوان مبيطبعش عنوان فاضي فوق متنه.
            if (cur.s.shownTitle.isNotBlank()) Text(cur.s.shownTitle, style = ZadStyle(ZadIdentity.Role.TITLE, d), modifier = Modifier.testTag("${tag}_title"))
            val paras = cur.s.text.split("\n")
            // فهرس الجزء: خريطة الكتاب بتتقاس بأطوال أبوابه الحقيقية، والدوس على باب بيفتحه.
            val chapterSecs = remember(cur.v) { load(cur.v) }
            // Item 19: six display modes over the same paragraphs، وعليها أدوات القارئ العشرة.
            BookReaderSurface(paras, bookKey = tag + ":" + cur.v.id + ":" + cur.s.label,
                source = if (cur.s.shownTitle.isBlank()) cur.v.name else cur.v.name + " · " + cur.s.shownTitle,
                chapters = chapterSecs?.map { it.label to it.text.length } ?: emptyList(),
                chapterAt = chapterSecs?.indexOfFirst { it.label == cur.s.label && it.text == cur.s.text } ?: -1,
                onChapter = { i -> chapterSecs?.getOrNull(i)?.let { s -> view = BookView.Reader(cur.v, s) } },
                tag = tag)
        }
    }
}


/** Index files carried as byte-identical assets (loaded off the main thread with the other data). */
object Assets { @Volatile var asd: String = ""; @Volatile var bz: String = ""; @Volatile var bzd: String = ""; @Volatile var bzj: String = ""; @Volatile var bzn: String = ""; @Volatile var oi: String = ""; @Volatile var hijri: String = ""; @Volatile var events: String = ""; @Volatile var holidays: String = ""; @Volatile var guide: String = ""; @Volatile var kmap: String = ""; @Volatile var places: String = ""; @Volatile var stories: String = ""; @Volatile var placeContent: String = ""; @Volatile var feelings: String = ""; @Volatile var placeHist: String = ""
    /* 2026-12-13: `oi_index.js` moved out of the APK. Measured: 61,661,538 bytes shipped as a String
       (about 124 MB of heap) on every library screen and every search boot, and NOT ONE reader parses it.
       `Oi.volumes` reads a book's volume list from `data/oi_lz/<key>_idx.lzma` first and falls back to
       `ownVolumes(book)`, which reads the volume files themselves; the only branch that touches this text is
       `idxGroup != null`, and no shipped book has an `idx` group. So the file is content, not an app asset:
       it lives at `corpus/oi_index.js` for the build tools and gates, and the app no longer carries it.
       Kept as a named empty constant so the callers that pass an index string stay explicit rather than
       silently reading a missing asset. */
    @Volatile var oiIndex: String = ""
        set(v) { field = v; zadcore.DataJsIndex.clear() }

    /** The index used to arrive asynchronously; there is nothing left to wait for. */
    fun oiIndexOrStart(): String = oiIndex
}
