/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.nio.charset.Charset

/**
 * شاشات محتواها **بيانات المستخدم نفسه** — مفيش كتاب وراها.
 *
 * القاعدة اللي بتحكم كل الملف ده:
 *  - شرط الظهور = الشاشة مسجّلة في السجل (المعرّف له سطر في [UserDataSpecs.ALL]).
 *  - شرط العرض  = المخزن بيتقرا. **مش** «فيه محتوى».
 *  - قائمة فاضية حالة صحيحة: الشاشة بتقول «مفيش عناصر بعد» وبتفضل شغالة. مفيش `SnapReader.FALLBACK`
 *    هنا، ومفيش سبينر. متابعة صلاة مفيش فيها حاجة النهاردة = متابعة شغالة، مش شاشة فاضية.
 *
 * التخزين: `CryptoStore` (AES-GCM بمفتاح الكيستور) تحت عائلة مفاتيح `ud:` — معلنة في
 * `BackupSchema.KEY_FAMILIES` وقسمها `userdata`، فالبوابة G82 بتشوفها والنسخة الاحتياطية بتحملها.
 *
 * الترميز سطر لكل صف، حقول مفصولة بـ`\t`، ومفيش JSON: أسهل في التصدير والاستعادة وأقل عرضة للكسر.
 */
enum class UDKind { RECORDS, CALC, TOGGLES, CARD }

/** سطر في [UserDataSpecs.ALL]: المعرّف اللي الشاشة بتتسجّل بيه، عنوانها، وقالبها. */
data class UDSpec(
    val id: String,
    val title: String,
    val kind: UDKind,
    /** وحدات/تسميات الحقول للقوالب اللي بتاخد مدخلات (حاسبة) أو مفاتيح (إعدادات). */
    val fields: List<String> = emptyList(),
    /** معادلة معلنة نصًّا. فاضية = الشاشة بتاخد المدخلات وبتقول إن المعادلة محتاجة مصدر شرعي. */
    val rule: String = "",
)

/** صف واحد في سجل: عنوان · نص · يوم (ميلادي، 0 = مش محدد). */
data class UDRow(val title: String, val text: String, val day: Long) {
    fun encode(): String = esc(title) + "\t" + esc(text) + "\t" + day
    companion object {
        fun esc(s: String): String = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
        fun decode(line: String): UDRow? {
            val q = line.split('\t')
            if (q.size < 3) return null
            return UDRow(q[0], q[1], q[2].toLongOrNull() ?: 0L)
        }
    }
}

object UserData {
    const val PREFIX = "ud:"

    fun key(id: String): String = PREFIX + id

    /** قراءة خام. غياب المفتاح = نص فاضي، مش خطأ: ده أول تشغيل. */
    fun raw(id: String): String = Guard.safe("ud:$id", "") {
        val b = CryptoStore.read(key(id)) ?: return@safe ""
        String(b, Charset.forName("UTF-8"))
    }

    fun put(id: String, body: String): Boolean {
        // 2026-12-11 (G22): الكتابة بتتفوّض لخيط `crypto-writer` اللي جوه CryptoStore (`writeWait`) — مش
        // بنفتح executor رابع: التلاتة اللي موجودة (LibTabs · CryptoStore · Store) كفاية، وواحد مشترك هنا
        // معناه ترتيب غير مضمون بين كتابتين على نفس الاسم.
        // `writeWait` **بتستنى** النتيجة عن قصد: `add`/`removeAt`/`setFlag`/`setInput` كلهم بيقروا ثم يكتبوا،
        // فلو الكتابة بقت fire-and-forget كان آخر نداءين هيقروا نفس القيمة القديمة ويضيّعوا الأولى.
        // 2026-12-13 (أخطر عيب في الشجرة): القيمة اللي `Guard.safe` بترجّعها كانت **بتترمي**، ونوع الدالة
        // `Unit` — يعني صفر مكان في التطبيق يقدر يعرف إن الحفظ فشل. بقت ترجّع النتيجة: `true` = البايتات
        // على القرص، `false` = مش محفوظة (والشاشة مسؤولة تقول للمستخدم، مش تعرض العنصر كأنه اتحفظ).
        return Guard.safe("ud-write:$id", false) { CryptoStore.writeWait(key(id), body.toByteArray(Charset.forName("UTF-8"))) }
    }

    /** صفوف السجل. قائمة فاضية = سجل فاضي، مش عطل. */
    fun rows(id: String): List<UDRow> = decodeRows(raw(id))

    fun decodeRows(body: String): List<UDRow> =
        body.split('\n').filter { it.isNotBlank() }.mapNotNull { UDRow.decode(it) }

    fun encodeRows(rows: List<UDRow>): String = rows.joinToString("\n") { it.encode() }

    /** إضافة صف. `false` = الصف مش محفوظ — والمنادي مسؤول يقول للمستخدم. */
    fun add(id: String, row: UDRow): Boolean = put(id, encodeRows(rows(id) + row))

