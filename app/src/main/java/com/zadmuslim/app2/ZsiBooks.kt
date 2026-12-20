/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail

import zadcore.LibSearch
import zadcore.ZsiDocs
import zadcore.DisplayText

/**
 * تحويل مفتاح الفهرس (`olr5`) + رقم القسم (`ordinal`) إلى كتاب في المكتبة + جزئه + نص القسم.
 *
 * **منين التحويل:** جدول مشحون صغير `assets/zsi_keys.tsv` (سطور: مفتاح · كتاب · جزء · ملف الحزمة) بيولّده
 * `tools/zsi_openable.py` من الشجرة نفسها. مفيش تخمين وقت التشغيل: الجدول هو اللي بيقول أي كتاب وأي ملف.
 * لو الجدول مش مشحون، بنرجع لقاعدة أطول مفتاح كتاب + رقم جزء (نفس القاعدة اللي ولّدت الجدول).
 *
 * **الكتب اللي ملفها موجود ومش في الكتالوج** (١٤ مفتاحًا وقت الكتابة) بتتشحن في الجدول بكتاب فاضي،
 * وبتتفتح من ملفها مباشرة وبتتعرض باسم مؤقت «كتاب غير مسمّى · <المفتاح>» — نتيجة مجهولة المصدر أنفع من
 * لا نتيجة، بشرط إنها تتقال للمستخدم.
 *
 * النص بيتبني بقاعدة [ZsiDocs] (نفس قاعدة الباني بالحرف)؛ متحقَّق: ١٠٣٬٩٩٦ من ١٠٣٬٩٩٦ قسمًا مطابقة.
 */
object ZsiBooks {

    private val OJC_VOLUME = Regex("ojc[1-9][0-9]*")

    /** سطر من الجدول المشحون. */
    private class Ref(val bookKey: String, val vol: Int, val file: String)

    private val lock = Any()
    private val table = HashMap<String, Ref>()
    private val cache = HashMap<String, Entry?>()
    private val sectionsCache = HashMap<String, List<BookSection>?>()
    @Volatile private var tableLoaded = false
    @Volatile private var tableKeys = 0
    /** سبب فشل تحميل الجدول المشحون، أو `null` لمّا الجدول اتقرأ فعلًا.
     *  2026-12-14: الفرق بين «مفيش جدول» و«الجدول مقروء ومفيه المفتاح» كان ضايع. */
    @Volatile private var tableFault: String? = null
    @Volatile private var lib: OiLib? = null
    @Volatile private var oiJs: String = ""
    @Volatile private var keysLongestFirst: List<String> = emptyList()

    class Entry(val book: OiBook?, val vol: Int, val name: String, val parts: List<BookSection>)

    /** [l] من `Oi.load(Assets.oi)` و[oiIndexJs] نص `oi_index.js` — نفس اللي شاشة المكتبة بتستخدمه. */
    fun ensure(l: OiLib?, oiIndexJs: String) {
        if (l == null) return
        synchronized(lock) {
            lib = l
            oiJs = oiIndexJs
            keysLongestFirst = l.books.map { it.key }.filter { it.isNotEmpty() }.sortedByDescending { it.length }
            cache.clear()
            sectionsCache.clear()
        }
    }

