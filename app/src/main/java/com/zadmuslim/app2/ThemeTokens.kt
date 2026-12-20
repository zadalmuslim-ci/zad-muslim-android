/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.graphics.Color

/**
 * نظام التصميم — **سبعة توكنز، ومصدر واحد**.
 *
 * المشكلة اللي الملف ده بيحلها: كل سمة من سمات التطبيق كانت «تصميم منفصل». صفّها فيه ٨ ألوان مكتوبة
 * بالإيد، وفوقيهم كل مستهلك بيعيد اشتقاق الحبر والتباين بنفسه بحد مختلف:
 * ‏[Theme22Material] بياخد الخام، و[SkinC] بيشتق الذهبي بحد **٣٫٠**، و[V2.Palette.withTheme] بحد **٤٫٥**،
 * و[ZadIdentity] بحد تالت. يعني تعديل واحد (زي «الذهبي في الوضع الفاتح مش مقروء») كان لازم يتعمل
 * ٧ مرات في الصفوف + ٤ مرات في المستهلكين، وكل مرة بنتيجة مختلفة — وده اللي خلّى الذهبي يفضل
 * غير مقروء على أرضية فاتحة رغم إن فيه مكان تاني في التطبيق بيحسبه صح.
 *
 * من هنا: **السبعة توكنز هي العقد الوحيد**، والاشتقاق كله في المكان ده:
 *
 * | # | التوكن | إيه هو | مصدره |
 * |---|--------|--------|-------|
 * | ١ | `bg` | الخلفية (أرضية مسطحة + نقطتي تدرّجها) | صف السمة |
 * | ٢ | `surface` | السطح/الكارت | صف السمة |
 * | ٣ | `line` | الحد | **مشتق**: الحبر على الأرضية بنسبة [DesignTokens.DIVIDER_ALPHA] |
 * | ٤ | `text` | الحبر | صف السمة |
 * | ٥ | `muted` | الحبر الثانوي | **مشتق**: الحبر نفسه لو عدّى ٣:١ (الوسم القديم محفوظ، شوف [Roles7.muted]) |
 * | ٦ | `accent` | اللكنة | صف السمة |
 * | ٧ | `accentSoft` | اللكنة الفاتحة | صف السمة (`accent` الخفيف لو معلن، وإلا `blob`) |
 *
 * وزيادة عليهم توكن الذهبي بدرجتين ([GOLD_DARK] و[GOLD_LIGHT])، لأنه اللون الوحيد اللي **لازم**
 * يتغيّر بين الوضعين: ذهبي واحد على أرضية غامقة وأرضية فاتحة مستحيل يعدّي ٤٫٥:١ في الاتنين.
 *
 * **الملف ده مبيدّيش ولا قيمة لون واحدة**: الألوان كلها في صفوف السمات (اختيارات صاحب التطبيق)،
 * واللي هنا هو *كيف* بتتحوّل لأدوار مرسومة.
 */
object ThemeTokens {

    // ============================== ١. توكن الخلفية ==============================

    /**
     * توكن الخلفية: أرضية مسطحة ([flat]) + نقطتي التدرّج ([top] و[bottom]).
     *
     * ليه تلات قيم والتوكن واحد: ٢٢ سمة من الـ٣٧ بتتدرّج من أرضيتها لسطحها (`top == flat`)، و١٥ سمة
     * بتتدرّج حوالين أرضية واحدة (`top` أفتح و`bottom` أغمق). الاتنين «خلفية»، ومحاولة توحيدهم في
     * قيمة واحدة كانت هتغيّر شكل ١٥ سمة من غير ما حد يطلب — فالتوكن بيشيل التدرّج، والمستهلك بيقرا
     * الدور مش القيمة.
     */
    class Bg(val flat: String, val top: String = flat, val bottom: String = flat)

    // ============================== ٢. الأدوار السبعة ==============================

    /**
     * التوكنز السبعة لسمة واحدة، جاهزة للرسم. أي مستهلك (Material · v2 · SkinC · شاشة السمات)
     * بيقرا من هنا بس، فمفيش حد بيعيد الاشتقاق بحسابه.
     */
    class Roles7(
        val name: String,
        val dark: Boolean,
        val bg: Bg,
        val surface: String,
        val line: String,
        val text: String,
        /** الحبر الثانوي — حبر ثانوي فعلًا: أفتح من الأساسي، ومظبوط على ٤٫٥:١. */
        val muted: String,
        val accent: String,
        val accentSoft: String,
    ) {
        /** التوكنز السبعة بترتيب الجدول — البوابة والتست بيقيسوا عليها. */
        fun all(): List<Pair<String, String>> = listOf(
            "bg" to bg.flat,
            "surface" to surface,
            "line" to line,
            "text" to text,
            "muted" to muted,
            "accent" to accent,
            "accentSoft" to accentSoft,
        )

        /** اللكنة كنص صغير: ٤٫٥:١ على الأرضية. [accent] نفسه مضمون ٣٫٠ بس لأنه بيترسم كتلة ورقم كبير. */
        val accentInk: String get() = inkOf(accent, bg.flat, FLOOR_TEXT)

        /** الذهبي لهذه السمة: درجة الوضع الغامق أو الأغمق للفاتح، مقيسة على أرضية السمة. */
        val gold: String get() = goldOf(bg.flat, dark)
    }

