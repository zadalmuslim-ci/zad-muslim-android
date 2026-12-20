/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp

/**
 * نظام التصميم v2 — طبقة الثيم الواحدة (Color · Type · Shape · Spacing · Glass).
 *
 * المصدر: DESIGN_V2.md. كل رقم في الملف ده مأخوذ من بند في المصدر، وكل بند له بوابتين:
 * `tools/design_v2_gate.py` بتقيسه على الشجرة، و`DesignV2Test` بيقيسه في تستات التطبيق.
 * الرقم اللي مالوش قياس مش موجود هنا.
 *
 * ليه ملف جديد بدل تعديل DesignTokens؟ ‏DesignTokens هو توكنز الاتجاهات أ/ب/ج اللي الشاشات قارية منها
 * بالأدوار. v2 هو *نظام* تاني مقصود: ألوانه وتدرّجاته وطبقات زجاجه ومسافاته شبكة ٨ مش شبكة ١١ درجة.
 * خلط الاتنين في كائن واحد كان هيخلّي «التوكن» يعني حاجتين، فبقوا ملفين، والشاشة اللي بتلبس v2 بتقرا من هنا بس.
 *
 * الألوان: القيم الستة عشر لكل لوحة هي *الحقيقة* الوحيدة، والتباين بيتحسب منها ([contrast]) مش بيتخمّن.
 * مقيس على bg0: ليل — حبر ١٦٫٨١:١ · حبر٢ ٩٫٦٤ · حبر٣ ٥٫٥٧ · ذهبي ٩٫٤٨ · نعناعي ١١٫٣٣؛
 * نهار — حبر ١٦٫٠٢ · حبر٢ ٨٫٩٣ · حبر٣ ٤٫٨٧ · ذهبي ٤٫٥١ · نعناعي ٥٫٧٢. الحد: ٤٫٥ للنص و٣ للتسميات.
 */
object V2 {

    /** موضع توقّف التدرّج: من bg1 عند ٠ لـ bg0 عند ٠٫٧، وبعدها bg0 لآخر الشاشة. */
    const val BG_STOP = 0.7f

    // ============================== ١. الألوان ==============================

