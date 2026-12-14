/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.Hifz
import zadcore.HifzCodec
import zadcore.HifzLegacy
import zadcore.Khatma
import zadcore.KhatmaWard

/**
 * تخزين «ورد المراجعة» و«خطة الختمة» في المخزن المشفّر — **مفتاح واحد لكل ميزة**، زي السمة ووضع العرض.
 *
 * ثلاث قواعد مقيسة هنا:
 *  ١. **القراءة ما ترميش أبدًا.** القيمة التالفة (بايتات مقطوعة، ترويسة غلط، سطر بايظ) بترجع فاضي أو
 *     بدون السطر البايظ، وبتتسجّل في [ErrLog] بتاج `HIFZ`. المستخدم بيفتح الشاشة ويلاقيها فاضية —
 *     مش التطبيق بيقفل.
 *  ٢. **الذاكرة هي المصدر في الجلسة.** بعد أى كتابة، القراءة التانية بترجع نفس اللي في الذاكرة، فالشاشة
 *     ما بتعيدش قراءة القرص كل مرة، وما فيش وميض بين الحفظ والقراءة.
 *  ٣. **الكتابة على طابور منفصل** ([CryptoStore.writeAsync])، مش على خيط الرسم: تقييم واحد بيكتب ملف
 *     مشفّر كامل، وده مش شغل الـmain thread.
 *
 * مفيش شبكة، مفيش صلاحية جديدة، ومفيش ملف برّه `filesDir/enc` (نفس مخزن الإعدادات المشفّر).
 */
object HifzStore {

    /** مفتاح جدول المراجعة. */
    const val KEY_DECK = "hifz.deck"

    /** مفتاح خطة الختمة. */
    const val KEY_PLAN = "khatma.plan"

    /** أول سطر في ملف الخطة. */
    const val PLAN_HEADER = "khatma1"

    /**
     * النهاردة كيوم مدني من تقويم الجهاز.
     * `java.util.Calendar` مش `java.time`: متاح من أول إصدار أندرويد، فالتطبيق ما بيحتاجش نسخة معيّنة
     * ولا مكتبة إضافية، واليوم بيتقرا بتوقيت الجهاز (مش UTC) فمش بيقلب نص الليل.
     */
    fun today(): Int {
        val c = java.util.Calendar.getInstance()
        return Khatma.toEpochDay(
            c.get(java.util.Calendar.YEAR),
            c.get(java.util.Calendar.MONTH) + 1,
            c.get(java.util.Calendar.DAY_OF_MONTH),
        )
    }

    private var deckCache: List<Hifz.Item>? = null
    private var planCache: Khatma.Plan? = null
    private var planLoaded = false

    /**
     * جدول المراجعة: من الذاكرة لو موجود، وإلا من المخزن المشفّر — **وبعد ترحيل الجدول القديم مرة واحدة**.
     *
     * ٢٠٢٦-١٢-١٢: كان في مخزن تقدّم تاني (`HifzSrs`) والمراجعة فيه ما كانتش بتوصل لهنا. الترحيل
     * بيقرا مفاتيحه القديمة (أسماء المفاتيح في [HifzLegacy]، مش هنا)، بيضيف اللي مش موجود،
     * وبعدها بيمسح القديم ويكتب علامة — فالعملية idempotent لو اتقطعت في النص.
     */
    fun loadDeck(): List<Hifz.Item> {
        deckCache?.let { return it }
        val raw = Guard.safe("hifz-read", null as ByteArray?) { CryptoStore.read(KEY_DECK) }
        var items = decodeDeck(raw)
        items = Guard.safe("hifz-migrate", items) { migrateLegacy(items) }
        deckCache = items
        return items
    }

