/* © زاد المسلم · 2026 */
package com.zadmuslim.app2.muhasaba

import com.zadmuslim.app2.deeds.Deed
import com.zadmuslim.app2.deeds.DeedLog

/**
 * «محاسبة النفس» — المنطق النقي.
 *
 * قيود مقصودة زي خزنة الأعمال: صفر اعتماديات أندرويد، صفر شبكة، صفر صلاحيات، صفر ملفات.
 * كل التاريخ برقم يوم واحد (epoch day) وكل الدرجات أرقام صحيحة — فالتست بيقيس كل حاجة على الـJVM.
 *
 * الشكل: كل يوم له **خطة أسئلة** محسوبة من التاريخ نفسه ([MuhasabaBank.plan]) — ثمانية أسئلة ثابتة
 * واثنان متغيّران، فالأسئلة بتتغيّر يومًا بيوم والقايمة الأساسية ثابتة. الإجابات بتتخزّن بمعرّف السؤال
 * مش بترتيبه، فلو الخطة اتغيّرت في إصدار جاي، إجابات الأيام القديمة تفضل مربوطة بسؤالها الصح.
 */

/**
 * سؤال واحد. [deed] بيربطه بخزنة الأعمال لما يكون للسؤال عمل مسجَّل هناك (ورد · صيام · صدقة)،
 * و`null` يعني السؤال بيتسجّل هنا لوحده.
 */
class MuhasabaQuestion(val id: String, val text: String, val deed: Deed? = null)

/** سلّم التقييم: أربع درجات، وكل درجة ليها اسم بيتقرا. صفر = قصّرت، ٣ = أتممت. */
object MuhasabaScale {
    const val TOP = 3
    val LABELS = listOf("قصّرت", "بعضه", "غالبًا", "أتممت")

    fun valid(v: Int): Boolean = v in 0..TOP

    /** درجة يوم: النسبة من الكمال. -1 = مفيش إجابات أصلًا (مش صفر، عشان «مفيش» تبان مش «قصّرت في كل حاجة»). */
    fun percent(values: Collection<Int>): Int {
        if (values.isEmpty()) return -1
        var sum = 0
        for (v in values) sum += v.coerceIn(0, TOP)
        return Math.round(100.0 * sum / (values.size * TOP.toDouble())).toInt()
    }
}

/** بنك الأسئلة: ثمانية ثابتة + بنك بيتناوب عليه، والاختيار حتمي بالتاريخ. */
object MuhasabaBank {

    /** الأسئلة الثمانية اللي بتتسأل كل يوم. */
    val CORE: List<MuhasabaQuestion> = listOf(
        MuhasabaQuestion("wird", "قرأت وردي من القرآن؟", Deed.WIRD),
        MuhasabaQuestion("salah", "حافظت على الصلوات الخمس في وقتها؟"),
        MuhasabaQuestion("siyam", "صمت اليوم؟ (إن كان صيامًا مشروعًا)", Deed.SAWM),
        MuhasabaQuestion("sadaqa", "تصدّقت اليوم؟", Deed.SADAQA),
        MuhasabaQuestion("lisan", "حفظت لساني من الغيبة والكذب؟"),
        MuhasabaQuestion("nazar", "غضضت بصري عمّا لا يحل؟"),
        MuhasabaQuestion("birr", "بررت والديّ اليوم؟"),
        MuhasabaQuestion("sidq", "صدقت في قولي وعملي؟"),
    )