    /**
     * لوحة v2. كل قيمة hex بتتخزّن كـLong عشان البوابة تقراها وتحسب منها التباين بنفس الحساب اللي هنا.
     * `gold` للتأكيد بس (ممنوع يكون نص أساسي)، و`gold2` للعنصر النشط، و`mint` للأيقونات والحالة الثانوية.
     */
    class Palette(
        val name: String,
        val dark: Boolean,
        val inkHex: Long, val ink2Hex: Long, val ink3Hex: Long,
        val bg0Hex: Long, val bg1Hex: Long, val bg2Hex: Long,
        val goldHex: Long, val gold2Hex: Long, val mintHex: Long,
        val cardHex: Long, val cardEdgeHex: Long,
        val paperHex: Long, val paperInkHex: Long, val goldInkHex: Long,
        val glassTintAlpha: Float = 0.055f,
        val glassRimAlpha: Float = 0.16f,
        /**
         * قوة الظل. المصدر §١ بيدي ‏rgba(0,0,0,.75) — ده صح على أرضية غامقة، لكن على الورق
         * الكريمي في النهار الظل نفسه بيبقى بقعة رمادية (شوف رندر ٠٦ قبل التعديل). فالنهار ٠٫١٦
         * والليل ٠٫٧٥، والفرق مسجّل هنا مش مخفي في الشاشة.
         */
        val shadowAlpha: Float = 0.75f,
        /** ارتفاع الظل: ١٢dp على الليل، ٦dp على النهار — نفس سبب [shadowAlpha]. */
        val shadowElevation: Int = 12,
    ) {
        val ink: Color get() = Color(inkHex)
        val ink2: Color get() = Color(ink2Hex)
        val ink3: Color get() = Color(ink3Hex)
        val bg0: Color get() = Color(bg0Hex)
        val bg1: Color get() = Color(bg1Hex)
        val bg2: Color get() = Color(bg2Hex)
        val gold: Color get() = Color(goldHex)
        val gold2: Color get() = Color(gold2Hex)
        val mint: Color get() = Color(mintHex)
        val card: Color get() = Color(cardHex)
        val cardEdge: Color get() = Color(cardEdgeHex)
        val paper: Color get() = Color(paperHex)
        val paperInk: Color get() = Color(paperInkHex)
        val goldInk: Color get() = Color(goldInkHex)

        /** خلفية الشاشة: bg1 عند ٠ ← bg0 عند [BG_STOP]. التعريف الوحيد في التطبيق. */
        fun backgroundStops(): List<Pair<Float, Color>> = listOf(0f to bg1, BG_STOP to bg0)

        /** صبغة الزجاج (أبيض ٥٫٥٪) وحرفه (أبيض ١٦٪) — من المصدر، مش من لون السمة. */
        fun glassTint(): Color = Color.White.copy(alpha = glassTintAlpha)
        fun glassRim(): Color = Color.White.copy(alpha = glassRimAlpha)

        /**
         * يمزج لونين: [f] = ٠ يرجّع [a] و١ يرجّع [b].
         * مستخدم في [fitInk] عشان نقرّب الحبر من الأبيض/الأسود لحد ما يعدّي حد التباين.
         */
        fun blend(a: Color, b: Color, f: Float): Color = Color(
            red = a.red + (b.red - a.red) * f,
            green = a.green + (b.green - a.green) * f,
            blue = a.blue + (b.blue - a.blue) * f,
        )

        /**
         * يرجّع [ink] زي ما هو لو عدّى [floor] على كل أرضيات [grounds]، وإلا بيقرّبه من الأبيض
         * (لو الحبر غامق) أو من الأسود (لو فاتح) بأول درجة بتعدّي — بخطوة ١٪.
         * الحساب هو نفسه [contrast] (WCAG 2.1) اللي البوابة والتستات بتستعمله.
         */
        fun fitInk(ink: Color, grounds: List<Color>, floor: Double): Color {
            if (grounds.isEmpty()) return ink
            if (grounds.minOf { contrast(ink, it) } >= floor) return ink
            val towardWhite = luminance(ink) < 0.5
            for (i in 1..100) {
                val f = i / 100f
                val mixed = if (towardWhite) blend(ink, Color.White, f) else blend(ink, Color.Black, f)
                if (grounds.minOf { contrast(mixed, it) } >= floor) return mixed
            }
            return if (towardWhite) Color.White else Color.Black
        }

        /**
         * نسخة بنفس اللوحة وبنفس قوة زجاج الشاشة الحالية ([DesignTokens.Glass]): سطح [GlassV2] لازم
         * ياخد عتامة الصبغة اللي الشاشات متظبطة عليها (٠٫١٦ لـ«raised»)، مش ٠٫٠٥٥ الافتراضية —
         * وإلا اللوح بقى أشفّ من اللي كان، والنص على سطح أخف. القيمتين من التوكن، مش أرقام في الشاشة.
         */
        fun withGlass(tintAlpha: Float, rimAlpha: Float): Palette = Palette(
            name = name, dark = dark,
            inkHex = inkHex, ink2Hex = ink2Hex, ink3Hex = ink3Hex,
            bg0Hex = bg0Hex, bg1Hex = bg1Hex, bg2Hex = bg2Hex,
            goldHex = goldHex, gold2Hex = gold2Hex, mintHex = mintHex,
            cardHex = cardHex, cardEdgeHex = cardEdgeHex,
            paperHex = paperHex, paperInkHex = paperInkHex, goldInkHex = goldInkHex,
            glassTintAlpha = tintAlpha, glassRimAlpha = rimAlpha,
            shadowAlpha = shadowAlpha, shadowElevation = shadowElevation,
        )

        /** نسخة بلوحة سمة قائمة: نفس أدوار v2 المقيسة، وبحركة هوية السمة (خلفيتها ولكنتها). */
        fun withTheme(t: Themes22.Theme22): Palette {
            val top = hex(t.bgTop)
            val bottom = hex(t.bgBottom)
            val accent = hex(t.accent)
            // اللكنة بتبقى الذهبي بتاع v2 بس لو عدّت ٤٫٥:١ على أغمق أرضية في السمة.
            val ground = if (luminance(bottom) < luminance(top)) bottom else top
            // 2026-12-20: وإلا، الذهبي من **التوكن** ([ThemeTokens.goldOf]) — درجة الوضع (غامق/فاتح) مقيسة
            // على أرضية السمة نفسها — مش من لوحة v2 الثابتة اللي كانت بتدي درجة الليل على ورق النهار.
            val gold = if (contrast(accent, ground) >= Rules.CONTRAST_INK) accent
            else Color(hex(ThemeTokens.goldOf(hexOf(ground), t.mode == "dark")))
            // أطقم الحبر كانت بتتاخت من نص الوضع (`t.mode`) — وسمة مكتوب عليها "light" وخلفيتها خضراء
            // غامقة كانت بتاخد حبر النهار الغامق على أرضية غامقة: مقيس بالبكسل على شاشة التشغيل التلقائي
            // ‏١٫٢٣:١ لعناوين المجموعات. القرار بقى بالقياس: نختار الطقم على سطوع الأرضية الفعلي،
            // وبعدها [fitInk] بيقرّب أي حبر لسه ما عدّاش الحد (٤٫٥:١ للنص، و٤٫٥ للتسميات).
            val grounds = listOf(top, bottom)
            val darkGround = luminance(ground) < 0.4
            val base = if (darkGround) NIGHT else DAY
            val inkFit = fitInk(base.ink, grounds, Rules.CONTRAST_INK)
            val ink2Fit = fitInk(base.ink2, grounds, Rules.CONTRAST_INK)
            val ink3Fit = fitInk(base.ink3, grounds, Rules.CONTRAST_LABEL)
            return Palette(
                name = t.name, dark = t.mode == "dark",
                inkHex = argb(inkFit), ink2Hex = argb(ink2Fit), ink3Hex = argb(ink3Fit),
                bg0Hex = argb(bottom), bg1Hex = argb(top), bg2Hex = argb(hex(t.surface)),
                goldHex = argb(gold),
                gold2Hex = gold2Hex, mintHex = mintHex,
                cardHex = cardHex, cardEdgeHex = cardEdgeHex,
                paperHex = paperHex, paperInkHex = paperInkHex, goldInkHex = goldInkHex,
                glassTintAlpha = glassTintAlpha, glassRimAlpha = glassRimAlpha,
            )
        }
    }