    /** الجدول المشحون: `مفتاح · كتاب · جزء · ملف` (سطور `#` بتتخطى). */
    private fun loadTable() {
        if (tableLoaded) return
        synchronized(lock) {
            if (tableLoaded) return
            // 2026-12-14 (فقدان بيانات): `tableLoaded = true` كانت بتتعلّم **قبل** المحاولة،
            // فأول فشل — عابر أو دائم — بيتخزّن ك«الجدول اتقرأ»، والجدول بيفضل فاضي للأبد:
            // كل مفتاح «مش موجود» ⇒ المكتبة كلها تبان مقفولة، والسبب في errors.log لوحده.
            // بقى: الفشل بيتسمّى في [tableFault] وبيتعدّ في [ReadFail]،
            // و«اتقرأ» بتتعلّم بعد النجاح بس، فمحاولة تانية بتنجح لمّا الأصل يبقى مقروء.
            val text = try {
                BookPack.rootLoader?.invoke("zsi_keys.tsv")
            } catch (e: Throwable) {
                tableFault = ReadFail.fail("zsi.table", "zsi_keys.tsv", "قراءة الجدول فشلت: " + e.javaClass.simpleName)
                return
            }
            if (text == null) {
                tableFault = ReadFail.fail("zsi.table", "zsi_keys.tsv", "الجدول مش موجود في الحزمة (rootLoader رجّع null)")
                return
            }
            for (line in text.lineSequence()) {
                val t = line.trim()
                if (t.startsWith("# keys=")) { tableKeys = t.removePrefix("# keys=").trim().toIntOrNull() ?: 0; continue }
                if (t.isEmpty() || t.startsWith("#")) continue
                val a = t.split('\t')
                if (a.size < 4) continue
                table[a[0]] = Ref(a[1].trim(), a[2].trim().toIntOrNull() ?: 0, a[3].trim())
            }
            // جدول مقروء وفاضي مش «مفيش جدول» ولا «كل الكتب مختفية»: عطل مسمّى.
            if (table.isEmpty()) {
                tableFault = ReadFail.fail("zsi.table", "zsi_keys.tsv", "الجدول اتقرأ وطلع صفر مفتاح (" + text.length + " حرفًا)")
                return
            }
            tableFault = null
            tableLoaded = true
        }
    }

    /**
     * هل الحزمة عندها ملف المفتاح ده؟ فحص رخيص (وجود مسار، مش فك ضغط) — بيتنادى لكل مفتاح في الفهرس
     * مرة واحدة عند الإقلاع، عشان الفهرس ما يوعدش بمفتاح الحزمة مش شايفاه.
     */
    fun hasFile(key: String): Boolean {
        loadTable()
        val ref = synchronized(lock) { table[key] } ?: return false
        if (ref.file.isEmpty()) return false
        return try { BookPack.readableNow(ref.file) } catch (e: Throwable) {
            // 2026-12-14: استثناء هنا كان بيترجم لـ«المفتاح مش موجود»، والفهرس بعديها بيرفض
            // الفهرس المشحون كله ويقول «مفتاح مش في الحزمة». السبب الحقيقي (القراءة فشلت) بقى مسمّى ومتعدّ.
            ReadFail.fail("zsi.hasFile", key, "readableNow " + ref.file + ": " + e.javaClass.simpleName)
            false
        }
    }

    /**
     * هل المفتاح ده بيتحوّل لكتاب في **الكتالوج**؟ (مش بس ملفه موجود)
     * مفتاح ملفه في الحزمة ومش في `oi_books.json` = نتيجة بتظهر وما بتفتحش من المكتبة.
     */
    fun inCatalogue(key: String): Boolean {
        loadTable()
        val ref = synchronized(lock) { table[key] } ?: return false
        if (ref.bookKey.isEmpty()) return false
        val l = lib ?: return false
        return l.books.any { it.key == ref.bookKey }
    }

    /** عدد المفاتيح اللي الجدول المشحون بيتكلم عنها — بيتقارن بعدد مفاتيح الفهرس وقت الفتح. */
    fun tableKeyCount(): Int { loadTable(); return tableKeys }

    /** سبب فشل تحميل الجدول المشحون، أو `null` لمّا الجدول مقروء.
     *  اللي بيقرا المكتبة لازم يسأل عنه قبل ما يعرض «الكتاب مش موجود»:
     *  جدول مش مقروء معناه أن كل الكتب غير معروفة، مش أنها مش موجودة. */
    fun tableFault(): String? { loadTable(); return tableFault }

    /** للتست: نرجّع الحالة لما كانت قبل أول قراءة. */
    internal fun forgetTableForTest() { synchronized(lock) { tableLoaded = false; tableFault = null; table.clear(); tableKeys = 0 } }