    /** بنك الأسئلة المتغيّرة — بيتناوب عليها يومًا بيوم، فاليوم مش زي أمسه. */
    val ROTATING: List<MuhasabaQuestion> = listOf(
        MuhasabaQuestion("witr", "أدّيت صلاة الوتر؟"),
        MuhasabaQuestion("adhkar", "قرأت أذكار الصباح والمساء؟"),
        MuhasabaQuestion("salawat", "صلّيت على النبي ﷺ عشر مرات؟"),
        MuhasabaQuestion("istighfar", "استغفرت مئة مرة؟"),
        MuhasabaQuestion("rahim", "وصلت رحمي وتواصلت مع قريب؟"),
        MuhasabaQuestion("halal", "تجنّبت الشبهات في مطعمي ومشربي؟"),
        MuhasabaQuestion("ghadab", "ضبطت غضبي؟"),
        MuhasabaQuestion("khidma", "أعنت محتاجًا أو خدمت أحدًا؟"),
        MuhasabaQuestion("jadal", "تركت الجدال ولو كنت محقًا؟"),
        MuhasabaQuestion("dua", "دعوت الله بقلب حاضر؟"),
        MuhasabaQuestion("ilm", "تعلّمت شيئًا من العلم الشرعي؟"),
        MuhasabaQuestion("jamaa", "حافظت على صلاة الجماعة؟"),
        MuhasabaQuestion("duha", "أدّيت صلاة الضحى؟"),
        MuhasabaQuestion("qiraa", "قرأت في كتاب نافع؟"),
        MuhasabaQuestion("nawm", "نمت مبكرًا وقمت للفجر؟"),
        MuhasabaQuestion("ghiba", "تجنّبت الغيبة والتجسّس؟"),
        MuhasabaQuestion("jayr", "أكرمت ضيفًا أو جارًا؟"),
        MuhasabaQuestion("waad", "وفيت بوعد أو موعد؟"),
        MuhasabaQuestion("mal", "تجنّبت الحرام في مالي؟"),
        MuhasabaQuestion("shukr", "شكرت الله على نعمة؟"),
        MuhasabaQuestion("sulh", "أصلحت بين اثنين؟"),
        MuhasabaQuestion("adha", "تجنّبت إيذاء أحد بيد أو كلمة؟"),
        MuhasabaQuestion("waqt", "بذلت وقتًا في نفع غيري؟"),
        MuhasabaQuestion("tark", "جاهدت نفسي على ترك عادة سيئة؟"),
    )

    /** عدد الأسئلة المتغيّرة في اليوم. */
    const val ROTATING_PER_DAY = 2

    /**
     * خطة اليوم: الثمانية الثابتة + نافذة من البنك المتغيّر.
     *
     * الاختيار حتمي: البداية = (اليوم × ٢) على طول البنك، فكل يومين بيتغيّر السؤالان، والقايمة كلها
     * بتتلف في ١٢ يومًا بلا تكرار داخل النافذة. نفس اليوم بيرجّع نفس الخطة دايمًا، على أي جهاز.
     */
    fun plan(epochDay: Int): List<MuhasabaQuestion> {
        val n = ROTATING.size
        if (n == 0) return CORE
// 2026-12-13 (قرار main): ده **مقصود** على مرساة ١٩٧٠-٠١-٠١ الضمنية (`epochDay mod الحجم`).
        // «حديث اليوم» هو الوحيد اللي على `DailyHadith.CYCLE_ANCHOR_DAY`. ما توحّدهمش: تغيير المرساة هنا
        // بيغيّر اللي بيظهر لمستخدمين حاليين بلا سبب، ومفيش عيب في الدورة نفسها (دورة كاملة = حجم المجموعة).
                        val start = Math.floorMod(epochDay.toLong() * ROTATING_PER_DAY, n.toLong()).toInt()
        val extra = (0 until ROTATING_PER_DAY).map { ROTATING[(start + it) % n] }
        return CORE + extra
    }

    /** كل الأسئلة بمعرّفاتها — للحل عند قراءة سجل قديم فيه سؤال مش في خطة يومه. */
    val BY_ID: Map<String, MuhasabaQuestion> =
        (CORE + ROTATING).associateBy { it.id }
}

/** سجل كامل: يوم → (معرّف السؤال → الدرجة). غير قابل للتغيير: كل عملية بترجّع سجلًا جديدًا. */
class MuhasabaLog(val days: Map<Int, Map<String, Int>> = emptyMap()) {

    fun answers(day: Int): Map<String, Int> = days[day] ?: emptyMap()

    fun value(day: Int, id: String): Int = days[day]?.get(id) ?: -1

    fun has(day: Int, id: String): Boolean = (days[day]?.get(id) ?: -1) >= 0