    /** حد النص الصغير (WCAG AA). نفس رقم [V2.Rules.CONTRAST_INK] و[DesignTokens.CONTRAST_TEXT_SMALL_MIN]. */
    const val FLOOR_TEXT = 4.5

    /** حد الكتلة/الأيقونة/الرقم الكبير (WCAG AA large). */
    const val FLOOR_LARGE = 3.0

    // ============================== ٣. الذهبي — توكن بدرجتين ==============================

    /**
     * ذهبي الوضع الغامق. من لغة التصميم اللي صاحب التطبيق وافق عليها (`warm-executive`):
     * ‏`#b48e50` مكتوب فيها إنه **للوضع الغامق** حرفيًا.
     */
    const val GOLD_DARK = "#B48E50"

    /**
     * ذهبي الوضع الفاتح: أغمق درجة من نفس العائلة. ‏#B48E50 على ورق #FFFFFF بيطلع **٢٫٦٦:١** —
     * يعني تسمية ذهبية ١٢sp بتختفي. الدرجة دي (#8A6A1F) بتطلع ٥٫٤:١ على نفس الورق.
     * القاعدة اللي بيحرسها [goldOf]: **مفيش ذهبي تحت ٤٫٥:١ على أرضية السمة** في أي وضع.
     */
    const val GOLD_LIGHT = "#8A6A1F"

    /**
     * الذهبي المناسب لأرضية ووضع. بيبدأ من درجة الوضع ([GOLD_DARK] أو [GOLD_LIGHT])، ولو لسه
     * ما عدّاش ٤٫٥:١ على الأرضية بيقرّبها منها ([Themes22.inkOn]) — فأرضية غامقة جدًا أو فاتحة جدًا
     * بتاخد درجة مقروءة بدل ما تفشل بصمت.
     */
    fun goldOf(ground: String, dark: Boolean): String =
        Themes22.inkOn(if (dark) GOLD_DARK else GOLD_LIGHT, ground, FLOOR_TEXT)

    // ============================== ٤. الاشتقاق ==============================

    /** لون مقروء على أرضية: اللون زي ما هو لو عدّى [floor]، وإلا أقرب درجة منه بتعدّي. */
    fun inkOf(ink: String, ground: String, floor: Double): String = Themes22.inkOn(ink, ground, floor)

    /** الحد: الحبر على الأرضية بنسبة [DesignTokens.DIVIDER_ALPHA]. تعريف واحد للتطبيق كله. */
    fun lineOf(text: String, ground: String): String = CardGround.blend(text, DesignTokens.DIVIDER_ALPHA, ground)

    /**
     * نسبة تفتيح الحبر الثانوي: الحبر بيتقرّب من الأرضية بالنسبة دي، وبعدها بيتظبط على ٤٫٥:١.
     *
     * ٢٠٢٦-١٢-٢٠ (قرار الوكيل، مش قرار صاحب التطبيق): قبل كده `mutedOf` كان بيرجّع الحبر الأساسي زي ما هو
     * (`inkOf(text, ground, 3.0)`)، لأن حبر كل سمة بيعدّي ٣:١ أصلاً — يعني «الحبر الثانوي» في التطبيق
     * مكانش ثانوي خالص، كان نفس اللون. النسبة دي هي أكبر تفتيح بيسيب كل الـ٣٧ سمة ≥ ٤٫٥:١.
     */
    const val MUTED_MIX = 0.34f

    /** الحبر الثانوي: الحبر ممزوج بالأرضية بنسبة [MUTED_MIX]، ومظبوط على ٤٫٥:١ (حد النص الصغير). */
    fun mutedOf(text: String, ground: String): String =
        inkOf(CardGround.blend(text, MUTED_MIX, ground), ground, FLOOR_TEXT)

    // ============================== ٥. قيم مرجعية ==============================

