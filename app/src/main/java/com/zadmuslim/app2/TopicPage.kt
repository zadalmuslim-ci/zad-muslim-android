/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * صفحة السورة — نموذج واحد بيتكرر على ١١٤ سورة، مبني من المحتوى المشحون **فقط**.
 *
 * **القاعدة الحاكمة (أمر المالك ٢٠٢٦-١٢-١٢: «دعم وطور باقصي درجة» + «تبقى لكل السور»):**
 *  - الآية بنص المصحف المشحون **بال بايت**: مفيش قص، ولا تشكيل مضاف، ولا حرف متغيّر.
 *  - التفسير من كتب التفسير المشحونة، ومعاه اسم العالم والكتاب والموضع.
 *  - عنوان الفرع **اقتباس**: إما عنوان محور مشحون في `assets/surah_maps/`، أو أول كلمات آية من المصحف.
 *  - مكان ما المحتوى المشحون ما يغطّيش سطرًا: [NO_SOURCE] بالحرف. **ممنوع** نكتب بديلًا من عندنا.
 *
 * الملف ده **حساب نقي**: بلا Compose، بلا ملفات، بلا حالة — عشان الـ١١٤ صفحة تتقاس في تست JVM عادي
 * (والقراءة الفعلية من الأصول/الباك في [TopicPageLoader]).
 *
 * **مفيش نص محتوى مكتوب هنا:** أسماء الكتب من [Tafsir.title] (مصدر واحد)، والعناوين من النص المشحون.
 */
object TopicPage {

    /** السطر الوحيد المسموح لما مفيش مصدر مشحون. مش بديل، ده إعلان غياب. */
    const val NO_SOURCE = "مفيش مصدر عندنا"

    /** أرضية الأفرع وسقفها — من طلب المالك: ٤–٦ أفرع حوالين محور الصفحة. */
    const val MIN_BRANCHES = 4
    const val MAX_BRANCHES = 6

    /** عدد كلمات العنوان المقتبس من أول الآية. القطع على حدّ كلمة، والمقصوص بياخد «…». */
    const val TITLE_WORDS = 5

    /**
     * سقف حروف العنوان. الزحمة بتتقاس بالعدد: عنوان من ١٠٤ حروف (أطول عنوان مقيس في الشجرة)
     * بيكسر البطاقة لـ٥ سطور على ١٥٧dp، والصفحة بتبقى جدولًا مش خريطة. ٣٤ حرفًا = سطرين
     * على بطاقة عمودين عند أصغر مقاس نص، وده اللي بيتقاس في `TopicPageLayoutTest`.
     * القطع على حدّ كلمة دايمًا، والكلمتين الأولى مضمونين حتى لو أطول من السقف.
     */
    const val TITLE_CHARS = 34

    /**
     * **الآية كاملة دايمًا** — ممنوع قصّ نص قرآني. البطاقة بتعرض [Branch.ayah] بالكامل،
     * والصفوف بتتراكم رأسيًا فالمساحة مش مشكلة. القص لسطر التفسير بس (اقتباس حرفي + «…»)،
     * والكامل في [Branch.tafsir] وبيتفتح في الكتاب. ٧٦ حرفًا ≈ سطرين على بطاقة ١٥٢dp.
     */
    const val PREVIEW_TAFSIR_CHARS = 76

    /** أنواع الأفرع: محور مشحون · آية · مقارنة بين تفسيرين (للسور اللي آياتها أقل من [MIN_BRANCHES]). */
    const val KIND_AXIS = "محور"
    const val KIND_AYAH = "آية"
    const val KIND_COMPARE = "مقارنة"

    /**
     * ترتيب كتب التفسير المشحونة داخل الأصول (`assets/vol/data/`). الترتيب مقيس: الميسر والمختصر
     * بيغطّوا ٦٢٣٦ آية كلها، والجلالين ٦٠١٠ — فالميسر أولًا، والجلالين آخر ملجأ.
     * (البغوي والسعدي في الباك مش في الأصول — `Tafsir.book` بيرجّع null ليهم لو الباك مش مستورد.)
     */
    val BOOKS: List<String> = listOf("muyassar", "mokhtasar", "jalalayn")