    /** كتابة درجة. اليوم اللي كل إجاباته بتتشال بيتشال بالكامل (مفيش صف فاضي). */
    fun put(day: Int, id: String, v: Int): MuhasabaLog {
        if (!MuhasabaScale.valid(v)) return this
        val cur = LinkedHashMap(days[day] ?: emptyMap())
        cur[id] = v
        val out = LinkedHashMap(days)
        out[day] = cur
        return MuhasabaLog(out)
    }

    /** شيل إجابة واحدة (لمسة تانية على نفس الدرجة). */
    fun erase(day: Int, id: String): MuhasabaLog {
        val cur = days[day] ?: return this
        if (!cur.containsKey(id)) return this
        val next = LinkedHashMap(cur)
        next.remove(id)
        val out = LinkedHashMap(days)
        if (next.isEmpty()) out.remove(day) else out[day] = next
        return MuhasabaLog(out)
    }

    /** تصفير اليوم بالكامل — بعد صفحة المراجعة، مش بدلًا منها. */
    fun clear(day: Int): MuhasabaLog {
        if (!days.containsKey(day)) return this
        val out = LinkedHashMap(days)
        out.remove(day)
        return MuhasabaLog(out)
    }

    /** درجة اليوم (٠–١٠٠)، أو -1 لو مفيش إجابة واحدة. */
    fun score(day: Int): Int = MuhasabaScale.percent(answers(day).values)

    fun answered(day: Int): Int = answers(day).size

    /** هل خطة اليوم اتسألت كلها؟ */
    fun complete(day: Int): Boolean {
        val plan = MuhasabaBank.plan(day)
        return plan.isNotEmpty() && plan.all { has(day, it.id) }
    }

    /**
     * سلسلة الأيام: عدد الأيام المتتالية اللي خطتها كاملة، منتهية بالنهارده لو النهارده كامل،
     * أو بأمس لو النهارده لسه ما اكتملش (اليوم لسه مخلصش، فمش بنقطعه).
     */
    fun streak(today: Int): Int {
        var d = if (complete(today)) today else today - 1
        var n = 0
        while (complete(d)) { n++; d-- }
        return n
    }

    /** أطول سلسلة في السجل كله. */
    fun bestStreak(): Int {
        if (days.isEmpty()) return 0
        val complete = days.keys.filter { complete(it) }.sorted()
        if (complete.isEmpty()) return 0
        var best = 1; var run = 1
        for (i in 1 until complete.size) {
            run = if (complete[i] == complete[i - 1] + 1) run + 1 else 1
            if (run > best) best = run
        }
        return best
    }

    /** متوسط الأسبوع (٧ أيام تنتهي بالنهارده) على الأيام اللي فيها إجابات. -1 = مفيش. */
    fun weekAverage(today: Int): Int {
        val vals = ArrayList<Int>()
        for (i in 6 downTo 0) {
            val s = score(today - i)
            if (s >= 0) vals.add(s)
        }
        if (vals.isEmpty()) return -1
        return Math.round(vals.sum().toDouble() / vals.size).toInt()
    }

    /** عدد أيام الأسبوع اللي فيها إجابات، من ٧. */
    fun weekDays(today: Int): Int = (0..6).count { score(today - it) >= 0 }

    /** سلسلة الأيام للرسم: [days] يومًا تنتهي بالنهارده، و-1 لليوم الفاضي. */
    fun trend(today: Int, days: Int = 14): List<Int> = (days - 1 downTo 0).map { score(today - it) }

    /** اللي فات النهارده: أسئلة خطة اليوم اللي درجتها أقل من الكمال، أو ما اتسألتش. */
    fun missed(day: Int): List<MuhasabaQuestion> =
        MuhasabaBank.plan(day).filter { value(day, it.id) < MuhasabaScale.TOP }

    val recordedDays: Int get() = days.size

    /** دمج اتحاد: إجابات اليوم بتتجمع، والمتعارض بياخد الأعلى — ما بيمسحش إجابة، وتكراره بنفس النتيجة. */
    fun mergedWith(other: MuhasabaLog): MuhasabaLog {
        if (other.days.isEmpty()) return this
        val out = LinkedHashMap<Int, Map<String, Int>>()
        for ((d, m) in days) out[d] = LinkedHashMap(m)
        for ((d, m) in other.days) {
            val cur = LinkedHashMap(out[d] ?: emptyMap())
            for ((k, v) in m) {
                val had = cur[k] ?: -1
                if (v > had) cur[k] = v
            }
            if (cur.isNotEmpty()) out[d] = cur
        }
        return MuhasabaLog(out)
    }
}