    /** شيل صف. `true` = المخزن زي ما هو مطلوب (اتشال فعلًا، أو المؤشر بره النطاق فمافيش حاجة تتشال). */
    fun removeAt(id: String, index: Int): Boolean {
        val r = rows(id).toMutableList()
        if (index !in r.indices) return true
        r.removeAt(index)
        return put(id, encodeRows(r))
    }

    /**
     * 2026-12-21 (طلب محمد): تحرير صف في مكانه — «تحرير» في ملاحظاتي.
     * `false` = المؤشر بره النطاق (مفيش صف يتحرّر) أو الكتابة فشلت. مش بنبلع الفشل.
     */
    fun replaceAt(id: String, index: Int, row: UDRow): Boolean {
        val r = rows(id).toMutableList()
        if (index !in r.indices) return false
        r[index] = row
        return put(id, encodeRows(r))
    }

    /** مفاتيح تشغيل/إيقاف: `k=1` أو `k=0`. الغياب = false (القيمة الافتراضية معلنة في السطر نفسه). */
    fun flags(id: String): Map<String, Boolean> = decodeFlags(raw(id))

    fun decodeFlags(body: String): Map<String, Boolean> =
        body.split('\n').filter { it.contains('=') }.mapNotNull { l ->
            val k = l.substringBefore('=').trim()
            if (k.isEmpty()) null else k to (l.substringAfter('=').trim() == "1")
        }.toMap()

    fun encodeFlags(m: Map<String, Boolean>): String = m.entries.joinToString("\n") { "${it.key}=${if (it.value) 1 else 0}" }

    fun setFlag(id: String, k: String, v: Boolean): Boolean = put(id, encodeFlags(flags(id) + (k to v)))

    /** الحاسبة: المدخلات اللي المستخدم كتبها. الناتج محسوب في الشاشة من [UDSpec.rule]، ومش بيتخزن. */
    fun inputs(id: String): Map<String, Long> = raw(id).split('\n').filter { it.contains('=') }.mapNotNull { l ->
        val k = l.substringBefore('=').trim()
        val v = l.substringAfter('=').trim().toLongOrNull()
        if (k.isEmpty() || v == null) null else k to v
    }.toMap()

    fun setInput(id: String, k: String, v: Long): Boolean =
        put(id, (inputs(id) + (k to v)).entries.joinToString("\n") { "${it.key}=${it.value}" })
}

/**
 * الـ٦٤ شاشة اللي محتواها بيانات المستخدم. مفيش معرّف مخترع: كل واحد منهم موجود في `GEN_ENTRIES`
 * في الأصل (واختبار `UserDataTest` بيتأكد من ده)، ومفيش سطر هنا لشاشة ليها مصدر كتاب.
 */
