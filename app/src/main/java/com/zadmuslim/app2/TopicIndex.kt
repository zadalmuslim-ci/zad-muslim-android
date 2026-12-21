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
 * صفر شبكة · قراءة مرة واحدة · تقدير الرام بيتحسب من الموديل المحمّل نفسه في [ramBytes] (مش رقم ثابت).
 */
object TopicIndex {
    const val ASSET = "topic_index.js"
    /** **مولّدة من الأصل** — `tools/gen_topic_index_pins.py`، و`--check` بيرجّع ١ لو اتأخرت.
     *  ممنوع تتكتب بالإيد: الرقم المكتوب (٢٦٠٢٢٠) فضل ثابت والأصل بقى ٢٦٠٢٢٤، فكل `load()` كان بيفشل. */
    const val BYTES = TopicIndexPins.BYTES
    const val SHA256 = TopicIndexPins.SHA256

    /** سقف الملف: أي ملف أكبر من ده بيترفض قبل القراءة. */
    /** سقف مواضع الموضوع الواحد (نفس سقف الباني). */
    const val MAX_PER_TOPIC = 2000
    /** سقف المعروض في كل مجموعة — العدّاد بيفضل العدد الكلي. */
    const val MAX_SHOWN = 200
    /** الذاكرة بتتحسب من الموديل المحمّل في [ramBytes] — مفيش أرقام ثابتة هنا (كانت ٥٠٦٬٠٠٢ وغلطت مع تغيير الملف). */

    const val G_AYAT = 0
    const val G_AHADITH = 1
    const val G_ABWAB = 2

    /** طبقة الموضع: ١ و٢ و٣ زي ما هي في بايت الثقة، و٠ = غير مصنّفة (ما تتعرضش). */
    data class Hit(val group: Int, val book: String, val index: Int, val score: Int, val tier: Int = 0)

    data class Results(val ayat: List<Hit>, val ahadith: List<Hit>, val abwab: List<Hit>,
                       val ayatCount: Int, val ahadithCount: Int, val abwabCount: Int,
                       /** عدّادات الطبقات: [type * 4 + tier] — المجموع الكلي مش المعروض. */
                       val tiers: IntArray = IntArray(12),
                       /** الأبواب اللي اتشالت لأن كتابها مش مقروء — بتظهر للمستخدم، مش بتختفي. */
                       val droppedAbwab: Int = 0) {
        val total: Int get() = ayatCount + ahadithCount + abwabCount
        val empty: Boolean get() = total == 0

        /** عدد مواضع نوع (٠ أبواب · ١ أحاديث · ٢ آيات) في طبقة (١..٣). */
        fun tierCount(type: Int, tier: Int): Int =
            if (type in 0..2 && tier in 0..3) tiers[type * 4 + tier] else 0

        /** الطبقة ٣ لنوع — اللي بتظهر بعد «وسّع البحث». */
        fun hiddenThirdTier(type: Int): Int = tierCount(type, 3)
    }

    /**
     * الطبقة من بايت الثقة — **مقيسة من قيم الملف نفسه، مش مديات مكتوبة بالإيد.**
     *
     * القاعدة (قرار الوكيل 2026-12-11): صفر موضع بلا طبقة. فالحدود بتتولد وقت التحميل: القيم المتمايزة
     * بتترتب تنازليًا، وأكبر فجوتين بينها هما الفاصلين بين التلات طبقات. على v15.7 القيم ١٢
     * (٢٣٠ · ٢٢٠ · ٢١٠ · ٢٠٠ · ١٥٠ · ١٤٠ · ١٣٠ · ١٢٠ · ٧٠ · ٦٠ · ٥٠ · ٤٠) والفجوتين الكبار
     * (٥٠ بين ٢٠٠ و١٥٠ · ٥٠ بين ١٢٠ و٧٠) فبيطلع: ط١ ≥ ٢٠٠ · ط٢ ≥ ١٢٠ · ط٣ الباقي.
     * أي ملف جديد بيتقسّم لوحده، ومفيش قيمة تخرج بره الطبقات.
     *
     * 2026-12-11 (red team #11): في v16 القيم تلاتة (٢٢٠ · ١٤٠ · ٦٠)، فالفجوتين **متساويتين** (٨٠ و٨٠).
     * الترتيب هنا بيفصل صح: أكبر فجوة بتتاخد الأول (٢٢٠→١٤٠) والتانية بعدها (١٤٠→٦٠) — بس ده مش مضمون
     * لأي ملف بفجوات متساوية: لو ظهرت تالتة بنفس العرض، الاختيار بيمشي بترتيب المسح مش بمعنى. الملف ده
     * مقيس ومقبول، وأي ملف جديد بفجوات متساوية محتاج قاعدة أعلى من «أكبر فجوتين».
     */
    fun tierOf(score: Int): Int = when {
        score >= cut1 -> 1
        score >= cut2 -> 2
        else -> 3
    }

