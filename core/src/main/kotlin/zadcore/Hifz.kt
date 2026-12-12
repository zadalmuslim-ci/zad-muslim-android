/* © زاد المسلم · 2026 */
package zadcore

/**
 * مراجعة الحفظ بالتباعد — SM-2 الحقيقي، منطق نقي بلا ساعة ولا منطقة زمنية ولا أندرويد.
 *
 * **ليه التاريخ رقم مش كائن تاريخ:** كل التواريخ هنا «يوم مدني» (epoch day: عدد الأيام من ١٩٧٠-٠١-٠١).
 * الرقم ده مالوش ساعة ولا منطقة زمنية، فمراجعة اتحسبت في القاهرة بتبان صح في أى مكان، والاختبار بيقدر
 * يعدّى شهور وسنين من غير ما يعتمد على ساعة الماكينة. التحويل لتاريخ مقروء في [Khatma] (نفس الحساب المدني).
 *
 * **الالتزام بالخوارزمية الأصلية (SuperMemo 2):**
 *  - الفاصل: أول مراجعة ناجحة = يوم، التانية = ٦ أيام، وبعدها `I(n) = round(I(n-1) × EF)`.
 *    الـEF المستخدم في الحساب هو **قبل** تحديثه في المراجعة دي — ده ترتيب الخوارزمية المنشورة.
 *  - الـease بيتحدّث بعد كل تقييم، ناجح أو فاشل: `EF' = EF + (0.1 − (5−q)(0.08 + (5−q)·0.02))`، بأرضية [MIN_EASE].
 *    (التقييم ٥ بيزوّد ٠٫١، و٤ ما بيغيّرش، و٣ بينقص ٠٫١٤، و٠ بينقص ٠٫٨.)
 *  - تقييم أقل من [PASS] (أي ٠–٢) = فشل: التكرارات ترجع صفر والفاصل يرجع يوم واحد من النهاردة.
 *  - الفاصل بسقف [MAX_INTERVAL_DAYS]: خطة مراجعة سنة كاملة كفاية لأى متن، وسقف صريح أحسن من رقم بيكبر
 *    لحد ما يفيض أو يبقى «بعد ٤٠ سنة» وهو مش مراجعة.
 *
 * **الحد المقيس:** الخوارزمية بتحسب **متى** تراجع، مش **إن** المراجعة حصلت. الورقة اللي المستخدم
 * بيقفل الشاشة قبل ما يقراها لسه بتتسجّل لو داس تقييم؛ التقييم نفسه هو الشهادة.
 */
object Hifz {

    /** الـease الابتدائي في SM-2. */
    const val START_EASE = 2.5

    /** أرضية الـease — طلب صريح: «ease لا ينزل تحت ١٫٣». */
    const val MIN_EASE = 1.3

    /** أول فاصل بعد أول مراجعة ناجحة. */
    const val FIRST_INTERVAL = 1

    /** سقف الفاصل بالأيام. */
    const val MAX_INTERVAL_DAYS = 365

    /** أقل تقييم بيتحسب نجاح (٣ وأعلى). */
    const val PASS = 3

    /** أعلى تقييم. */
    const val TOP_GRADE = 5

    /** قيمة «لسه ما اتزاكرش» في [Item.lastGrade] و[Item.lastDay]. */
    const val NEVER = -1

    /** نوع اللي بيتحفظ. */
    enum class Kind(val id: String, val label: String) {
        SURAH("surah", "سورة"),
        AYAH("ayah", "آية"),
        PAGE("page", "صفحة مصحف"),
        HADITH("hadith", "حديث"),
        MATN("matn", "متن");

        companion object {
            /** نوع من معرّفه، أو null لو المعرّف مش معروف (سطر تالف في المخزن). */
            fun byId(id: String): Kind? = values().firstOrNull { it.id == id }
        }
    }

    /**
     * عنصر محفوظ وجدول مراجعته.
     *
     * [due] و[added] و[lastDay] أيام مدنية. العنصر الجديد بيبدأ مستحقًا في يوم إضافته، فالورد بيمسك من
     * أول يوم بدل ما يفضل مستخبي أسبوع.
     */
    data class Item(
        val id: String,
        val kind: Kind,
        val title: String,
        val ref: String,
        val due: Int,
        val added: Int,
        val ease: Double = START_EASE,
        val interval: Int = 0,
        val reps: Int = 0,
        val lapses: Int = 0,
        val lastGrade: Int = NEVER,
        val lastDay: Int = NEVER,
    )

    /** عنصر جديد مستحق النهاردة. */
    fun newItem(kind: Kind, title: String, ref: String, today: Int): Item {
        val t = norm(title)
        val r = norm(ref)
        return Item(
            id = idFor(kind, t, r),
            kind = kind,
            title = t,
            ref = r,
            due = today,
            added = today,
        )
    }