/**
 * ترميز نصّي: `v1;19723=wird:3,salah:2;19724=sidq:1` — مرتب باليوم وبمعرّف السؤال،
 * فالناتج واحد دايمًا لنفس السجل. ده اللي بيتخزن مشفّرًا، وهو نفسه اللي بيتصدّر ويتستورد.
 */
object MuhasabaCodec {
    const val VERSION = 1

    fun encode(log: MuhasabaLog): String {
        val body = log.days.toSortedMap().entries.joinToString(";") { (day, m) ->
            day.toString() + "=" + m.toSortedMap().entries.joinToString(",") { (k, v) -> "$k:$v" }
        }
        return "v$VERSION;" + body
    }

    /** null = النص مش من عندنا أو بايظ (مش سجل فاضي، عشان الفاضي يبان). */
    fun decode(text: String?): MuhasabaLog? {
        if (text.isNullOrBlank()) return null
        val head = text.substringBefore(';', "")
        if (head != "v$VERSION") return null
        val body = text.substringAfter(';', "")
        val out = LinkedHashMap<Int, Map<String, Int>>()
        if (body.isEmpty()) return MuhasabaLog()
        for (part in body.split(';')) {
            val eq = part.indexOf('=')
            if (eq <= 0 || eq == part.length - 1) return null
            val day = part.substring(0, eq).toIntOrNull() ?: return null
            val answers = LinkedHashMap<String, Int>()
            for (pair in part.substring(eq + 1).split(',')) {
                val c = pair.indexOf(':')
                if (c <= 0 || c == pair.length - 1) return null
                val id = pair.substring(0, c)
                val v = pair.substring(c + 1).toIntOrNull() ?: return null
                if (!MuhasabaScale.valid(v)) return null
                if (id.isEmpty() || id.any { !(it.isLetterOrDigit() || it == '_') }) return null
                answers[id] = v
            }
            if (answers.isNotEmpty()) out[day] = answers
        }
        return MuhasabaLog(out)
    }
}

/**
 * الربط بخزنة الأعمال.
 *
 * القاعدة: **خزنة الأعمال ما بتخسرش حاجة.** اللي بيتكتب فيها بـOR بس (بتتزوّد)، والقراءة منها بتعبّي
 * الأسئلة اللي ليها عمل هناك. لو خزنة الأعمال فاضية أو مش موجودة، المحاسبة بتسجّل لوحدها وخلاص.
 */
object MuhasabaDeeds {

    /** أسئلة المحاسبة اللي ليها عمل في خزنة الأعمال، بمعرّف العمل. */
    /**
     * 2026-12-13 (G8): كان `filter { it.deed != null }` وبعده `it.deed!!`. الفلتر مش بيثبت حاجة
     * للكومبايلر، فـ`!!` كان ممكن يرمي لو القايمة اتغيّرت بين السطرين — والأسوأ إنه بيقول للقارئ
     * «مستحيل يكون null» وهو مش متأكد. `mapNotNull` بيعمل التصفية والتأكيد في خطوة واحدة.
     */
    val LINKED: Map<String, Deed> =
        MuhasabaBank.CORE.mapNotNull { q -> q.deed?.let { q.id to it } }.toMap()