    /** حدود الطبقات المقيسة: [أقل قيمة في ط١, أقل قيمة في ط٢] — للشفافية والاختبار. */
    fun tierCutoffs(): IntArray = intArrayOf(cut1, cut2)

    /** توزيع الدرجات في الملف كما هو: hist[score] = عدد المواضع (لاختبار «صفر موضع بلا طبقة»). */
    fun scoreHistogram(): IntArray = scoreHist

    class BadAsset(m: String) : Exception(m)

    private class Model(val topics: List<String>, val variants: List<List<String>>,
                        val offsets: IntArray, val blob: ByteArray,
                        val books: List<String>, val hadithBooks: List<String>, val surahs: List<String>)

    @Volatile private var model: Model? = null
    @Volatile private var loadFault: String? = null
    /**
     * فشل مرة واحدة بس وافتكره.
     *
     * 2026-12-14: كان `model` بيفضل `null` بعد أي فشل، و`ScreenDef("topics")` الـlabel بتاعتها بتنادي
     * `load()` في **كل پروب** — يعني قراءة ٢٦٠ كيلو + SHA-256 + فشل، مع كل دورة recomposition، على كل شاشة.
     * النتيجة: الشجرة ما بتهداش (`Compose did not get idle`) و١٤ تست واقع على ٦ كلاسات مش مترابطة.
     *
     * **ونوعين فشل، مش نوع واحد (2026-12-14، عيب اتكشف بتست):** القفل الأعمى بيقتل الفهرس للجلسة كلها
     * بسبب فشل **عابر** واحد (الأصول لسه مش متجهزة، مخزن مقفول، ترتيب بدء التشغيل).
     *  • [failed] — **فشل حتمي**: الأصل اتقرا وبايتاته أو بصمته غلط، أو فك الترميز فشل. ده مش بيتصلّح
     *    بإعادة المحاولة، فيتقفل فورًا.
     *  • [absentAttempts] — **فشل عابر**: الأصل لسه مش متاح (`assetText` رجّعت null). بيتسمح بـ[3] محاولات
     *    عشان فشل واحد ما يقتلش الفهرس، وبعدها يقفل — عشان الحلقة تموت في كل الأحوال.
     */
    @Volatile private var failed = false
    /** عدّاد المحاولات اللي الأصل فيها مش موجود. صفر بعد أي قراءة ناجحة. */
    @Volatile private var absentAttempts = 0
    /** بعد كده الفشل العابر بيتعامل كحتمي — الحلقة لازم تموت حتى لو الأصل مش هييجي أبدًا. */
    const val MAX_ABSENT_ATTEMPTS = 3
    /** عدد المواضع الفعلي — اتعادّ من الـblob مرة واحدة عند التحميل. */
    @Volatile private var postingsCount = 0
    /** تقدير الرام من الموديل المحمّل (بايت) — بيتحسب وقت التحميل، مش رقم مكتوب في الكود. */
    @Volatile private var ramEstimate = 0
    /** حدود الطبقات المقيسة من قيم الملف: أقل قيمة في ط١ · أقل قيمة في ط٢. */
    @Volatile private var cut1 = 0
    @Volatile private var cut2 = 0
    /** توزيع الدرجات كما هي في الملف: hist[score] = عدد المواضع. */
    @Volatile private var scoreHist = IntArray(256)