    class Ayah(val n: Int, val text: String)

    /**
     * مصدر نص واحد. [excerpt] = النص **معاينة مقتطفة** من الطبعة (مش المتن الكامل)، وبيتعرض
     * معلَّمًا بكده — نفس قاعدة `SurahMap` (القاعدة ٣).
     */
    class Source(val bookId: String, val work: String, val span: String, val excerpt: Boolean = false) {
        /**
         * السطر المعروض: اسم الكتاب والموضع. **الأرقام عربية-هندية** زي باقي الشاشة
         * (قرار المالك: التطبيق عربي بالكامل — ومفيش سبب تقني يخلّي المرجع لاتيني؛
         * الخط المشحون بيرسم الاتنين، و`ar` بس بتحوّل الأرقام).
         * [span] نفسه بيفضل `سورة:آية` بالأرقام اللاتينية عشان يتحوّل لمساحة بيانات ومفاتيح.
         */
        val label: String get() = if (excerpt) "$work — ${ar(span)} · مقتطف" else "$work — ${ar(span)}"
    }

    class Branch(
        val id: String,
        /** اقتباس من لفظ الآية أو عنوان محور مشحون — مفيش عنوان من عندنا. */
        val title: String,
        /** من فين العنوان: «الآية ٣» أو «محور السورة». */
        val titleRef: String,
        val from: Int,
        val to: Int,
        /** أول آية في الفرع، بنص المصحف. */
        val ayah: Ayah,
        val source: Source?,
        val tafsir: String?,
        val kind: String,
    ) {
        val hasSource: Boolean get() = source != null && !tafsir.isNullOrBlank()

        /** سطرا التفسير في البطاقة: اقتباس مقصوص، والكامل في [tafsir] وبيتفتح في الكتاب. */
        val tafsirPreview: String get() = clip(tafsir ?: "", PREVIEW_TAFSIR_CHARS)
    }

    class Page(
        val surah: Int,
        val name: String,
        val revelation: String,
        val ayahCount: Int,
        val ayahs: List<Ayah>,
        val branches: List<Branch>,
        /** محور الصفحة كما هو مشحون في خريطة السورة — `null` لما الخريطة مش فيها عنوان محور. */
        val spine: String?,
        val notes: List<String>,
    ) {
        val sourcedBranches: Int get() = branches.count { it.hasSource }
        val books: List<String> = branches.mapNotNull { it.source?.work }.distinct()

        /** صفحة فاضية = آيات صفر أو تفسير صفر. دي اللي البوابة بترفضها (FAIL مش «جزئي»). */
        val empty: Boolean get() = ayahs.isEmpty() || branches.none { it.hasSource }
    }