    /** ليل — القيم من DESIGN_V2.md §١ حرفيًا. */
    val NIGHT = Palette(
        name = "ليل", dark = true,
        inkHex = 0xFFEDF2EE, ink2Hex = 0xFFA9BDB4, ink3Hex = 0xFF7C8F87,
        bg0Hex = 0xFF07120F, bg1Hex = 0xFF0C1D18, bg2Hex = 0xFF12291F,
        goldHex = 0xFFD8B25E, gold2Hex = 0xFFF0D79A, mintHex = 0xFF7FD9B4,
        cardHex = 0xFF10231D, cardEdgeHex = 0x29FFFFFF,
        paperHex = 0xFF0E1F1A, paperInkHex = 0xFFEDF2EE, goldInkHex = 0xFF07120F,
    )

    /**
     * نهار — المصدر ما بيديش أرقام النهار، فأخدت من صورة المرجع (ui_v2_day) الدرجات: ورق كريمي #F7F2E5،
     * بطاقة #FDFBF4، حبر أخضر غامق #0B1A15. والذهبي اغمق من ذهبي الليل (#8A6A1F) لأنه على أرضية فاتحة:
     * ‏#D8B25E على #F7F2E5 بيطلع ١٫٩:١ (مش يتقري)، وده كان هيكون عيب تباين مش ذوق.
     * والذهبي النهاري #7A5B14 مش #8A6A1F: الأول بيطلع ٤٫٥١:١ على الورق (على الحد بالظبط وبيبان
     * زيتوني باهت في الرندر)، والتاني ٥٫٦٣:١ — فرق واضح في القراية على نفس اللون.
     */
    val DAY = Palette(
        name = "نهار", dark = false,
        inkHex = 0xFF0B1A15, ink2Hex = 0xFF31473F, ink3Hex = 0xFF5A6E66,
        bg0Hex = 0xFFF7F2E5, bg1Hex = 0xFFEFE9D9, bg2Hex = 0xFFE7E0CD,
        goldHex = 0xFF7A5B14, gold2Hex = 0xFF8A6A1F, mintHex = 0xFF1E6B54,
        cardHex = 0xFFFDFBF4, cardEdgeHex = 0x1A0B1A15,
        paperHex = 0xFFFAF6EA, paperInkHex = 0xFF141A18, goldInkHex = 0xFFFDFBF4,
        shadowAlpha = 0.12f, shadowElevation = 6,
    )

    val ALL: List<Palette> = listOf(NIGHT, DAY)

    fun byName(name: String): Palette = ALL.firstOrNull { it.name == name } ?: NIGHT