    /** آخر سبب رفض — الواجهة بتعرضه بدل نتيجة فاضية غامضة. */
    fun fault(): String? = loadFault

    fun isLoaded(): Boolean = model != null

    /** بتحمّل الملف مرة واحدة وتتحقّق من الحجم والبصمة قبل أي فك ترميز. */
    @Synchronized
    fun load(assetText: (String) -> String? = { BookPack.assetLoader?.invoke(it) }): Boolean {
        model?.let { return true }
        if (failed) return false
        val text = assetText(ASSET)
        if (text == null) {
            // عابر: الأصل لسه مش متاح. محاولات معدودة، وبعدها قفل — الحلقة تموت والحالة بتتقال.
            absentAttempts++
            loadFault = "الملف مش موجود في الأصول: $ASSET (محاولة $absentAttempts من $MAX_ABSENT_ATTEMPTS)"
            if (absentAttempts >= MAX_ABSENT_ATTEMPTS) failed = true
            return false
        }
        absentAttempts = 0
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size != BYTES) { failed = true; loadFault = "حجم غير مطابق: ${bytes.size} بدل $BYTES"; return false }
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        if (!sha.equals(SHA256, ignoreCase = true)) { failed = true; loadFault = "بصمة غير مطابقة: $sha"; return false }
        return try {
            model = parse(text); true
        } catch (e: Exception) {
            failed = true; loadFault = "فك الترميز فشل: ${e.message}"; false
        }
    }

    /** للاختبار فقط: تصفير الحالة عشان الحالات التلاتة تتقاس في نفس الـJVM. */
    internal fun resetForTest() {
        model = null; loadFault = null; failed = false; absentAttempts = 0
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
        if (x.size != t.size) throw BadAsset("قوايم الصيغ ${x.size} مقابل ${t.size} موضوعًا")
        val blob = b64(p)
        if (o.last() != blob.size) throw BadAsset("آخر إزاحة ${o.last()} مش حجم الـblob ${blob.size}")
        // كل إزاحة في المدى ومتزايدة (مش آخر واحدة بس زي قبل كده).
        var lastOff = -1
        for (k in o.indices) {
            val v = o[k]
            if (v < 0 || v > blob.size) throw BadAsset("إزاحة $k خارج المدى: $v (حجم الـblob ${blob.size})")
            if (v < lastOff) throw BadAsset("جدول الإزاحات مش متزايد عند $k: $v بعد $lastOff")
            lastOff = v
        }
        // مسح واحد: يعدّ المواضع فعلًا، ويتحقق إن كل معرّف بيشاور على مصدر موجود في قوايم الملف،
        // وبيجمع توزيع الدرجات اللي منه بتتولد حدود الطبقات.
        val hist = IntArray(256)
        var counted = 0
        for (ti in t.indices) {
            var i = o[ti]; val end = o[ti + 1]; var prev = 0
            while (i < end) {
                var delta = 0; var shift = 0
                while (true) {
                    if (i >= end) throw BadAsset("فارينت مقطوع في الموضوع $ti")
                    val b = blob[i].toInt() and 0xFF; i++
                    delta = delta or ((b and 0x7F) shl shift)
                    if (b and 0x80 == 0) break
                    shift += 7
                    if (shift > 28) throw BadAsset("فارينت أطول من ٤ بايت في الموضوع $ti")
                }
                prev += delta
                if (i >= end) throw BadAsset("بايت الدرجة ناقص في الموضوع $ti")
                val scoreByte = blob[i].toInt() and 0xFF
                hist[scoreByte]++
                i++
                val type = prev ushr 30
                val idx = prev and 0x3FFFFFFF
                val resolves = when (type) {
                    0 -> idx / 1_000_000 < books.size
                    1 -> idx / 1_000_000 < had.size
                    2 -> idx / 1000 < surahs.size
                    else -> false
                }
                if (!resolves) throw BadAsset("معرّف $prev في الموضوع $ti بيشاور على مصدر مش موجود (نوع $type)")
                counted++
            }
        }
        // حدود الطبقات من القيم نفسها: أكبر فجوتين بين القيم المتمايزة.
        val distinct = ArrayList<Int>(16)
        for (v in 255 downTo 0) if (hist[v] > 0) distinct.add(v)
        when {
            distinct.isEmpty() -> { cut1 = 0; cut2 = 0 }
            distinct.size == 1 -> { cut1 = distinct[0]; cut2 = distinct[0] }
            distinct.size == 2 -> { cut1 = distinct[0]; cut2 = distinct[1] }
            else -> {
                var best1 = -1; var best2 = -1; var i1 = -1; var i2 = -1
                for (k in 0 until distinct.size - 1) {
                    val gap = distinct[k] - distinct[k + 1]
                    if (gap > best1) { best2 = best1; i2 = i1; best1 = gap; i1 = k }
                    else if (gap > best2) { best2 = gap; i2 = k }
                }
                if (i1 > i2) { val t = i1; i1 = i2; i2 = t }
                cut1 = distinct[i1]
                cut2 = distinct[i2]
            }
        }
        scoreHist = hist
        postingsCount = counted
        var ram = blob.size + o.size * 4 + (books.size + had.size + surahs.size) * 24
        for (name in t) ram += name.length * 2
        for (row in x) for (name in row) ram += name.length * 2
        ramEstimate = ram
        loadFault = null
        return Model(t, x, o, blob, books, had, surahs)
    }

    /** بحث بموضوع: تطبيع بنفس محرك البحث المشحون، مطابقة على الصيغ، وإرجاع ٣ مجموعات. */
    fun search(query: String, readable: ((String) -> Boolean)? = null): Results {
        val m = model ?: return Results(emptyList(), emptyList(), emptyList(), 0, 0, 0)
        val q = SearchNorm.norm(query)
        if (q.isEmpty()) return Results(emptyList(), emptyList(), emptyList(), 0, 0, 0)
        val matched = ArrayList<Int>()
        for (i in m.topics.indices) if (matches(q, m.variants[i])) matched.add(i)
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
        // عدّادات الطبقات من كل المواضع، مش من المعروض (المعروض مقصوص على MAX_SHOWN).
        val tierTally = IntArray(12)
        var droppedAbwab = 0
        for ((id, sc) in best) {
            val type = id ushr 30
            val idx = id and 0x3FFFFFFF
            // إضافة ٢٠٢٦-١٢-١٢: الباب اللي كتابه مش مقروء بيتشال **قبل** القص على MAX_SHOWN،
            // وقبل عدّاد الطبقات، وبيتعدّ. لو القص حصل الأول، الإصلاح هيخبّي أبوابًا مقروءة ترتيبها ٢٠١+.
            if (readable != null && type == 0) {
                val bk = m.books.getOrElse(idx / 1_000_000) { "" }
                if (bk.isEmpty() || !readable(bk)) { droppedAbwab++; continue }
            }
            val tier = tierOf(sc)
            if (type in 0..2) tierTally[type * 4 + tier]++
            when (type) {
                0 -> abwab.add(Hit(G_ABWAB, m.books.getOrElse(idx / 1_000_000) { "?" }, idx % 1_000_000, sc, tier))
                1 -> ahadith.add(Hit(G_AHADITH, m.hadithBooks.getOrElse(idx / 1_000_000) { "?" }, idx % 1_000_000, sc, tier))
                // 2026-12-11: الترميز في topic_v11 هو سورة ٠-based × ١٠٠٠ + آية ٠-based (مقيس: بفرضية
                // ١-based بيطلع ٤١٣ مرجع مستحيل، وبـ٠-based صفر). العرض ١-based، فبنزوّد واحد هنا مرة واحدة
                // بدل ما كل مستهلك يفتكر. من غيرها المستخدم يشوف «البقرة ٤١» بدل «٤٢».
                2 -> ayat.add(Hit(G_AYAT, m.surahs.getOrElse(idx / 1000) { "?" }, ayahNumber(idx), sc, tier))
            }
        }
        ayat.sortByDescending { it.score }; ahadith.sortByDescending { it.score }; abwab.sortByDescending { it.score }
        return Results(ayat.take(MAX_SHOWN), ahadith.take(MAX_SHOWN), abwab.take(MAX_SHOWN),
                       ayat.size, ahadith.size, abwab.size, tierTally, droppedAbwab)
    }

    /** أسماء الكتب/الأحاديث/السور — الواجهة بتعرضها مع الموضع. */
    /**
     * رقم الآية للعرض من الترميز المخزّن (آية ٠-based) — دالة واحدة عشان التست يقيسها.
     *
     * 2026-12-11 (red team #9): الأرقام مقيسة من `topic_index.js` المشحون (v16 · ٢٦٢٬٤٦٤ بايت):
     * ٨٬٩٩٢ موضع آية، منهم **٦٥ موضع** بترميز «آية ٠» (= أول آية في سورتها) على **٣٤ مرجعًا** مميّزًا.
     * بالقاعدة دي كلهم بيطلعوا ١ (مش ٠)، و٠ موضع بيرجع رقمًا بره مدى سورته.
     */
    internal fun ayahNumber(raw: Int): Int = raw % 1000 + 1

    fun bookName(i: Int): String = model?.books?.getOrNull(i) ?: "?"

    /**
     * اسم الكتاب **للعرض** من مفتاحه — ٢٠٢٦-١٢-١٢.
     *
     * ⚠️ `bookName(i: Int)` فوق **بترجّع المفتاح**، مش الاسم: `m.books` فيها مفاتيح (`z144 · z145 · z146`)،
     * والشاشة كانت بتطبعها للمستخدم زي ما هي. الاسم الحقيقي في كتالوج المكتبة (`oi_books.json`).
     * مفتاح مش في الكتالوج ⇒ «—»، **مش المفتاح الخام**: مفتاح في شاشة = عطل.
     */
    fun bookName(bookKey: String, lib: OiLib?): String = lib?.book(bookKey)?.name ?: "—"
    fun surahName(i: Int): String = model?.surahs?.getOrNull(i) ?: "?"
    /**
     * مطابقة الاستعلام على صيغ الموضوع بعد التطبيع: مساواة، أو بداية كلمة، أو **احتواء**
     * (الاستعلام جوّه العنوان) — عشان «صبر» يلاقي «الصبر»، و«حج» يلاقي «الحج» و«الحجر».
     * شرط المالك 2026-12-11: المساواة التامة لوحدها كانت بترجّع صفر لكلمة من غير «ال».
     */
    private fun matches(q: String, variants: List<String>): Boolean {
        for (v in variants) {
            val nv = SearchNorm.norm(v)
            if (nv == q || nv.startsWith(q + " ") || q.startsWith(nv + " ") || nv.contains(q)) return true
        }
        return false
    }

    /**
     * أقرب ٣ عناوين موضوعات لاستعلام مفيش له نتايج — الاقتراح في الشاشة الفاضية.
     * مسافة تحرير على النص المطبَّع (٣١٣ عنوانًا، فالحساب رخيص)، والأقرب الأول.
     */
    fun nearest(query: String, limit: Int = 3): List<String> {
        val m = model ?: return emptyList()
        val q = SearchNorm.norm(query)
        if (q.isEmpty()) return emptyList()
        val scored = ArrayList<Pair<Int, String>>(m.topics.size)
        for (t in m.topics) scored.add(editDistance(q, SearchNorm.norm(t)) to t)
        scored.sortBy { it.first }
        return scored.take(limit).map { it.second }
    }

    private fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val swap = prev; prev = cur; cur = swap
        }
        return prev[b.length]
    }

    fun topicCount(): Int = model?.topics?.size ?: 0

    /**
     * أسماء الموضوعات زي ما هي في الملف — للعرض والاختيار في الشاشة.
     * (الإضافة الوحيدة على الملف: كان فيه `topicCount()` بس، فالشاشة كانت هتعرض عدد ومش تعرض الأسماء.)
     */
    fun topics(): List<String> = model?.topics ?: emptyList()
    /**
     * عدد المواضع الفعلي — بيتعدّ من الـblob وقت التحميل.
     * قبل كده كان بيرجّع `offsets.last()`، وده **حجم الـblob بالبايت** مش عدد المواضع (العيب اللي اتقال في الهجوم).
     */
    fun postings(): Int = postingsCount

    /** تقدير الرام من الموديل المحمّل (blob + الإزاحات + نصوص الموضوعات والصيغ والمصادر). */
    fun ramBytes(): Int = ramEstimate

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
        return try { model = parse(text); true } catch (e: Exception) {
            ErrLog.log("topic.parse", "parse failed: " + e.javaClass.simpleName + " — " + e.message)
            loadFault = "فك الترميز فشل: ${e.message}"; false
        }
    }

    /** عدد المواضيع اللي بتطابق استعلام — العدّاد اللي الشاشة بتعرضه قبل ما تفتح. */
    fun topicCount(query: String): Int {
        val m = model ?: return 0
        val q = SearchNorm.norm(query)
        if (q.isEmpty()) return 0
        var n = 0
        for (i in m.topics.indices) if (matches(q, m.variants[i])) n++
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

    /**
     * ── إضافة ٢٠٢٦-١٢-١٢ (طلب المالك): **نتيجة بتفتح فاضي متظهرش.** ──
     *
     * [search] بيرجّع مواضع من الفهرس المشحون، والفهرس بيشاور على كتب المكتبة (٢٦٥ مفتاحًا)،
     * ومتن مئات الآلاف من أقسامها **مش مشحون**. فموضع زي ده لما المستخدم يدوس عليه بيلاقي شاشة فاضية،
     * ومش هيقول «ده الفهرس القديم» — هيقول «التطبيق مكسور».
     *
     * و[firstPassage] هي الحكم: بترجّع `null` لو الكتاب مش مقروء.
     *
     * **الفلتر على مجموعة الأبواب بس** (مواضع كتب المكتبة). مواضع الآيات بتفتح في المصحف، ومواضع
     * الأحاديث بتفتح في كتب حديث التطبيق (`bukhari · abudawud …`) — مش من المكتبة، فلو فلترناها
     * بـ[firstPassage] كنا هنمسحها كلها.
     *
     * ⚠️ **الفلتر نايم لحد ما الشاشة تبعت `lib`.** `search(query)` لوحده زي ما هو بالحرف.
     */
    private val readableCache = HashMap<String, Boolean>()

    fun clearReadableCache() {
        readableCache.clear()
    }

    /** هل الكتاب ده بيفتح فعلًا؟ الحكم من [firstPassage] نفسها، مش من قايمة مكتوبة بالإيد. */
    fun isReadable(bookKey: String, lib: OiLib?, oiIndexJs: String): Boolean {
        readableCache[bookKey]?.let { return it }
        val ok = firstPassage(bookKey, lib, oiIndexJs) != null
        // فهرس المكتبة لسه بيتقرا في الخلفية ⇒ «مش مقروء» دلوقتي مش حكم، وما يتخزّنش.
        if (ok || oiIndexJs.isNotEmpty()) readableCache[bookKey] = ok
        return ok
    }

    /** [search] + فلتر المقروئية. العدّاد [Results.droppedAbwab] بيقول كام باب اتشال. */
    fun searchReadable(query: String, lib: OiLib?, oiIndexJs: String): Results =
        search(query) { isReadable(it, lib, oiIndexJs) }

    private fun varint(b: ByteArray, from: Int): Pair<Int, Int> {
        var n = 0; var sh = 0; var i = from
        while (true) {
            val x = b[i].toInt() and 0xFF; i++
            n = n or ((x and 0x7F) shl sh)
            if (x and 0x80 == 0) return n to i
            sh += 7
            // 2026-12-11 (red team #8): `sh > 35` كان بيسمح بـsh = 35، و`x shl 35` في Kotlin = `x shl 3`
            // (الإزاحة بتتقص على ٣٢)، ففارينت ٥ بايت كان بيتقرا رقمًا غلط بدل ما يترفض. السقف ٢٨ = آخر
            // إزاحة في فارينت ٤ بايت، ونفس حارس [parse] في السطر ١٥٤.
            if (sh > 28) throw BadAsset("varint أطول من المسموح عند $from")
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