    /**
     * بيبني الصفحة من بيانات مشحونة. [tafsir] بترجّع نص التفسير أو `null` (مالكش مدخل في الكتاب ده)،
     * و[bookTitle] بترجّع اسم الكتاب المعروض — الافتراضي [Tafsir.title] عشان مفيش كتالوج تاني للأسماء.
     */
    fun build(
        surah: zadcore.Surah,
        map: SurahMap.Surah?,
        tafsir: (book: String, surah: Int, ayah: Int) -> String?,
        bookTitle: (String) -> String = { Tafsir.title(it) },
    ): Page {
        val ayahs = surah.verses.mapIndexed { i, t -> Ayah(i + 1, t) }
        val notes = ArrayList<String>()
        val out = ArrayList<Branch>()
        val titles = HashSet<String>()

        fun add(b: Branch): Boolean = if (titles.add(b.title)) { out.add(b); true } else false

        // ١) محاور السورة المشحونة (عناوينها من لفظ الآيات).
        for (b in axisBranches(map, ayahs, tafsir, bookTitle, notes)) add(b)
        if (out.size > MAX_BRANCHES) {
            val keep = biggest(out, MAX_BRANCHES)
            out.clear(); titles.clear()
            for (b in keep) add(b)
        }

        // ٢) محاور أقل من الأرضية: نكمّل من آيات لسه مش مغطاة، بترتيب المصحف.
        if (out.size < MIN_BRANCHES) {
            val covered = BooleanArray(ayahs.size + 2)
            for (b in out) for (a in b.from..b.to) if (a in 1..ayahs.size) covered[a] = true
            val free = (1..ayahs.size).filter { !covered[it] }
            if (free.isNotEmpty()) notes.add("محاور مشحونة ${out.size} — اتكمّلت من آيات السورة نفسها.")
            for (n in spread(free, minOf(free.size, MAX_BRANCHES - out.size))) {
                add(ayahBranch(surah.n, ayahs[n - 1], tafsir, bookTitle, notes))
            }
        }

        // ٣) الخريطة بتغطّي السورة كلها بمحور واحد (سور قصيرة): الأفرع من الآيات نفسها.
        if (out.size < MIN_BRANCHES) {
            val byAyah = ayahBranches(surah.n, ayahs, tafsir, bookTitle, notes)
            if (byAyah.size > out.size) {
                notes.add("محور مشحون واحد بيغطّي السورة — الأفرع من الآيات نفسها.")
                out.clear(); titles.clear()
                for (b in byAyah) add(b)
            }
        }

        // ٤) آيات أقل من الأرضية: فرع تفسير تانٍ لنفس الآية — نص مشحون بمصدر تاني، مش تكرار.
        if (out.size < MIN_BRANCHES) {
            val first = ayahs.firstOrNull()
            if (first != null) for (book in BOOKS) {
                if (out.size >= MIN_BRANCHES) break
                if (out.any { it.source?.bookId == book }) continue
                val text = tafsir(book, surah.n, first.n)?.trim()
                if (text.isNullOrEmpty()) continue
                add(
                    Branch(
                        id = pageKey(surah.n, first.n, first.n) + ":cmp-" + book,
                        title = bookTitle(book),
                        titleRef = "الآية " + first.n + " · تفسير ثانٍ",
                        from = first.n,
                        to = first.n,
                        ayah = first,
                        source = Source(book, bookTitle(book), "${surah.n}:${first.n}"),
                        tafsir = text,
                        kind = KIND_COMPARE,
                    ),
                )
                notes.add("آيات السورة أقل من $MIN_BRANCHES — الفرع ده تفسير ثانٍ للآية ${first.n}.")
            }
        }

        // ٥) آخر ملجأ: أي آية لسه ما استعملتش كعنوان.
        if (out.size < MIN_BRANCHES) {
            for (a in ayahs) {
                if (out.size >= MIN_BRANCHES) break
                add(ayahBranch(surah.n, a, tafsir, bookTitle, notes))
            }
        }

        return Page(
            surah = surah.n,
            name = surah.name,
            revelation = surah.type,
            ayahCount = ayahs.size,
            ayahs = ayahs,
            branches = out.sortedWith(compareBy({ it.from }, { it.kind })),
            spine = map?.blocks?.firstOrNull { it.title != null }?.title,
            notes = notes.distinct(),
        )
    }

    // ------------------------------------------------------------------ بناء الأفرع