    /** لوحة v2 لأي سمة من سمات التطبيق: الوضع (ليل/نهار) يحدد الأدوار، والسمة تحدد الخلفية واللكنة. */
    fun forTheme(t: Themes22.Theme22): Palette = if (t.mode == "dark") NIGHT.withTheme(t) else DAY.withTheme(t)

    // ============================== ٢. الخطوط ==============================

    /** الدور العائلي: عناوين كوفي · واجهة سنس · مصحف وأذكار نسخ. ممنوع خلط دورين في نفس العنصر. */
    enum class Family { KUFI, SANS, NASKH }

    /**
     * الأدوار السبعة. الحجم والارتفاع والوزن من المصدر §٤:
     * ‏h1 ٢٦/١٫٢٥ · h2 ١٥ · أرقام كبيرة ٣٠/١ · نص ١٣/١٫٦ · تسمية ١٢ · سطر المصحف والأذكار ١٫٩٥.
     * الدورين [CAPTION] و[LABEL] هما الدرجتين الصغيرتين اللي المصدر بيسمح بيهم (١١ و١٢) — مفيش أصغر من ١١.
     */
    enum class Role(
        val size: Float, val lineHeight: Float, val weight: Int, val family: Family, val display: Boolean = false,
    ) {
        DISPLAY(30f, 1.00f, 500, Family.SANS, display = true),
        H1(26f, 1.25f, 700, Family.KUFI),
        H2(15f, 1.35f, 700, Family.KUFI),
        BODY(13f, 1.60f, 400, Family.SANS),
        LABEL(12f, 1.50f, 500, Family.SANS),
        CAPTION(11f, 1.45f, 400, Family.SANS),
        QURAN(18f, 1.95f, 400, Family.NASKH),
    }

    fun fontWeight(r: Role): FontWeight = FontWeight(r.weight)