    /** تحويل مفتاح الفهرس لكتاب+جزء. `null` لو المفتاح مش في الجدول والحزمة مش بتفتحه. */
    fun entry(key: String): Entry? {
        loadTable()
        synchronized(lock) {
            if (cache.containsKey(key)) return cache[key]
            val ref = table[key]
            val l = lib
            var found: Entry? = null
            if (ref != null) {
                if (ref.bookKey.isNotEmpty() && l != null) {
                    val book = l.books.firstOrNull { it.key == ref.bookKey }
                    if (book != null) {
                        val secs = rawSections(key, ref.file) ?: if (book.src == "direct" && !ref.file.endsWith(".lzma")) sectionsOf(book, ref.vol) else null
                        if (secs != null && secs.isNotEmpty()) {
                            found = Entry(book, ref.vol, name(book, ref.vol), secs)
                        }
                    }
                }
                if (found == null) {
                    val secs = rawSections(key, ref.file)
                    if (secs != null && secs.isNotEmpty()) found = Entry(null, ref.vol, unknownName(key), secs)
                }
            }
            // An explicit route is authoritative. Falling back to joined display rows would
            // give the same ordinal a different meaning if the routed data is unavailable.
            if (found == null && ref == null && l != null) found = byPrefix(key, l)
            cache[key] = found
            return found
        }
    }

    /** نفس قاعدة الجدول وقت التشغيل: أطول مفتاح كتاب، والباقي رقم جزء (أو مفتاح الكتاب نفسه). */
    private fun byPrefix(key: String, l: OiLib): Entry? {
        for (bk in keysLongestFirst) {
            val vol: Int
            if (key == bk) vol = 1
            else {
                if (bk.length >= key.length || !key.startsWith(bk)) continue
                val rest = key.substring(bk.length)
                if (rest.isEmpty() || !rest.all { it.isDigit() }) continue
                vol = rest.toIntOrNull() ?: continue
            }
            if (vol < 1) continue
            val book = l.books.firstOrNull { it.key == bk } ?: continue
            val secs = sectionsOf(book, vol) ?: continue
            if (secs.isEmpty()) continue
            return Entry(book, vol, name(book, vol), secs)
        }
        return null
    }

    /**
     * أجزاء الكتاب المباشر — **متكاشة**: [entry] بيتنادى لكل نتيجة بحث، وحساب الأجزاء كل مرة بيبطّئ البحث.
     */
    private val volumesCache = HashMap<String, List<BookVolume>>()

    private fun volumesOf(book: OiBook): List<BookVolume> {
        synchronized(lock) { volumesCache[book.key]?.let { return it } }
        val v = Direct.volumes(book) ?: emptyList()
        synchronized(lock) { volumesCache[book.key] = v }
        return v
    }

    /**
     * أقسام جزء من **مصدره الصح**.
     *
     * الكتاب `src = direct` ملفه `data/omda.js` مش `oi_lz`، فـ[Oi.sections] بترجّع `null` ليه،
     * و`entry` كانت بترجّع `null` ⇒ **«كتاب غير مسمّى»** في البحث لـ٣٣ كتابًا من ٣٠٤.
     * القارئ المباشر ([Direct]) موجود وشغّال — النداء كان ناقص، مش القارئ.
     */
    private fun sectionsOf(book: OiBook, vol: Int): List<BookSection>? =
        if (book.src == "direct") {
            val v = volumesOf(book).firstOrNull { it.id == vol } ?: return null
            Direct.sections(book, v)
        } else {
            sections(book, vol)
        }

    /** قراءة مباشرة من ملف الحزمة لمفتاح مش في الكتالوج. */
    private fun rawSections(key: String, file: String): List<BookSection>? {
        if (file.isEmpty()) return null
        val k = "raw#" + key
        synchronized(lock) { if (sectionsCache.containsKey(k)) return sectionsCache[k] }
        val s = try {
            val js = if (file.endsWith(".lzma")) Oi.text(file) else BookPack.volumeBytes(file)?.toString(Charsets.UTF_8)
            if (js == null) return null
            val payloadKey = if (OJC_VOLUME.matches(key) && js.contains("oi[\"ojc\"]")) "ojc" else key
            Books.sections(js, "oi[\"$payloadKey\"]")
        } catch (e: Throwable) {
            ErrLog.log("zsi.raw", key + " " + file + ": " + e.javaClass.simpleName)
            // قراءة ملف القسم فشلت ⇒ المفتاح بيبقى غير قابل للفتح، وده مش «القسم مش موجود».
            ReadFail.fail("zsi.raw", key + " " + file, e.javaClass.simpleName)
            null
        }
        synchronized(lock) { sectionsCache[k] = s }
        return s
    }