    /** ترحيل واحد للجدول القديم. مابيرميش: أي فشل بيرجّع الجدول زي ما هو. */
    private fun migrateLegacy(items: List<Hifz.Item>): List<Hifz.Item> {
        val done = Guard.safe("hifz-migrated-flag", null as ByteArray?) { CryptoStore.read(HifzLegacy.MIGRATED_KEY) }
        if (done != null) return items
        val index = Guard.safe("hifz-legacy-index", "") {
            CryptoStore.read(HifzLegacy.INDEX_KEY)?.let { String(it, Charsets.UTF_8) } ?: ""
        }
        val ids = index.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val legacy = ArrayList<Pair<String, String>>(ids.size)
        for (id in ids) {
            val body = Guard.safe("hifz-legacy-read", null as ByteArray?) { CryptoStore.read(HifzLegacy.key(id)) }
            if (body != null && body.isNotEmpty()) legacy.add(id to String(body, Charsets.UTF_8))
        }
        val m = HifzLegacy.migrate(legacy, items, today())
        if (m.adopted > 0) {
            // 2026-12-13: نتيجة الترحيل ما بتتبلعش — لو الحفظ فشل، الترحيل بيتكرر في الفتح الجاي
            // (وهو idempotent) والفشل بيتعدّ في WriteFaults بدل ما يختفي.
            if (!Guard.safe("hifz-migrate-write", false) {
                    CryptoStore.writeNow(KEY_DECK, HifzCodec.encode(m.items).toByteArray(Charsets.UTF_8))
                }) WriteFaults.fail("hifz-migrate")
        }
        for (id in ids) {
            if (!Guard.safe("hifz-legacy-clear", false) { CryptoStore.writeNow(HifzLegacy.key(id), ByteArray(0)) }) {
                WriteFaults.fail("hifz-legacy-clear")
            }
        }
        if (!Guard.safe("hifz-legacy-index-clear", false) { CryptoStore.writeNow(HifzLegacy.INDEX_KEY, ByteArray(0)) }) {
            WriteFaults.fail("hifz-legacy-index")
        }
        if (!Guard.safe("hifz-migrated-mark", false) { CryptoStore.writeNow(HifzLegacy.MIGRATED_KEY, byteArrayOf(49)) }) {
            WriteFaults.fail("hifz-migrated-mark")
        }
        ErrLog.log("HIFZ", "legacy review table migrated: adopted=" + m.adopted + " rejected=" + m.rejected + " of " + legacy.size)
        return m.items
    }

    /**
     * تقييم عنصر واحد — **المسار الوحيد للتقدّم**، بينادى عليه كل عرض (شاشة الورد وكارت الورد).
     * بيرجّع العنصر الجديد، أو null لو المعرّف مش موجود أو التقييم برّه ٠–٥.
     */
    fun review(id: String, grade: Int, today: Int = today()): Hifz.Item? {
        val deck = loadDeck()
        val item = Hifz.byId(deck, id) ?: return null
        if (grade < 0 || grade > Hifz.TOP_GRADE) return null
        val next = Hifz.review(item, grade, today)
        saveDeck(Hifz.replace(deck, next))
        return next
    }

    /**
     * فك تشفير جدول من بايتات — مفصولة عن [CryptoStore] عن قصد عشان تتختبر على JVM من غير أندرويد.
     * ما بترميش: أى شكل غلط بيرجع قائمة فاضية + سطر في السجل.
     */
    fun decodeDeck(raw: ByteArray?): List<Hifz.Item> {
        if (raw == null || raw.isEmpty()) return emptyList()
        val text = Guard.safe("hifz-decode", null as String?) { String(raw, Charsets.UTF_8) }
        val d = HifzCodec.decode(text)
        if (text != null && !d.header) {
            ErrLog.log("HIFZ", "review deck has no valid header; ignored (" + raw.size + " bytes)")
        }
        if (d.dropped > 0) ErrLog.log("HIFZ", d.dropped.toString() + " review line(s) dropped as corrupt")
        return d.items
    }

    fun saveDeck(items: List<Hifz.Item>): Boolean {
        // 2026-12-13: الكاش كان بيتحدث قبل الكتابة، والنتيجة بتترمي في الحارس.
        val ok = Guard.safe("hifz-write", false) {
            CryptoStore.writeWait(KEY_DECK, HifzCodec.encode(items).toByteArray(Charsets.UTF_8))
        }
        if (!ok) { WriteFaults.fail("hifz-deck"); return false }
        deckCache = items
        return true
    }

    /** خطة الختمة المحفوظة، أو null لو مفيش خطة (أو القيمة تالفة). */
    fun loadPlan(): Khatma.Plan? {
        if (planLoaded) return planCache
        val raw = Guard.safe("khatma-read", null as ByteArray?) { CryptoStore.read(KEY_PLAN) }
        planCache = decodePlan(raw)
        planLoaded = true
        return planCache
    }