    private fun norm(s: String): String = s.trim().replace(Regex("\\s+"), " ")

    /** معرّف ثابت من النوع والعنوان والموضع: نفس الحفظ ما بيتكررش لو المستخدم ضافه مرتين. */
    fun idFor(kind: Kind, title: String, ref: String): String =
        kind.id + "|" + norm(title) + "|" + norm(ref)

    /** ease مقروء: أي قيمة تالفة (صفر، سالب، NaN، لا نهائي) بترجع للابتدائي بدل ما تخرّب الجدول. */
    fun saneEase(e: Double): Double =
        if (e.isNaN() || e.isInfinite() || e < MIN_EASE) START_EASE else e

    private fun saneInt(v: Int, min: Int): Int = if (v < min) min else v

    /**
     * المراجعة نفسها: عنصر + تقييم ٠–٥ + النهاردة ⇒ العنصر بجدوله الجديد. دالة نقية، مش بتلمس العنصر الأصلي.
     *
     * @throws IllegalArgumentException لو التقييم برّه ٠–٥ — قيمة غلط ترمي ولا تسجّل تقييمًا ما حصلش.
     */
    fun review(item: Item, grade: Int, today: Int): Item {
        require(grade in 0..TOP_GRADE) { "grade must be 0..5, was " + grade }
        val ease0 = saneEase(item.ease)
        val reps0 = saneInt(item.reps, 0)
        val interval0 = saneInt(item.interval, 0)
        val gap = TOP_GRADE - grade

        // 2026-12-11 (قرار محمد): سلم التكرار الثابت ١·٣·٧·٢١·٦٠ بدل حساب SM-2 بالـease.
        // الدرجة بتتقرا من الفاصل المخزّن، فسجل قديم فيه ٦ أيام بيتعامل كدرجة ٣ (٧) مش بيتكسر.
        // الفشل بيرجّع للدرجة الأولى (يوم). الـease لسه بيتخزّن ويتعرض، بس مابقاش هو اللي بيحسب الفاصل.
        val reps: Int
        val rawInterval: Int
        if (grade < PASS) {
            reps = 0
            rawInterval = HifzLadder.nextDays(HifzLadder.FIRST_STEP, false)
        } else {
            reps = reps0 + 1
            // الدرجة اللي وصلها العنصر: عدد نجاحاته، أو أقرب درجة لفاصله المخزّن لو السجل قديم
            // (فاصل مش على السلّم زي ٦ أو ١٠ أو ٣٠٠). الأكبر هو الصحيح، ومفيش درجة تخرج من السلّم.
            rawInterval = HifzLadder.daysOf(HifzLadder.stepFor(reps0, interval0))
        }
        // شبكة أمان مقصودة: السلّم بيسقف عند ٦٠ يوم، فالحد ٣٦٥ ما بيتلمسش في المسار العادي.
        // سايبه عشان أي درجة جديدة تدخل السلّم ما تطلعش فاصل أكبر من سنة بصمت.
        val interval = rawInterval.coerceIn(FIRST_INTERVAL, HifzLadder.MAX_INTERVAL_DAYS)
        val ease = (ease0 + (0.1 - gap * (0.08 + gap * 0.02))).coerceAtLeast(MIN_EASE)
        return item.copy(
            ease = ease,
            interval = interval,
            reps = reps,
            lapses = saneInt(item.lapses, 0) + if (grade < PASS) 1 else 0,
            due = today + interval,
            lastGrade = grade,
            lastDay = today,
        )
    }

    /** المستحق النهاردة وكل اللي فاته: الأقدم استحقاقًا الأول، وبعدين النوع فالعنوان (ترتيب ثابت). */
    fun due(items: List<Item>, today: Int): List<Item> =
        items.filter { it.due <= today }
            .sortedWith(compareBy({ it.due }, { it.kind.ordinal }, { it.title }, { it.ref }))

    /** كام يوم فات على استحقاقه (صفر لو لسه مستحق النهاردة أو بعده). */
    fun overdueDays(item: Item, today: Int): Int = (today - item.due).coerceAtLeast(0)

    /**
     * أرقام الشاشة: إجمالي المحفوظ، المستحق النهاردة، اللي فات موعده، اللي اتراجع النهاردة،
     * وحجم ورد النهاردة (المستحق + اللي خلصته، فالنسبة ما تقلش لما تراجع).
     */
    class Stats(val total: Int, val due: Int, val overdue: Int, val reviewedToday: Int, val sessionTotal: Int) {
        /** اللي خلصته من ورد النهاردة. */
        val sessionDone: Int get() = reviewedToday
    }

    fun stats(items: List<Item>, today: Int): Stats {
        val d = due(items, today)
        return Stats(
            total = items.size,
            due = d.size,
            overdue = d.count { it.due < today },
            reviewedToday = items.count { it.lastDay == today },
            sessionTotal = d.size + items.count { it.lastDay == today },
        )
    }

