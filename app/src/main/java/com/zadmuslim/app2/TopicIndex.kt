/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.Json
import zadcore.SearchNorm
import java.security.MessageDigest

/**
 * قارئ الفهرس الموضوعي (data/topic_index.js).
 *
 * العقد: الملف بيشيل موضوعات (العدد بيتقرأ من الملف، مش ثابت في الكود: النسخة اللي عندي ٣٠٠،
 * والنسخة الجديدة عند المالك ٣١٣ — فمفيش رقم مكتوب هنا ولا في التستات)، ولكل موضوع صيغ مكتوبة
 * وقائمة مواضع مرتّبة.
 * كل موضع = varint لفرق المعرّف + بايت درجة؛ المعرّف = نوع × 2^30 + فهرس (٠ قسم · ١ حديث · ٢ آية).
 * البحث بيرجّع **٣ مجموعات منفصلة بعدّاد لكل واحدة** — ممنوع الخلط في قائمة واحدة (شرط المالك).
 *
 * صفر شبكة · قراءة مرة واحدة · التخزين في الرام مقيس ومعلن في [RAM_BYTES].
 */
object TopicIndex {
    const val ASSET = "topic_index.js"
    const val BYTES = 70478
    const val SHA256 = "696e803f5cdfe84ad1f2a3d1bcbca9c43a4e9bee6dcd533ce1895e987ba0d9d9"

    /** سقف الملف: أي ملف أكبر من ده بيترفض قبل القراءة. */
    /** سقف مواضع الموضوع الواحد (نفس سقف الباني). */
    const val MAX_PER_TOPIC = 2000
    /** سقف المعروض في كل مجموعة — العدّاد بيفضل العدد الكلي. */
    const val MAX_SHOWN = 200
    /** الذاكرة المقاسة: ٥٠٦٬٠٠٢ بايت blob + أسماء وصيغ وإزاحات ≈ ٠٫٦ م.ب فوق نص الملف. */
    const val RAM_BYTES = 1_250_000

    const val G_AYAT = 0
    const val G_AHADITH = 1
    const val G_ABWAB = 2

    data class Hit(val group: Int, val book: String, val index: Int, val score: Int)
    data class Results(val ayat: List<Hit>, val ahadith: List<Hit>, val abwab: List<Hit>,
                       val ayatCount: Int, val ahadithCount: Int, val abwabCount: Int) {
        val total: Int get() = ayatCount + ahadithCount + abwabCount
        val empty: Boolean get() = total == 0
    }

    class BadAsset(m: String) : Exception(m)

    private class Model(val topics: List<String>, val variants: List<List<String>>,
                        val offsets: IntArray, val blob: ByteArray,
                        val books: List<String>, val hadithBooks: List<String>, val surahs: List<String>)

    @Volatile private var model: Model? = null
    @Volatile private var loadFault: String? = null

    /** آخر سبب رفض — الواجهة بتعرضه بدل نتيجة فاضية غامضة. */
    fun fault(): String? = loadFault

    fun isLoaded(): Boolean = model != null