    /**
     * مواد محايدة، مش ألوان سمة: الأبيض البصري (لمعة الزجاج، ورق المصحف، شاشة المسطرة) والأسود
     * (الظل، وحدود الأيقونات). كانت مكتوبة `Color.White` و`Color.Black` في ٨ ملفات — ٢٦ موضعًا.
     * القيمة زي ما هي؛ اللي اتوحّد هو المكان.
     */
    val SPECULAR = Color.White
    val SHADOW = Color.Black

    /** الأبيض المرجعي (مزج أسطح الاتجاهات). مش لون سمة، فمكانه هنا مش في صف. */
    const val WHITE = "#FFFFFF"

    /** تسمية بطاقة الآية المصدرة (صورة PNG، مش واجهة): ذهبي فوق إطار غامق، وحبر التفسير تحتها. */
    const val AYAH_CARD_CAPTION = "#F0DFA6"
    const val AYAH_CARD_TAFSIR = "#4A4A4A"

    /** أحمر تحذير الفحص الشامل (إعدادات). مش لون سمة — حالة خطر، فنفس الدرجة في كل سمة. */
    const val FULLTEST_RED = "#B3261E"

    /** الأدوار السبعة لأي سمة في الكتالوج. ده المدخل الوحيد اللي المستهلكين بيستخدموه. */
    fun roles(t: Themes22.Theme22): Roles7 = Roles7(
        name = t.name,
        dark = t.mode == "dark",
        bg = Bg(t.background, t.bgTop, t.bgBottom),
        surface = t.surface,
        line = t.line,
        text = t.text,
        muted = t.muted,
        accent = t.primary,
        accentSoft = t.accentSoft,
    )

    /** أسماء السمات اللي الكتالوج بيعرضها، بترتيب العرض. البوابة بتقيس إن عددهم ٣٧. */
    fun catalogue(): List<Themes22.Theme22> = Themes41.all()

    /** الأدوار السبعة لكل سمة معروضة — تقرير البوابة والتست. */
    fun catalogueRoles(): List<Roles7> = catalogue().map { roles(it) }
}

/**
 * الأرقام على الشاشة.
 *
 * القاعدة (من لغة التصميم اللي صاحب التطبيق وافق عليها، §٨): **أي رقم أكبر من ٢٤ بكسل بالأرقام
 * اللاتينية**، لأن الصفر العربي «٠» بيتقرى نقطة عند الأحجام الكبيرة — فعدّاد التسبيح على صفر
 * كان بيبان فاضي، وورد الختمة على «٠ صفحة» كان بيبان شغّال.
 *
 * الحساب في مكان واحد: الشاشة بتلف الرقم في [at] ومبتفكرش في المقاس، و[LATIN_ABOVE_SP] هو الرقم
 * الوحيد اللي بيتغيّر لو الحد اتغيّر.
 */
object Digits {

    /** الحد: فوقه لاتيني، وعنده وتحت عربي-هندي (٢٤ نفسها عربي — القاعدة «أكبر من ٢٤»). */
    const val LATIN_ABOVE_SP = 24f

    private const val AR = "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669"

    /** عربي-هندي ← لاتيني، لأي نص فيه أرقام خلط. */
    fun latin(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            val i = AR.indexOf(c)
            if (i >= 0) sb.append('0' + i) else sb.append(c)
        }
        return sb.toString()
    }

    /** لاتيني ← عربي-هندي (نفس [ar] اللي في QuranScreens، مكرّرة هنا عشان الملف يفضل بلا اعتماد على شاشة). */
    fun arabic(s: String): String = ar(s)

    /** الرقم بالمقاس اللي بيترسم بيه: فوق [LATIN_ABOVE_SP] لاتيني، وإلا عربي-هندي. */
    fun at(n: Int, sizeSp: Float): String = if (sizeSp > LATIN_ABOVE_SP) n.toString() else ar(n)

    /** نفس الحاجة لنص متنسّق أصلاً (وقت، تاريخ، «١٢ صفحة»). */
    fun at(s: String, sizeSp: Float): String = if (sizeSp > LATIN_ABOVE_SP) latin(s) else s

    /** زخرفة الرئيسية (HomeOrnate): كحلي/ذهبي/كريمي — اختيار صاحب التطبيق، القيم زي ما هي. */
    const val ORNATE_NAVY_TOP = 0xFF11274EL
    const val ORNATE_NAVY_MID = 0xFF243455L
    const val ORNATE_NAVY_BOT = 0xFF1A2539L
    const val ORNATE_CARD_NAVY = 0xFF0E2449L
    const val ORNATE_GOLD = 0xFFD4AF37L
    const val ORNATE_GOLD_LIGHT = 0xFFF1D08BL
    const val ORNATE_CREAM = 0xFFF2EDE3L

    /** حجاب داكن تحت الأيقونة في غلاف الكتاب. */
    const val COVER_SCRIM = 0xEE141416L
}