    /** ضيف عنصر: لو نفس المعرّف موجود، الجدول القديم بيفضل زى ما هو (الإضافة التانية مش بتمسح تقدّم). */
    fun add(items: List<Item>, item: Item): List<Item> =
        if (items.any { it.id == item.id }) items else items + item

    fun remove(items: List<Item>, id: String): List<Item> = items.filter { it.id != id }

    /** استبدال عنصر بنسخته الجديدة — نفس المعرّف، والترتيب ما بيتغيّرش. */
    fun replace(items: List<Item>, item: Item): List<Item> =
        items.map { if (it.id == item.id) item else it }

    fun byId(items: List<Item>, id: String): Item? = items.firstOrNull { it.id == id }
}

/**
 * ترميز/فك ترميز جدول المراجعة — نص سطرى بسيط، كل عنصر في سطر، والحقول مفصولة بـtab.
 *
 * **التسامح هو المطلوب:** قيمة تالفة في المخزن (بايتات مقطوعة، سطر بايظ، نوع مش معروف) ما ترميش
 * وما تضيّعش الباقي: السطر البايظ بيتشال ويتحسب في [Decoded.dropped]، والباقي بيرجع. لو الترويسة نفسها
 * غلط، النتيجة جدول فاضي + [Decoded.header] = false — والطبقة اللي فوق بتسجّل الحالة.
 *
 * ليه مش JSON: المخزن مشفّر ومحلي، والشكل السطرى بيخلّي تلف سطر واحد يفقد سطر واحد بدل الملف كله.
 */
object HifzCodec {

    /** أول سطر في أى نسخة من الملف. */
    const val HEADER = "hifz1"

    /** عدد الحقول في السطر. */
    const val FIELDS = 12

    class Decoded(val items: List<Hifz.Item>, val dropped: Int, val header: Boolean)

    private fun clean(s: String): String = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

    fun encode(items: List<Hifz.Item>): String {
        val sb = StringBuilder()
        sb.append(HEADER).append('\n')
        for (it in items) {
            sb.append(clean(it.id)).append('\t')
                .append(it.kind.id).append('\t')
                .append(clean(it.title)).append('\t')
                .append(clean(it.ref)).append('\t')
                .append(it.ease).append('\t')
                .append(it.interval).append('\t')
                .append(it.reps).append('\t')
                .append(it.lapses).append('\t')
                .append(it.due).append('\t')
                .append(it.lastGrade).append('\t')
                .append(it.lastDay).append('\t')
                .append(it.added).append('\n')
        }
        return sb.toString()
    }

    /** فك الترميز بلا ما يرمي أبدًا. */
    fun decode(text: String?): Decoded {
        if (text == null) return Decoded(emptyList(), 0, false)
        val lines = text.split('\n')
        val first = lines.firstOrNull()?.trim() ?: ""
        if (first != HEADER) return Decoded(emptyList(), 0, false)
        val out = ArrayList<Hifz.Item>()
        val seen = HashSet<String>()
        var dropped = 0
        for (i in 1 until lines.size) {
            val raw = lines[i]
            if (raw.isBlank()) continue
            val f = raw.split('\t')
            val item = if (f.size == FIELDS) parse(f) else null
            if (item == null || !seen.add(item.id)) {
                dropped++
                continue
            }
            out.add(item)
        }
        return Decoded(out, dropped, true)
    }

    private fun parse(f: List<String>): Hifz.Item? {
        val id = f[0].trim()
        val kind = Hifz.Kind.byId(f[1].trim()) ?: return null
        val title = f[2].trim()
        if (id.isEmpty() || title.isEmpty()) return null
        val ease = f[4].trim().toDoubleOrNull() ?: return null
        val interval = f[5].trim().toIntOrNull() ?: return null
        val reps = f[6].trim().toIntOrNull() ?: return null
        val lapses = f[7].trim().toIntOrNull() ?: return null
        val due = f[8].trim().toIntOrNull() ?: return null
        val lastGrade = f[9].trim().toIntOrNull() ?: return null
        val lastDay = f[10].trim().toIntOrNull() ?: return null
        val added = f[11].trim().toIntOrNull() ?: return null
        if (ease.isNaN() || ease.isInfinite()) return null
        if (lastGrade < Hifz.NEVER || lastGrade > Hifz.TOP_GRADE) return null
        return Hifz.Item(
            id = id,
            kind = kind,
            title = title,
            ref = f[3].trim(),
            due = due,
            added = added,
            ease = ease.coerceAtLeast(Hifz.MIN_EASE),
            interval = if (interval < 0) 0 else interval,
            reps = if (reps < 0) 0 else reps,
            lapses = if (lapses < 0) 0 else lapses,
            lastGrade = lastGrade,
            lastDay = lastDay,
        )
    }
}