    /**
     * ستايل النص من الدور. [lineHeightStyle] مش تفصيلة: بارتفاع سطر أقل من ارتفاع الخط الطبيعي
     * (‏٢٦/١٫٢٥ مثلًا)، صندوق النص بيبقى أقصر من الحروف، والحروف بتطلع فوقه. جوه سطح مقصوص
     * ([GlassV2] بيقص على الشكل) الطلوع ده بيتقص، فالعنوان بيتقطع من فوق — ده عيب بان في الرندر
     * قبل ما ينزل. الحل: توسيط السطر في صندوقه (Center) بلا تشذيب (None)، فالحرف بياخد مساحته.
     */
    fun textStyle(role: Role, color: Color, family: FontFamily? = null): TextStyle = TextStyle(
        color = color,
        fontSize = spx(role.size),
        lineHeight = spx(role.size * role.lineHeight),
        fontWeight = FontWeight(role.weight),
        fontFamily = family,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    /** ارتفاع السطر بالـsp من الحجم × النسبة — الشاشة بتاخده جاهز، مش بتحسبه. */
    fun lineHeightSp(r: Role): Float = r.size * r.lineHeight

    // ============================== ٣. المسافات — شبكة ٨ ==============================

    /** المصدر §٣: ٨ · ١٢ · ١٦ · ٢٤ · ٣٢. أي مسافة برّه الخمسة دول عيب مقيس. */
    object Space {
        const val S1 = 8
        const val S2 = 12
        const val S3 = 16
        const val S4 = 24
        const val S5 = 32
        val ALL = intArrayOf(S1, S2, S3, S4, S5)
        fun onGrid(dp: Int): Boolean = dp in ALL
        /** أقرب درجة على الشبكة — للتحويل وقت الترحيل، مش للاستخدام في شاشة جديدة. */
        fun nearest(dp: Int): Int = ALL.minByOrNull { kotlin.math.abs(it - dp) } ?: S1
    }

    // ============================== ٤. الأشكال ==============================

    /** المصدر §٣: بطاقة ٢٢ · حبة ٩٩٩ · مربع أيقونة ١٤. */
    object Shape {
        const val CARD = 22
        const val PILL = 999
        const val ICON = 14
        const val HAIRLINE = 1
        fun card() = RoundedCornerShape(dpx(CARD.toFloat()))
        fun pill() = RoundedCornerShape(dpx(PILL.toFloat()))
        fun iconSquare() = RoundedCornerShape(dpx(ICON.toFloat()))
        fun ok(dp: Int): Boolean = dp == CARD || dp == PILL || dp == ICON || dp == HAIRLINE
    }

    // ============================== ٤ب. الأيقونات — شبكة ٢٤ ==============================

    /**
     * المصدر §٥: كل أيقونة SVG على شبكة ٢٤، سماكة ١٫٩، طرف مستدير، بلا تعبئة، لون واحد.
     * [SAFE_MIN] و[SAFE_MAX] هما حدود الرسم داخل الشبكة: أي مسار بيعدي ٢..٢٢ بيترسب في البوابة
     * لأن الأيقونة بتتقص على الحدود في الشريط السفلي.
     */
    object Icon {
        const val GRID = 24
        const val STROKE = 1.9f
        const val SIZE_DP = 24
        const val SAFE_MIN = 2f
        const val SAFE_MAX = 22f
    }

    // ============================== ٥. الزجاج — ٣ طبقات ==============================

    /**
     * المصدر §٢. الطبقات: (١) تدرّج الصبغة فوق الخلفية + حرف ١px، (٢) لمعة داخلية من فوق بنص الارتفاع
     * وعتامة ٦٪، (٣) حرف سفلي داخلي ١px بلون الذهبي بعتامة ٨٪. كل سطح له blur ١٨dp، وممنوع أكتر من
     * طبقتين زجاج متداخلتين في نفس الشاشة — [MAX_NESTED] بيتفرض وقت الرسم مش في التقرير بس.
     */
    object Glass {
        const val BLUR_DP = 18
        const val RIM_DP = 1
        const val HIGHLIGHT_FRACTION = 0.5f
        const val HIGHLIGHT_ALPHA = 0.06f
        const val BOTTOM_GOLD_ALPHA = 0.08f
        const val MAX_NESTED = 2
    }

    // ============================== ٦. الحركة ==============================

    /** المصدر §٦: مفيش حركة أطول من ٢٥٠ms، ومنحنى واحد لكل الحركات. */
    object Motion {
        const val MAX_MS = 250
        const val PRESS_MS = 120
        const val ENTER_MS = 240
        const val SWITCH_MS = 200
        val EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        fun ok(ms: Int): Boolean = ms in 0..MAX_MS
    }

    // ============================== ٧. القواعد الصارمة ==============================

    object Rules {
        /** ذهبي واحد للتأكيد: مش أكتر من عنصرين في الشاشة. */
        const val GOLD_MAX = 2
        const val TEXT_MIN = 11f
        const val TEXT_MAX = 30f
        const val CONTRAST_INK = 4.5
        /**
         * حد التسميات: كان ٣٫٠ (حد «النص الكبير» في WCAG) والتسميات ١٣sp — يعني نص عادي مش كبير،
         * فحدها الصح ٤٫٥:١. اتظبطت 2026-12-11 بعد ما عناوين المجموعات طلعت ١٫٢٣:١ على شاشة حقيقية.
         */
        const val CONTRAST_LABEL = 4.5
        /** الشريط السفلي: ٦٦dp · هامش ١٨ · حبة · شرطة العنصر النشط ١٨×٣. */
        const val DOCK_HEIGHT = 66
        const val DOCK_MARGIN = 18
        const val DOCK_INDICATOR_W = 18
        const val DOCK_INDICATOR_H = 3
        /** أيقونة الدوك أكبر من أيقونة البلاطة ٢dp: ٢٤ جوه بلاطة ٧٤dp بتبان أصغر منها جوه حبة ٦٦dp. */
        const val DOCK_ICON_DP = 26
        /** شريحة (chip): ٦dp رأسي — ٣dp بتقص ذيل القاف في «مغلق». */
        const val CHIP_V_DP = 6
        const val CHIP_H_DP = 10
        /** شبكة البلاطات: ٣ أعمدة · فراغ ٨dp. */
        const val GRID_COLS = 3
        const val GRID_GAP_DP = 8
    }

    // ============================== الإنسيتس ==============================

    /**
     * حدود النظام. الشاشات المشحونة بتاخدها من [androidx.compose.foundation.layout.WindowInsets.statusBars]،
     * والقيم دي هي الحد الأدنى المضمون وبتستخدمها مرآة المعاينة (اللي مش عندها نافذة أندرويد).
     */
    object Insets {
        const val STATUS_DP = 44
        const val NAV_DP = 24
    }

    // ============================== قياس التباين ==============================

    /** الإضاءة النسبية (WCAG 2.1). نفس الصيغة اللي في بوابة التصميم بالحرف. */
    fun luminance(c: Color): Double {
        fun ch(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else Math.pow((d + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }

    fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = if (la > lb) la else lb
        val lo = if (la > lb) lb else la
        return (hi + 0.05) / (lo + 0.05)
    }

    /** Color → ‏0xAARRGGBB. مستخدمة في [Palette.withTheme] عشان اللوحة المشتقة تفضل قابلة للقياس. */
    fun argb(c: Color): Long {
        fun ch(v: Float): Long = (v.coerceIn(0f, 1f) * 255f + 0.5f).toLong().coerceIn(0L, 255L)
        return 0xFF000000L or (ch(c.red) shl 16) or (ch(c.green) shl 8) or ch(c.blue)
    }

    /** Color → «#RRGGBB»: التوكنز بتتكلم hex، واللوحة المشتقة مرسومة بـ[Color]. */
    fun hexOf(c: Color): String = "#%06X".format(argb(c) and 0xFFFFFFL)

    /** `#RRGGBB` → Color بلا أي API أندرويد (الملف ده بيترندر على JVM كمان). */
    fun hex(s: String): Color {
        val h = s.trim().removePrefix("#")
        val v = h.toLong(16)
        return Color(if (h.length <= 6) (0xFF000000L or v) else v)
    }
}

/** اللوحة النشطة لـv2. مفيش قيمة افتراضية غير الليل: أي شاشة v2 بلا مزوّد بترسم لوحة معروفة مش شفافة. */
val LocalV2 = staticCompositionLocalOf { V2.NIGHT }

/**
 * عدّاد قياس الزجاج: البوابة والتست بيقروا منه إن فعلاً اترسم زجاج، وإن التحدي على الطبقتين اشتغل.
 * `flattened` هو عدد الأسطح اللي نزلت سطح مصمت لأنها كانت هتبقى الطبقة التالتة المتداخلة.
 */
object V2GlassProbe {
    var rendered = 0
        private set
    var flattened = 0
        private set
    var maxDepthSeen = 0
        private set
    fun onRendered(depth: Int) {
        rendered++
        if (depth > maxDepthSeen) maxDepthSeen = depth
    }
    fun onFlattened() { flattened++ }
    fun reset() { rendered = 0; flattened = 0; maxDepthSeen = 0 }
}

/**
 * مزوّد v2: بيحط اللوحة في [LocalV2] وبيلبس MaterialTheme ألوان v2، فأي مكوّن Material3 جوّاه
 * بياخد نفس الحبر واللكنة. الشاشات اللي مش متظبطة على v2 لسه شغالة على Theme22Material.
 */
@Composable
fun ZadThemeV2(palette: V2.Palette = LocalV2.current, content: @Composable () -> Unit) {
    val scheme = if (palette.dark) {
        darkColorScheme(
            primary = palette.gold, onPrimary = palette.goldInk,
            secondary = palette.mint, onSecondary = palette.bg0,
            background = palette.bg0, onBackground = palette.ink,
            surface = palette.card, onSurface = palette.ink,
            surfaceVariant = palette.bg2, onSurfaceVariant = palette.ink2,
            outline = palette.ink3,
        )
    } else {
        lightColorScheme(
            primary = palette.gold, onPrimary = palette.goldInk,
            secondary = palette.mint, onSecondary = palette.paper,
            background = palette.bg0, onBackground = palette.ink,
            surface = palette.card, onSurface = palette.ink,
            surfaceVariant = palette.bg2, onSurfaceVariant = palette.ink2,
            outline = palette.ink3,
        )
    }
    CompositionLocalProvider(LocalV2 provides palette) {
        // typography = الحالي: MaterialTheme جوّه MaterialTheme بيرجّع الخط لافتراضي Material
        // لو مش مرّرناه، فشاشات v2 كانت هتخرج من تعريف الخط الواحد.
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, content = content)
    }
}

/** مسافة من الشبكة بالـDp. الشاشة بتطلب الدرجة بالاسم، مش الرقم. */
fun v2space(step: Int): Dp = when (step) {
    1 -> dpx(V2.Space.S1.toFloat())
    2 -> dpx(V2.Space.S2.toFloat())
    3 -> dpx(V2.Space.S3.toFloat())
    4 -> dpx(V2.Space.S4.toFloat())
    5 -> dpx(V2.Space.S5.toFloat())
    else -> dpx(V2.Space.S3.toFloat())
}