object UserDataSpecs {
    val ALL: List<UDSpec> = listOf(
        UDSpec("adhkarRem", "تذكير الأذكار", UDKind.TOGGLES, listOf("تشغيل")),
        UDSpec("b10dnd", "الكتم التلقائي وقت الصلاة", UDKind.TOGGLES, listOf("تشغيل")),
        UDSpec("b12Elder", "النطق لوضع كبار السن", UDKind.TOGGLES, listOf("تشغيل")),
        UDSpec("b12Quiet", "إشعارات لطيفة", UDKind.TOGGLES, listOf("تشغيل")),
        UDSpec("focus", "وضع التركيز", UDKind.TOGGLES, listOf("تشغيل")),
        UDSpec("protectionLimits", "الحماية والإصلاح: الحدود الحقيقية", UDKind.TOGGLES, listOf("تشغيل")),
        UDSpec("saver", "توفير البطارية", UDKind.TOGGLES, listOf("تشغيل")),
        UDSpec("silat", "صلة الرحم وتذكير الجمعة", UDKind.TOGGLES, listOf("تشغيل")),
        UDSpec("silence", "وضع الصمت الكامل", UDKind.TOGGLES, listOf("تشغيل")),
        UDSpec("b2QuoteCard", "بطاقات الاقتباس", UDKind.CARD, listOf("النص")),
        UDSpec("b8Quote", "اقتباس اليوم", UDKind.CARD, listOf("النص")),
        UDSpec("b20Mawarith", "حاسبة المواريث", UDKind.CALC, listOf("المدخل")),
        UDSpec("b7Calc", "حاسبة الخمس والنصاب والكفارات", UDKind.CALC, listOf("المدخل")),
        UDSpec("b8MirathTree", "شجرة المواريث المصوّرة", UDKind.CALC, listOf("المدخل")),
        UDSpec("budget", "الميزانية والزكاة", UDKind.CALC, listOf("المدخل"),
            rule = "الباقي = الدخل − المصروف · النسبة = الباقي ÷ الدخل × ١٠٠ · الدخل صفر ⇒ النسبة صفر"),
        UDSpec("budgetPlan", "الادخار وصندوق الطوارئ", UDKind.CALC, listOf("المدخل"),
            rule = "النسبة = المُدّخر ÷ الهدف × ١٠٠ · الهدف صفر ⇒ «مش محدد»"),
        UDSpec("hijriage", "عمرك بالهجري", UDKind.CALC, listOf("المدخل")),
        UDSpec("qada", "حاسبة قضاء الصيام", UDKind.CALC, listOf("المدخل"),
            rule = "الباقي = الأيام الفائتة − الأيام المقضية · بيتصفّر عند السالب"),
        UDSpec("ahMarks", "آياتي المظلَّلة", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("b10vnote", "ملاحظات على الآيات", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("b20Countdown", "المناسبات الهجرية", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("b20Ibadah", "سجل العبادات", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("b20Meds", "تذكير الدواء", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("b20Sadaqa", "بطاقة صدقة جارية", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("b20Shop", "قائمة المشتريات", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("b3Cert", "بطاقة شكر", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("b3Dead", "سجل الأموات", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("b3Prio", "أولويات اليوم", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("b3Shared", "الجهاز المشترك", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("b3Teacher", "سجل الطالب", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("cards", "بطاقات للمشاركة", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("contacts", "دفتر الأرقام والأسماء", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("dates", "دفتر المناسبات", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("debts", "الديون والسلف", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("duanames", "الدعاء لمتوفّى بالاسم", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("expenses", "دفتر المصاريف", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("fontarch", "أرشيف الخطوط", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("goals", "أهدافي ومراحلها", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("hcards", "بطاقات الحفظ الجاهزة", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("health", "متتبع صحتي", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("highs", "مظلَّلاتي", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("ideas", "صندوق الأفكار", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("imgindex144", "فهرس الصور الداخلية", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("iweek", "أسبوعك الإيماني", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("journal", "دفتري الخاص", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("lifeChart", "لوحة الحياة الإيمانية", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("marks", "مظلَّلاتي", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("meds", "تذكير الدواء", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("myGloss", "قاموسي الشخصي", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("niyyat", "دفتر نيّات الختمات", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("noteTags", "ملاحظاتي بالوسوم", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("notes", "ملاحظاتي وقوائمي", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("plans", "قوالب الخطط", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("program", "برنامجك اليومي", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        // 2026-12-21 (قرار الوكيل): المخطط الدراسي — جدول حصص محلي، أوفلاين، بلا أي صلاحية.
        UDSpec("studyPlan", "المخطط الدراسي", UDKind.RECORDS, listOf("اليوم", "المادة", "الوقت")),
        UDSpec("qr", "الباركود و QR", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("sadaqa", "أرشيف الصدقة الجارية", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("salahLog", "سجلي وإنجازاتي", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("sharecodes", "مجتمع التجارب — تبادل برموز بلا خادم", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("spiritDash", "لوحتي الروحية", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("tadabburLog", "مفكرة التدبّر", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("timetrack", "ساعة المشاريع", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
        UDSpec("tracker", "متابعة صلوات اليوم", UDKind.RECORDS, listOf("العنوان", "النص", "التاريخ")),
    )

    val BY_ID: Map<String, UDSpec> = ALL.associateBy { it.id }

    /**
     * بروب الشاشة: **عدد البيانات اللي الشاشة بترسمها**، ويفرّق التلات حالات بالنص:
     * فيه بيانات ⇒ عدد · مفيش ⇒ «مفيش بيانات محفوظة بعد» · فشل قراءة ⇒ «تعذّر قراءة المخزن: <السبب>».
     * 2026-12-14: كان `{ s.title }` — عنوان البلاطة. ٦٢ شاشة كانت بوابتها بتعدّي على ترويسة
     * بترسمها الشاشة أصلًا، من غير ما تقيس أي بيانات. و`0` مكانش صالح: الصفر بيعدّي زي العدد.
     */
    fun probe(s: UDSpec): String {
        val body: String = try {
            val b = CryptoStore.read(UserData.key(s.id))
            if (b == null) "" else String(b, Charset.forName("UTF-8"))
        } catch (e: Exception) {
            return "تعذّر قراءة المخزن: " + (e.message ?: e.javaClass.simpleName)
        }
        val n = when (s.kind) {
            UDKind.RECORDS -> UserData.decodeRows(body).size
            UDKind.CALC -> body.split('\n').count { it.contains('=') }
            UDKind.TOGGLES -> UserData.decodeFlags(body).size
            // 2026-12-20: البطاقة بقت بتعرض اقتباس اليوم لما المخزن فاضي (CardScreen)، فالبروب
            // بيقيس اللي بيتعرض فعلًا — طول المخزن لو فيه، وإلا طول الاقتباس المشحون.
            UDKind.CARD -> if (body.isNotBlank()) body.length else (dailyCard()?.text?.length ?: 0)
        }
        return if (n == 0) "مفيش بيانات محفوظة بعد" else ar(n) + " عنصرًا محفوظًا"
    }

    fun defs(): List<ScreenDef> = ALL.map { s ->
        ScreenDef(s.id, s.title, { probe(s) }) { ZadGlassPage { if (!WaveOne.render(s.id)) UserDataScreen(s) } }
    }
}