    private fun axisBranches(
        map: SurahMap.Surah?,
        ayahs: List<Ayah>,
        tafsir: (String, Int, Int) -> String?,
        bookTitle: (String) -> String,
        notes: MutableList<String>,
    ): List<Branch> {
        if (map == null) {
            notes.add("مفيش خريطة مشحونة للسورة — الأفرع من الآيات نفسها.")
            return emptyList()
        }
        if (ayahs.isEmpty()) return emptyList()
        val out = ArrayList<Branch>()
        for (block in map.blocks) for (t in block.topics) {
            // عنوان المحور بياخد نفس سقف الحروف، بس **كاقتباس حرفي**: أول كلمات العنوان المشحون + «…».
            val title = quote(t.title)
            if (title.isEmpty()) continue
            val from = t.from.coerceIn(1, ayahs.size)
            val to = t.to.coerceIn(from, ayahs.size)
            // القاعدة ٤ من خريطة السورة: العنوان مقتبس من `src_ayah` — فالفرع بيفتح على نفس الآية
            // اللي العنوان اتنسخ منها، مش على أول الآية في النطاق.
            val src = t.srcAyah.coerceIn(1, ayahs.size)
            val a = ayahs[src - 1]
            // 2026-12-13 (قرار main): تفسير المحور الأول بمصدره وموضعه، وبعده أول كتاب مشحون.
            // كان بيتستعمل بس لو الكتب مالهاش مدخل للآية — والميسر مغطي 6236/6236، فـ2407 مقتطف
            // مشحون في خرائط السور كانوا مش بيتعرضوا ولا مرة.
            // كتاب المحور لو مش مشحون في Tafsir.kt ⇒ يتعرض باسمه بلا رابط (`excerpt = true`)، مش يتخفي.
            val own = if (t.tafsirText.isNotBlank() && t.tafsirBookAr.isNotBlank()) {
                // مفتاح الخريطة `bagh` = `baghawi` في Tafsir.kt (تأكيد المالك 2026-12-13)
                val key = if (t.tafsirBook == "bagh") "baghawi" else t.tafsirBook
                val shipped = Tafsir.book(key) != null
                Source(if (shipped) key else "map", t.tafsirBookAr, t.tafsirSpan, excerpt = !shipped) to
                    t.tafsirText.trim()
            } else null
            val hit = firstSource(tafsir, bookTitle, map.number, a.n)
            val chosen = own ?: hit
            out.add(
                Branch(
                    // ⚠️ مش `t.id`: الـid بتاع الموضوع موضعي (`t12`) وبيتغيّر لما عدد المواضيع يتغيّر،
                    // فصفحة كانت هتفتح على موضوع تاني بصمت. المفتاح من **النطاق**: `سورة:من-إلى`.
                    id = pageKey(map.number, from, to),
                    title = title,
                    titleRef = "محور السورة",
                    from = from,
                    to = to,
                    ayah = a,
                    source = chosen?.first,
                    tafsir = chosen?.second,
                    kind = KIND_AXIS,
                ),
            )
        }
        if (out.isEmpty()) notes.add("محاور السورة المشحونة فاضية — الأفرع من الآيات نفسها.")
        return out
    }

    private fun ayahBranches(
        surah: Int,
        ayahs: List<Ayah>,
        tafsir: (String, Int, Int) -> String?,
        bookTitle: (String) -> String,
        notes: MutableList<String>,
    ): List<Branch> {
        if (ayahs.isEmpty()) return emptyList()
        val idx = spread((1..ayahs.size).toList(), minOf(ayahs.size, MAX_BRANCHES))
        val out = ArrayList<Branch>(idx.size)
        for (n in idx) out.add(ayahBranch(surah, ayahs[n - 1], tafsir, bookTitle, notes))
        return out
    }

    private fun ayahBranch(
        surah: Int,
        a: Ayah,
        tafsir: (String, Int, Int) -> String?,
        bookTitle: (String) -> String,
        notes: MutableList<String>,
    ): Branch {
        val hit = firstSource(tafsir, bookTitle, surah, a.n)
        if (hit == null) notes.add("الآية ${a.n}: " + NO_SOURCE)
        return Branch(
            id = pageKey(surah, a.n, a.n),
            title = quote(a.text),
            titleRef = "الآية " + a.n,
            from = a.n,
            to = a.n,
            ayah = a,
            source = hit?.first,
            tafsir = hit?.second,
            kind = KIND_AYAH,
        )
    }