    private fun name(book: OiBook, vol: Int): String {
        val part = try { OiPaths.partLabel(book, vol) } catch (e: Throwable) { "" }
        if (part.isNotEmpty()) return book.name + " · " + part
        return if (maxOf(book.n, 1) > 1) book.name + " · الجزء " + vol else book.name
    }

    /** اسم مؤقت صريح لمفتاح مش في الكتالوج — مش اسم مخترع ومش مخفي. */
    private fun unknownName(key: String): String = "كتاب غير مسمّى · " + key

    private fun sections(book: OiBook, vol: Int): List<BookSection>? {
        val k = book.key + "#" + vol
        synchronized(lock) { if (sectionsCache.containsKey(k)) return sectionsCache[k] }
        val s = try { Oi.sections(book, vol) } catch (e: Throwable) {
            ErrLog.log("zsi.sections", book.key + " " + vol + ": " + e.javaClass.simpleName)
            ReadFail.fail("zsi.sections", book.key + " · " + vol, e.javaClass.simpleName)
            null
        }
        synchronized(lock) { sectionsCache[k] = s }
        return s
    }

    /**
     * نص القسم اللي الفهرس رقمه، أو `null` لو القسم مش متاح.
     *
     * 2026-12-14: [expectTitle] هو عنوان القسم **زي ما الفهرس شايله**. الرقم لوحده مكانش كفاية:
     * مفتاح موجود في الفهرس وفي الحزمة بعدد أقسام مختلف = رقم بيفتح على نص قسم تاني، ومفيش حاجة
     * كانت بتمنعها. العنوان اللي بيتبني من الحزمة لازم يبدأ بالعنوان اللي الفهرس شايله (الباني بيقطع
     * العنوان عند سقف، فالبادئة هي المقارنة الصح). مش مطابق ⇒ سطر `zsi.drift` بالاسم والرقم، و`null` —
     * القارئ بيقول «مش متاح»، مش بيعرض نص من مكان تاني.
     */
    fun lines(key: String, ordinal: Int, expectTitle: String = ""): List<String>? {
        val e = entry(key) ?: return null
        val pairs = ArrayList<Pair<String, String>>(e.parts.size)
        for (s in e.parts) pairs.add(Pair(s.title, s.text))
        if (expectTitle.isNotEmpty()) {
            val raw = try { ZsiDocs.titleOf(key, ordinal, pairs) } catch (t: Throwable) { null }
            if (raw == null || !raw.startsWith(expectTitle)) {
                // الرقم صح والحزمة اتغيرت ⇒ قسم تاني. عطل مسمّى ومتعدّ، مش `null` صامت.
                ErrLog.log("zsi.drift", key + "#" + ordinal + ": عنوان الفهرس «" + expectTitle.take(40) +
                    "» مش بداية عنوان الحزمة «" + (raw ?: "").take(40) + "» — مش هيتعرض")
                ReadFail.fail("zsi.drift", key + " #" + ordinal, "عنوان الفهرس مش بداية عنوان الحزمة")
                return null
            }
        }
        return try { ZsiDocs.pick(key, ordinal, pairs)?.map { DisplayText.of(it) } } catch (t: Throwable) {
            // نص القسم مش مقروء ⇒ القارئ بيقول «مش متاح»، والسبب لازم يتعرف باسمه.
            ReadFail.fail("zsi.lines", key + " #" + ordinal, t.javaClass.simpleName)
            null
        }
    }

    /** [LibSearch.Doc] جاهز للفتح — نفس الشكل اللي [zadcore.LibFastRows] بيطلبه. */
    fun doc(key: String, ordinal: Int): LibSearch.Doc? {
        val lines = lines(key, ordinal) ?: return null
        return LibSearch.Doc(key, lines.firstOrNull() ?: "", lines)
    }

    /** اسم الكتاب للعرض؛ لو مش متاح بيرجّع اسمًا مؤقتًا صريحًا بدل اسم مخترع. */
    fun name(key: String): String = entry(key)?.name ?: unknownName(key)

    fun volume(key: String): Int = entry(key)?.vol ?: 0

    fun resolvable(key: String): Boolean = entry(key) != null
}