    /** تعبئة أولية من خزنة الأعمال: العمل المسجَّل النهارده = «أتممت». مش بتكتب فوق إجابة المستخدم. */
    fun prefill(deeds: DeedLog, day: Int): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        for ((id, deed) in LINKED) if (deeds.has(day, deed)) out[id] = MuhasabaScale.TOP
        return out
    }

    /**
     * اللي المحاسبة بتضيفه لخزنة الأعمال: كل يوم اتسأل فيه سؤال مربوط ودرجته «غالبًا» أو أكتر
     * بيتسجّل عمله. الدرجة الأقل ما بتشيلش عملًا مسجَّلًا — الزيادة بس.
     */
    fun toDeeds(log: MuhasabaLog, deeds: DeedLog): DeedLog {
        var out = deeds
        for ((day, answers) in log.days) {
            for ((id, deed) in LINKED) {
                val v = answers[id] ?: continue
                if (v >= 2) out = out.set(day, deed, true)
            }
        }
        return out
    }

    /** هل فيه أي حاجة هتتكتب في خزنة الأعمال؟ الشاشة بتقولها قبل ما تكتب. */
    fun wouldChange(log: MuhasabaLog, deeds: DeedLog): Boolean = toDeeds(log, deeds).days != deeds.days
}

/**
 * العرض الموحّد لليوم: إجابة المستخدم، وإلا اللي خزنة الأعمال مسجّلاه.
 *
 * الفصل مقصود: [MuhasabaLog] هو اللي بيتخزن، و[effective] هي اللي الشاشة بترسمها — فالسجل ما بيتلوّثش
 * بإجابات جاية من مكان تاني، وفي نفس الوقت اليوم ما بيبانش ناقصًا وعملُه مسجَّل في خزنة الأعمال.
 */
object MuhasabaView {

    /** معرّف السؤال → الدرجة المعروضة. سؤال مش متسأل ومش مسجَّل مش بيرجع أصلًا. */
    fun effective(log: MuhasabaLog, deeds: DeedLog, day: Int): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        out.putAll(MuhasabaDeeds.prefill(deeds, day))
        for ((k, v) in log.answers(day)) out[k] = v
        return out
    }

    /** درجة اليوم كما تظهر على الشاشة (٠–١٠٠)، أو -1 لو مفيش حاجة. */
    fun score(log: MuhasabaLog, deeds: DeedLog, day: Int): Int =
        MuhasabaScale.percent(effective(log, deeds, day).values)

    /** اللي فات: أسئلة خطة اليوم اللي درجتها المعروضة أقل من الكمال. */
    fun missed(log: MuhasabaLog, deeds: DeedLog, day: Int): List<MuhasabaQuestion> {
        val eff = effective(log, deeds, day)
        return MuhasabaBank.plan(day).filter { (eff[it.id] ?: -1) < MuhasabaScale.TOP }
    }

    /** هل خطة اليوم اكتملت بالدرجات المعروضة؟ (التذكير بيسأل السؤال ده). */
    fun complete(log: MuhasabaLog, deeds: DeedLog, day: Int): Boolean {
        val eff = effective(log, deeds, day)
        val plan = MuhasabaBank.plan(day)
        return plan.isNotEmpty() && plan.all { (eff[it.id] ?: -1) >= 0 }
    }

    /** متوسط الأسبوع بالدرجات المعروضة. -1 = مفيش يوم فيه حاجة. */
    fun weekAverage(log: MuhasabaLog, deeds: DeedLog, today: Int): Int {
        val vals = ArrayList<Int>()
        for (i in 6 downTo 0) {
            val s = score(log, deeds, today - i)
            if (s >= 0) vals.add(s)
        }
        if (vals.isEmpty()) return -1
        return Math.round(vals.sum().toDouble() / vals.size).toInt()
    }

    /** عدد أيام الأسبوع اللي فيها حاجة، من ٧. */
    fun weekDays(log: MuhasabaLog, deeds: DeedLog, today: Int): Int =
        (0..6).count { score(log, deeds, today - it) >= 0 }

    /** سلسلة الرسم: [days] يومًا تنتهي بالنهارده، و-1 لليوم الفاضي. */
    fun trend(log: MuhasabaLog, deeds: DeedLog, today: Int, days: Int = 14): List<Int> =
        (days - 1 downTo 0).map { score(log, deeds, today - it) }

    /** سلسلة الأيام المتتالية اللي اكتملت خطتها (بالدرجات المعروضة). */
    fun streak(log: MuhasabaLog, deeds: DeedLog, today: Int): Int {
        var d = if (complete(log, deeds, today)) today else today - 1
        var n = 0
        while (complete(log, deeds, d)) { n++; d-- }
        return n
    }
}