    /** فك تشفير خطة من بايتات — متسامحة بنفس القواعد: قيمة تالفة ⇒ null + سطر في السجل. */
    fun decodePlan(raw: ByteArray?): Khatma.Plan? {
        if (raw == null || raw.isEmpty()) return null
        val text = Guard.safe("khatma-decode", null as String?) { String(raw, Charsets.UTF_8) } ?: return null
        val lines = text.split('\n')
        if (lines.firstOrNull()?.trim() != PLAN_HEADER) {
            ErrLog.log("KHATMA", "plan has no valid header; ignored (" + raw.size + " bytes)")
            return null
        }
        val f = lines.getOrNull(1)?.split('\t') ?: return null
        if (f.size < 3) {
            ErrLog.log("KHATMA", "plan line has " + f.size + " fields; ignored")
            return null
        }
        val target = f[0].trim().toIntOrNull()
        val next = f[1].trim().toIntOrNull()
        val maxDaily = f[2].trim().toIntOrNull()
        if (target == null || next == null || maxDaily == null) {
            ErrLog.log("KHATMA", "plan fields are not numbers; ignored")
            return null
        }
        return Khatma.start(target, next, maxDaily)
    }

    /** للاختبارات فقط: ينسى الذاكرة كأن العملية بدأت من جديد (القرص مش بيتلمس). */
    internal fun forget() {
        deckCache = null
        planCache = null
        planLoaded = false
    }

    /** حفظ الخطة، أو مسحها بـnull (المخزن مفيهوش حذف: القيمة الفاضية = مفيش خطة). */
    fun savePlan(plan: Khatma.Plan?): Boolean {
        val text = if (plan == null) "" else
            PLAN_HEADER + "\n" + plan.targetDay + "\t" + plan.nextPage + "\t" + plan.maxDailyPages + "\n"
        val ok = Guard.safe("khatma-write", false) {
            CryptoStore.writeWait(KEY_PLAN, text.toByteArray(Charsets.UTF_8))
        }
        // 2026-12-14 (عيب مقيس: PlanStatusTest — «expected 21 but was 0» في ٣ تستات): الحفظ كان بيرجع
        // **قبل** ما يحدّث الكاش، فأي فشل كتابة (قرص ممتلئ · SafeMode · المخزن مقفول · مفيش مخزن أصلًا)
        // بيمسح الخطة من قدام المستخدم: يكتب تاريخ الختام، والشاشة تقول «مفيش خطة»، والاقتراح صفر.
        // الخطة بتفضل في الذاكرة، والفشل بيتسجل في WriteFaults والشاشة تقول «مش متحفظ» — الرسالة موجودة
        // أصلًا، اللي كان غلط إن الخطة نفسها تختفي.
        planCache = plan
        planLoaded = true
        if (!ok) { WriteFaults.fail("khatma-plan"); return false }
        return true
    }

    // ───── إضافات ٢٠٢٦-١٢-١١: نصوص جاهزة للشاشة من نفس المحرّك ─────
    // كلها قراءة فقط: ما بتكتبش، وما بتغيّرش توقيع أى دالة فوق. الحساب كله من [Hifz] و[Khatma]،
    // فالرقم اللي بيتقال هو نفسه الرقم اللي الشاشة بتعرضه: مصدر واحد للأرقام، ومفيش نص بيخالف الكارت.

    /** «٣ أيام» و«يومين» و«يوم واحد» بالعربي، بأرقام عربية. */
    private fun dayPhrase(n: Int): String = when (n) {
        1 -> "يوم واحد"
        2 -> "يومين"
        else -> ar(n) + " " + plural(n, "يوم", "يومين", "أيام")
    }

    // ───── ٢٠٢٦-١٢-١١: حالة الخطة من محرّك Khatma نفسه ─────
    // قبل كده كان `planStatus` بيطبع `plan.maxDailyPages` على إنه «وردك». ده سقف المستخدم مش الورد:
    // الورد بيتحسب كل يوم فى [Khatma.reschedule]، والسقف الافتراضى ٣٠ فأى خطة ٣٠ يوم كانت بتقول
    // «٣٠ صفحة» والصح ٢١. دلوقتى الأرقام كلها من `reschedule`، والحالة المستحيلة ليها نص واقتراح.