    /** بتحمّل الملف مرة واحدة وتتحقّق من الحجم والبصمة قبل أي فك ترميز. */
    @Synchronized
    fun load(assetText: (String) -> String? = { BookPack.assetLoader?.invoke(it) }): Boolean {
        model?.let { return true }
        val text = assetText(ASSET)
        if (text == null) { loadFault = "الملف مش موجود في الأصول: $ASSET"; return false }
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size != BYTES) { loadFault = "حجم غير مطابق: ${bytes.size} بدل $BYTES"; return false }
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        if (!sha.equals(SHA256, ignoreCase = true)) { loadFault = "بصمة غير مطابقة: $sha"; return false }
        return try {
            model = parse(text); true
        } catch (e: Exception) {
            loadFault = "فك الترميز فشل: ${e.message}"; false
        }
    }

    private fun parse(text: String): Model {
        val start = text.indexOf('{', text.indexOf("DB.topicIdx=").let { if (it < 0) 0 else it })
        if (start < 0) throw BadAsset("مفيش DB.topicIdx")
        val root = Json(text.substring(start)).parsePrefix() as? Map<*, *> ?: throw BadAsset("الجذر مش كائن")
        val t = (root["t"] as? List<*>)?.map { it as? String ?: "" } ?: throw BadAsset("مفيش t")
        val x = (root["x"] as? List<*>)?.map { row ->
            (row as? List<*>)?.map { it as? String ?: "" } ?: emptyList()
        } ?: throw BadAsset("مفيش x")
        val o = (root["o"] as? List<*>)?.map { (it as? Number)?.toInt() ?: throw BadAsset("o مش أرقام") }?.toIntArray()
            ?: throw BadAsset("مفيش o")
        val p = root["p"] as? String ?: throw BadAsset("مفيش p")
        val books = (root["books"] as? List<*>)?.map { it as? String ?: "" } ?: emptyList()
        val had = (root["had"] as? List<*>)?.map { it as? String ?: "" } ?: emptyList()
        val surahs = (root["surahs"] as? List<*>)?.map { it as? String ?: "" } ?: emptyList()
        if (o.size != t.size + 1) throw BadAsset("جدول الإزاحات ${o.size} مقابل ${t.size} موضوعًا")
        val blob = b64(p)
        if (o.last() != blob.size) throw BadAsset("آخر إزاحة ${o.last()} مش حجم الـblob ${blob.size}")
        return Model(t, x, o, blob, books, had, surahs)
    }

    /** بحث بموضوع: تطبيع بنفس محرك البحث المشحون، مطابقة على الصيغ، وإرجاع ٣ مجموعات. */
    fun search(query: String): Results {
        val m = model ?: return Results(emptyList(), emptyList(), emptyList(), 0, 0, 0)
        val q = SearchNorm.norm(query)
        if (q.isEmpty()) return Results(emptyList(), emptyList(), emptyList(), 0, 0, 0)
        val matched = ArrayList<Int>()
        for (i in m.topics.indices) {
            var hit = false
            for (v in m.variants[i]) {
                val nv = SearchNorm.norm(v)
                if (nv == q || nv.startsWith(q + " ") || q.startsWith(nv + " ")) { hit = true; break }
            }
            if (hit) matched.add(i)
        }
        val best = HashMap<Int, Int>()
        for (ti in matched) {
            var i = m.offsets[ti]; val end = m.offsets[ti + 1]; var prev = 0; var seen = 0
            while (i < end && seen < MAX_PER_TOPIC) {
                val (d, ni) = varint(m.blob, i); i = ni
                prev += d
                val score = m.blob[i].toInt() and 0xFF; i += 1
                val old = best[prev]
                if (old == null || score > old) best[prev] = score
                seen++
            }
        }
        val ayat = ArrayList<Hit>(); val ahadith = ArrayList<Hit>(); val abwab = ArrayList<Hit>()
        for ((id, sc) in best) {
            val type = id ushr 30
            val idx = id and 0x3FFFFFFF
            when (type) {
                0 -> abwab.add(Hit(G_ABWAB, m.books.getOrElse(idx / 1_000_000) { "?" }, idx % 1_000_000, sc))
                1 -> ahadith.add(Hit(G_AHADITH, m.hadithBooks.getOrElse(idx / 1_000_000) { "?" }, idx % 1_000_000, sc))
                // 2026-12-11: الترميز في topic_v11 هو سورة ٠-based × ١٠٠٠ + آية ٠-based (مقيس: بفرضية
                // ١-based بيطلع ٤١٣ مرجع مستحيل، وبـ٠-based صفر). العرض ١-based، فبنزوّد واحد هنا مرة واحدة
                // بدل ما كل مستهلك يفتكر. من غيرها المستخدم يشوف «البقرة ٤١» بدل «٤٢».
                2 -> ayat.add(Hit(G_AYAT, m.surahs.getOrElse(idx / 1000) { "?" }, ayahNumber(idx), sc))
            }
        }
        ayat.sortByDescending { it.score }; ahadith.sortByDescending { it.score }; abwab.sortByDescending { it.score }
        return Results(ayat.take(MAX_SHOWN), ahadith.take(MAX_SHOWN), abwab.take(MAX_SHOWN),
                       ayat.size, ahadith.size, abwab.size)
    }

    /** أسماء الكتب/الأحاديث/السور — الواجهة بتعرضها مع الموضع. */
    /** رقم الآية للعرض من الترميز المخزّن (آية ٠-based) — دالة واحدة عشان التست يقيسها. */
    internal fun ayahNumber(raw: Int): Int = raw % 1000 + 1

    fun bookName(i: Int): String = model?.books?.getOrNull(i) ?: "?"
    fun hadithBookName(i: Int): String = model?.hadithBooks?.getOrNull(i) ?: "?"
    fun surahName(i: Int): String = model?.surahs?.getOrNull(i) ?: "?"
    fun topicCount(): Int = model?.topics?.size ?: 0

    /**
     * أسماء الموضوعات زي ما هي في الملف — للعرض والاختيار في الشاشة.
     * (الإضافة الوحيدة على الملف: كان فيه `topicCount()` بس، فالشاشة كانت هتعرض عدد ومش تعرض الأسماء.)
     */
    fun topics(): List<String> = model?.topics ?: emptyList()
    fun postings(): Int = model?.offsets?.let { it.last() } ?: 0


    // ======================= إضافات 2026-12-11 (بند الفهرس الموضوعي) =======================
    // الأصل فوق ما اتغيّرش: نفس القراءة الثنائية ونفس `search` ونفس السقوف. اللي اتضاف بس:
    // تحميل من نص (للتست ولمصدر غير BookPack)، وعدّ بالموضوع، والكتب الموصولة، وأول مقطع لكتاب.

    /** تحميل من نص الأصل مباشرة — نفس الحمايات (الحجم والبصمة) اللي في [load]، من غير BookPack. */
    @Synchronized
    fun loadFrom(text: String): Boolean {
        if (model != null) return true
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size != BYTES) { loadFault = "حجم غير مطابق: ${bytes.size} بدل $BYTES"; return false }
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        if (!sha.equals(SHA256, ignoreCase = true)) { loadFault = "بصمة غير مطابقة: $sha"; return false }
        return try { model = parse(text); true } catch (e: Exception) { loadFault = "فك الترميز فشل: ${e.message}"; false }
    }

    /** عدد المواضيع اللي بتطابق استعلام — العدّاد اللي الشاشة بتعرضه قبل ما تفتح. */
    fun topicCount(query: String): Int {
        val m = model ?: return 0
        val q = SearchNorm.norm(query)
        if (q.isEmpty()) return 0
        var n = 0
        for (i in m.topics.indices) {
            for (v in m.variants[i]) {
                val nv = SearchNorm.norm(v)
                if (nv == q || nv.startsWith(q + " ") || q.startsWith(nv + " ")) { n++; break }
            }
        }
        return n
    }

    /**
     * الكتب اللي ليها موضع واحد على الأقل في الفهرس — بمسح واحد للـblob ومحفوظة.
     * الرقم ده هو «كام كتاب موصول» اللي بيتقال في التقرير.
     */
    private var reachableCache: Set<String>? = null

    fun reachableBooks(): Set<String> {
        reachableCache?.let { return it }
        val m = model ?: return emptySet()
        val out = HashSet<String>()
        for (ti in m.topics.indices) {
            var i = m.offsets[ti]; val end = m.offsets[ti + 1]
            // المواضع مخزّنة **بفروق**: كل معرّف = اللي قبله + الفرق (زي `search` بالحرف).
            var prev = 0
            while (i < end) {
                val (d, ni) = varint(m.blob, i); i = ni
                prev += d
                i += 1 // بايت الدرجة — مش محتاجينه هنا
                val id = prev
                val type = id ushr 30
                val idx = id and 0x3FFFFFFF
                when (type) {
                    0 -> m.books.getOrNull(idx / 1_000_000)?.let { out.add(it) }
                    1 -> m.hadithBooks.getOrNull(idx / 1_000_000)?.let { out.add(it) }
                    2 -> m.surahs.getOrNull(idx / 1000)?.let { out.add(it) }
                }
            }
        }
        reachableCache = out
        return out
    }

    /**
     * أول مقطع في كتاب من فهرس المكتبة — اللمسة التالتة لما المستخدم يختار كتابًا بالاسم.
     * `null` لو الكتاب مش في الفهرس أو ملفه مش مقروء.
     */
    // `internal` مش `public`: `OiView` عرّفه المالك `internal` في OiLib.kt، والدالة العامة في Kotlin
    // مينفعش تكشف نوعًا أقل منها في الظهور (public function exposes its internal return type).
    // الاتنين في نفس الموديول، فالوصول من الشاشة والتست ما اتغيّرش.
    internal fun firstPassage(bookKey: String, lib: OiLib?, oiIndexJs: String): OiView.Reader? {
        val book = lib?.book(bookKey) ?: return null
        val vols = if (book.src == "direct") Direct.volumes(book) else Oi.volumes(book, oiIndexJs)
        val v = vols?.firstOrNull() ?: return null
        val secs = if (book.src == "direct") Direct.sections(book, v) else Oi.sections(book, v.id)
        val s = secs?.firstOrNull() ?: return null
        return OiView.Reader(book.cat, listOf(book), book, v, s)
    }

    private fun varint(b: ByteArray, from: Int): Pair<Int, Int> {
        var n = 0; var sh = 0; var i = from
        while (true) {
            val x = b[i].toInt() and 0xFF; i++
            n = n or ((x and 0x7F) shl sh)
            if (x and 0x80 == 0) return n to i
            sh += 7
            if (sh > 35) throw BadAsset("varint أطول من المسموح عند $from")
        }
    }

    private fun b64(s: String): ByteArray {
        val out = java.io.ByteArrayOutputStream(s.length * 3 / 4 + 4)
        var buf = 0; var bits = 0
        for (c in s) {
            val v = when (c) {
                in 'A'..'Z' -> c - 'A'
                in 'a'..'z' -> c - 'a' + 26
                in '0'..'9' -> c - '0' + 52
                '+', '-' -> 62
                '/', '_' -> 63
                '=' -> break
                else -> continue
            }
            buf = (buf shl 6) or v; bits += 6
            if (bits >= 8) { bits -= 8; out.write((buf shr bits) and 0xFF) }
        }
        return out.toByteArray()
    }
}