    /** أول كتاب مشحون عنده نص للآية، بترتيب [BOOKS]. `null` = مفيش مصدر عندنا. */
    private fun firstSource(
        tafsir: (String, Int, Int) -> String?,
        bookTitle: (String) -> String,
        surah: Int,
        ayah: Int,
    ): Pair<Source, String>? {
        for (book in BOOKS) {
            val text = tafsir(book, surah, ayah)?.trim()
            if (!text.isNullOrEmpty()) return Source(book, bookTitle(book), "$surah:$ayah") to text
        }
        return null
    }

    // ------------------------------------------------------------------ دوال نقية مقيسة

    /**
     * عنوان مقتبس: أول [words] كلمات بحد أقصى [chars] حرفًا. القطع على حدّ كلمة دايمًا،
     * والمقصوص بياخد «…» — عشان القارئ يعرف إن ده أول العنوان مش عنوان مخترع.
     */
    fun quote(text: String, words: Int = TITLE_WORDS, chars: Int = TITLE_CHARS): String {
        val t = text.trim()
        if (t.isEmpty()) return t
        val parts = t.split(' ')
        val take = ArrayList<String>(words)
        var len = 0
        for (part in parts) {
            if (take.size >= words) break
            val next = if (take.isEmpty()) part.length else len + 1 + part.length
            if (take.size >= 2 && next > chars) break
            take.add(part)
            len = next
        }
        val joined = take.joinToString(" ")
        return if (take.size < parts.size) joined + "…" else joined
    }

    /**
     * مفتاح الفرع الثابت: `سورة:من-إلى` — مبني على **النطاق** مش على ترتيب الموضوع في الملف.
     * `id` الموضوع موضعي (`t%d`) واتغيّر ١٠٦٣ ← ٢٤٠٧، فأي ربط بيه بيفتح على موضوع تاني بصمت.
     */
    fun pageKey(surah: Int, from: Int, to: Int): String = "$surah:$from-$to"

    /** اقتباس مقصوص عند حدّ كلمة: مفيش كلمة مقصوصة نصّين، والقاطع «…» بيعلن إن ده أول النص. */
    fun clip(text: String, chars: Int): String {
        val t = text.trim()
        if (t.length <= chars) return t
        var cut = t.lastIndexOf(' ', chars.coerceAtMost(t.length - 1))
        if (cut <= 0) cut = chars.coerceAtMost(t.length - 1)
        return t.substring(0, cut).trimEnd() + " …"
    }

    /** أفرع بأكبر نطاق آيات، بترتيب المصحف بعد الاختيار (حتمي: مفيش عشوائية). */
    private fun biggest(list: List<Branch>, cap: Int): List<Branch> =
        list.sortedWith(compareByDescending<Branch> { it.to - it.from }.thenBy { it.from })
            .take(cap)
            .sortedBy { it.from }

    /** أقصى [k] عناصر موزّعة على القايمة بالعدل، بأول وآخر عنصر دايمًا (حتمي). */
    fun spread(items: List<Int>, k: Int): List<Int> {
        if (items.isEmpty() || k <= 0) return emptyList()
        if (k >= items.size) return items
        if (k == 1) return listOf(items.first())
        val out = ArrayList<Int>(k)
        for (i in 0 until k) {
            val at = Math.round(i.toDouble() * (items.size - 1) / (k - 1)).toInt()
            val v = items[at]
            if (out.isEmpty() || out.last() != v) out.add(v)
        }
        return out
    }
}

/**
 * القراءة الفعلية: المصحف من [Data]، المحاور من `assets/surah_maps/`، والتفسير من [Tafsir].
 * كل حاجة محاطة بـ[Guard] — صفحة سورة واحدة ما تسقّطش التطبيق.
 */
object TopicPageLoader {
    fun load(surah: Int): TopicPage.Page? = Guard.safe("topic-page-$surah", null as TopicPage.Page?) {
        val s = Data.quran.getOrNull(surah - 1) ?: return@safe null
        TopicPage.build(s, SurahMap.load(surah), tafsir = { book, su, ay -> Tafsir.dialogBody(book, su, ay) })
    }
}