    /** حالة الخطة للعرض: نص جاهز، واقتراح تاريخ جديد لما الخطة تبقى مستحيلة. */
    class PlanView(
        val text: String,
        val suggestDays: Int,
        val suggestTargetDay: Int,
        val suggestPages: Int,
        val suggestMinutes: Int,
    ) {
        /** فيه اقتراح جاهز يتحفظ بزرار واحد. */
        val canApply: Boolean get() = suggestDays > 0 && suggestTargetDay > 0
    }

    /** أطول خطة بنقترحها افتراضيًا: ٣٠ يوم (ختمة الشهر). */
    private const val SUGGEST_DAYS = 30

    /**
     * حالة الخطة بكلام واحد — من [Khatma.reschedule]، مفيش حساب تانى هنا.
     * لو الهدف فات: مفيش «ورد ٦٠٤ صفحة»، فيه جملة إن الهدف فات واقتراح محسوب.
     */
    fun planView(today: Int = today()): PlanView {
        val plan = loadPlan() ?: return PlanView(
            "مفيش خطة ختمة بعد. حدد تاريخ الختام، والورد هيطلع لوحده من الباقي والأيام.",
            0, 0, 0, 0,
        )
        return when (val s = Khatma.reschedule(plan, today)) {
            is Khatma.State.Done -> PlanView(
                "ختمت المصحف. لو عايز ختمة جديدة، حدد تاريخ جديد.",
                0, 0, 0, 0,
            )
            is Khatma.State.Planned -> PlanView(
                "وردك " + ar(s.portion) + " صفحة كل يوم (" + ar(KhatmaWard.minutesFor(s.portion)) + " دقيقة)،" +
                    " وباقي " + dayPhrase((s.daysLeft - 1).coerceAtLeast(1)) + " على الهدف.",
                0, 0, 0, 0,
            )
            is Khatma.State.Impossible -> impossible(plan, s, today)
        }
    }

    /**
     * الخطة المستحيلة: نص بيقول الحقيقة، واقتراح تاريخ جديد مضمون إنه ممكن بالسقف الحالى.
     * الأيام المقترحة = الأكبر بين [SUGGEST_DAYS] وأقل أيام ممكنة بالسقف — فالاقتراح ما بيرجعش مستحيل تانى.
     */
    private fun impossible(plan: Khatma.Plan, s: Khatma.State.Impossible, today: Int): PlanView {
        val maxDaily = plan.maxDailyPages.coerceIn(1, Khatma.MAX_DAILY_PAGES)
        val need = Khatma.ceilDiv(s.remaining, maxDaily).coerceAtLeast(1)
        val days = if (need > SUGGEST_DAYS) need else SUGGEST_DAYS
        val target = today + days - 1
        val fresh = Khatma.reschedule(Khatma.start(target, plan.nextPage, plan.maxDailyPages), today)
        val pages = (fresh as? Khatma.State.Planned)?.portion ?: 0
        val minutes = KhatmaWard.minutesFor(pages)
        val head = when (s.reason) {
            Khatma.Reason.DEADLINE_PASSED ->
                "الهدف فات قبل النهاردة بـ" + dayPhrase((today - plan.targetDay).coerceAtLeast(1)) + "."
            Khatma.Reason.PACE_ABOVE_CEILING ->
                "الهدف اللي اخترته محتاج ورد أكبر من سقفك اليومي (" + ar(maxDaily) + " صفحة)."
        }
        val body = if (pages <= 0) "حدد تاريخ جديد من الشاشة." else
            " ختمة على " + ar(days) + " يوم = " + ar(pages) + " صفحة كل يوم (" + ar(minutes) + " دقيقة)."
        return PlanView(head + body, days, target, pages, minutes)
    }

    /** حالة الخطة كنص — نفس التوقيع القديم، والنص بقى من [planView]. */
    fun planStatus(today: Int = today()): String = planView(today).text

    /**
     * الزرار الواحد: بياخد الاقتراح ويحفظه كخطة جديدة من نفس الصفحة ونفس السقف.
     * بيرجع false لو مفيش اقتراح (خطة شغالة أو مفيش خطة) — فالشاشة تقدر تخفى الزرار.
     */
    fun applySuggestion(today: Int = today()): Boolean {
        val v = planView(today)
        if (!v.canApply) return false
        val plan = loadPlan() ?: return false
        savePlan(Khatma.start(v.suggestTargetDay, plan.nextPage, plan.maxDailyPages))
        return true
    }
}
