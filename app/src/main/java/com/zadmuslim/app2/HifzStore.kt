/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.Hifz
import zadcore.HifzCodec
import zadcore.Khatma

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

    /** جدول المراجعة: من الذاكرة لو موجود، وإلا من المخزن المشفّر. */
    fun loadDeck(): List<Hifz.Item> {
        deckCache?.let { return it }
        val raw = Guard.safe("hifz-read", null as ByteArray?) { CryptoStore.read(KEY_DECK) }
        val items = decodeDeck(raw)
        deckCache = items
        return items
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

    fun saveDeck(items: List<Hifz.Item>) {
        deckCache = items
        Guard.safe("hifz-write", Unit) {
            CryptoStore.writeAsync(KEY_DECK, HifzCodec.encode(items).toByteArray(Charsets.UTF_8))
        }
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
    fun savePlan(plan: Khatma.Plan?) {
        planCache = plan
        planLoaded = true
        val text = if (plan == null) "" else
            PLAN_HEADER + "\n" + plan.targetDay + "\t" + plan.nextPage + "\t" + plan.maxDailyPages + "\n"
        Guard.safe("khatma-write", Unit) {
            CryptoStore.writeAsync(KEY_PLAN, text.toByteArray(Charsets.UTF_8))
        }
    }

    // ───── إضافات ٢٠٢٦-١٢-١١: نصوص جاهزة للشاشة من نفس المحرّك ─────
    // كلها قراءة فقط: ما بتكتبش، وما بتغيّرش توقيع أى دالة فوق. الحساب كله من [Hifz] و[Khatma]،
    // فالرقم اللي بيتقال هو نفسه الرقم اللي الشاشة بتعرضه: مصدر واحد للأرقام، ومفيش نص بيخالف الكارت.

    /** مستحق النهاردة، من نفس المحرّك اللي الشاشة بتستعمله. */
    fun dueCount(today: Int = today()): Int = Hifz.stats(loadDeck(), today).due

    /** اللي فات موعده. */
    fun overdueCount(today: Int = today()): Int = Hifz.stats(loadDeck(), today).overdue

    /** «٣ أيام» و«يومين» و«يوم واحد» بالعربي، بأرقام عربية. */
    private fun dayPhrase(n: Int): String = when (n) {
        1 -> "يوم واحد"
        2 -> "يومين"
        else -> ar(n) + " " + plural(n, "يوم", "يومين", "أيام")
    }

    /**
     * تنبيه قبل النسيان: جملة واحدة، بأرقام عربية، بلا لوم.
     * بتقرا نفس أرقام الشاشة ([Hifz.stats])، فمافيش حالة يقول فيها نص «مستحق» والكارت فاضي.
     */
    fun reminder(today: Int = today()): String {
        val deck = loadDeck()
        if (deck.isEmpty()) return "لسه مفيش حاجة محفوظة. أضف أول سورة أو حديث، والمراجعة هتبدأ بكرة."
        val s = Hifz.stats(deck, today)
        if (s.due <= 0) return "مفيش مستحق النهاردة. اللي راجعته بيرجع لك يومه الجديد."
        val base = "مستحق النهاردة " + ar(s.due)
        return if (s.overdue > 0) base + "، منهم " + ar(s.overdue) + " فات موعده" else base
    }

    /**
     * حالة الخطة بكلام واحد: الورد اليومي والباقي على الهدف. مفيش حساب جديد هنا: الأرقام المحفوظة
     * هي اللي بتتقال، فلو الخطة اتظبطت من الشاشة النص بيتغيّر معاها. لو الهدف فات، الخطة بتفضل شغالة
     * والنص بيقول كده بلا لوم.
     */
    fun planStatus(today: Int = today()): String {
        val plan = loadPlan() ?: return "مفيش خطة ختمة بعد."
        val days = plan.targetDay - today
        val tail = when {
            days > 0 -> "باقي " + dayPhrase(days) + " على الهدف"
            days == 0 -> "الهدف النهاردة"
            else -> "الهدف كان قبل " + dayPhrase(-days) + "، والخطة لسه شغالة"
        }
        return "وردك " + ar(plan.maxDailyPages) + " صفحة كل يوم، و" + tail + "."
    }
}
