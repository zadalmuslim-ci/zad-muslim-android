/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

/**
 * Item 12: twenty-two colour themes. Each one is a primary, a background and a surface; the app draws text in
 * white on the primary and in near-black on the other two. The palette values are fixed here, and the contrast
 * test measures every pair, so a theme that would be hard to read cannot ship.
 */
object Themes22 {
    class Theme22(
        val name: String,
        val primary: String,
        val background: String,
        val surface: String,
        val mode: String = "light",
        val bgTop: String = background,
        val bgBottom: String = background,
        val accent: String = primary,
        val text: String = "#141A18",
        val blob: String = surface,
        val hueDeg: Int = 0,
        val font: String = "",
        val buttonShape: String = "",
        val cardShape: String = "",
        val cardRadiusDp: Int = 16,
        val layout: String = "",
    ) {
        /**
         * التوكن ٣ — **الحد**. مشتق من الحبر على أرضية السمة بنسبة [DesignTokens.DIVIDER_ALPHA]،
         * فمفيش سمة بتختار حدها بالإيد، وأي تعديل على نسبة الحد بيتعمل مرة واحدة.
         */
        val line: String get() = ThemeTokens.lineOf(text, background)

        /**
         * التوكن ٥ — **الحبر الثانوي**: الحبر ممزوج بأرضية السمة ومظبوط على ٤٫٥:١، فبيبان ثانوي فعلًا
         * بدل ما يطلع نفس لون النص الأساسي.
         */
        val muted: String get() = ThemeTokens.mutedOf(text, background)

        /**
         * التوكن ٧ — **اللكنة الفاتحة**. لو السمة معلنة لكنة خفيفة ([accent] مختلفة عن [primary] — زي
         * ذهبي «الحرم»)، دي هي؛ وإلا البلوب. الاتنين موجودين في الكتالوج، والدور واحد.
         */
        val accentSoft: String get() = if (accent != primary) accent else blob
    }


    /**
     * القيم الكاملة للسمات الاثنتين والعشرين كما هى في مواصفة التصميم (THEMES_SPEC): تدرّج الخلفية، اللكنة،
     * النص، البلوب، الخط، شكل الزرار، شكل البطاقة، الاستدارة، درجة الصبغة، والتخطيط. دى المصدر الوحيد للتصميم.
     */
    val SPEC: List<Theme22> = listOf(
        Theme22("مرجان", "#982C1F", "#FCF2F1", "#F2DAD2", mode = "light", bgTop = "#FCF2F1", bgBottom = "#F2DAD2", accent = "#982C1F", text = "#1E1110", blob = "#F0A8B6", hueDeg = 6, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "مستطيل دائري بحد", cardShape = "زاوية مقطوعة (١٢)", cardRadiusDp = 12, layout = "شبكة ٣×٢ بلاطات · شريط سفلي ملتصق بعرض الشاشة"),
        Theme22("جمر", "#EC9365", "#362116", "#170A08", mode = "dark", bgTop = "#362116", bgBottom = "#170A08", accent = "#EC9365", text = "#F5F1F0", blob = "#972029", hueDeg = 20, font = "Readex Pro Regular/Bold", buttonShape = "نص بخط سفلي", cardShape = "دائرة/بيضاوي للبلاطات (٩٩٩)", cardRadiusDp = 999, layout = "قائمة صفوف بأيقونة يسار · شريط سفلي + زر مركزي بارز"),
        Theme22("كهرمان", "#98651F", "#FCF7F1", "#F2EAD2", mode = "light", bgTop = "#FCF7F1", bgBottom = "#F2EAD2", accent = "#98651F", text = "#1E1810", blob = "#F0BCA8", hueDeg = 35, font = "Noto Naskh Arabic Medium/SemiBold", buttonShape = "حبة بحد وتعبئة عند الضغط", cardShape = "مستطيل دائري (١٦)", cardRadiusDp = 16, layout = "بطل الصلاة + شريط أفقي · شريط سفلي بأيقونات فقط ومؤشر خط"),
        Theme22("دبس", "#ECD365", "#363016", "#171108", mode = "dark", bgTop = "#363016", bgBottom = "#171108", accent = "#ECD365", text = "#F5F4F0", blob = "#975020", hueDeg = 49, font = "Noto Naskh Arabic Medium/SemiBold", buttonShape = "حبة ممتلئة", cardShape = "مستطيل دائري (٨)", cardRadiusDp = 8, layout = "كاروسيل صفحات · شريط جانبي أيمن (من اليمين إلى اليسار)"),
        Theme22("ليمون", "#92981F", "#FBFCF1", "#EBF2D2", mode = "light", bgTop = "#FBFCF1", bgBottom = "#EBF2D2", accent = "#92981F", text = "#1D1E10", blob = "#F0DEA8", hueDeg = 63, font = "Readex Pro Regular/Bold", buttonShape = "مقطوع الزاوية", cardShape = "مستطيل دائري (٢٤)", cardRadiusDp = 24, layout = "بنتو (بلاطات بأحجام مختلفة) · درج جانبي فقط + زر عائم"),
        Theme22("طحلب", "#C4EC65", "#2D3616", "#161708", mode = "dark", bgTop = "#2D3616", bgBottom = "#161708", accent = "#C4EC65", text = "#F3F5F0", blob = "#978920", hueDeg = 78, font = "Readex Pro Regular/SemiBold", buttonShape = "دائرة أيقونة", cardShape = "ورقة (زوايا غير متماثلة) (٢٨)", cardRadiusDp = 28, layout = "دائرة مركزية + أيقونات حولها · شريط سفلي عائم (حبة)"),
        Theme22("ربيع", "#58981F", "#F6FCF1", "#DBF2D2", mode = "light", bgTop = "#F6FCF1", bgBottom = "#DBF2D2", accent = "#58981F", text = "#161E10", blob = "#DFF0A8", hueDeg = 92, font = "Readex Pro Regular/SemiBold", buttonShape = "مستطيل حاد ممتلئ", cardShape = "مستطيل دائري (٢٨)", cardRadiusDp = 28, layout = "عمود بطاقات عريضة · تبويبات علوية"),
        Theme22("سرخس", "#65EC69", "#163617", "#0A1708", mode = "dark", bgTop = "#163617", bgBottom = "#0A1708", accent = "#65EC69", text = "#F0F5F0", blob = "#4E9720", hueDeg = 122, font = "Readex Pro Medium/Bold", buttonShape = "مستطيل دائري بحد", cardShape = "مستطيل حاد بحد سفلي (٨)", cardRadiusDp = 8, layout = "خط زمني رأسي للمواقيت · شريط سفلي بأسماء ظاهرة"),
        Theme22("يشم", "#1F9858", "#F1FCF6", "#D2F2E6", mode = "light", bgTop = "#F1FCF6", bgBottom = "#D2F2E6", accent = "#1F9858", text = "#101E16", blob = "#A8F0B4", hueDeg = 148, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "نص بخط سفلي", cardShape = "زاوية مقطوعة كبيرة (٢٠)", cardRadiusDp = 20, layout = "شبكة ٢×٣ بلاطات كبيرة · شريط سفلي ملتصق بعرض الشاشة"),
        Theme22("ملاكيت", "#65ECDA", "#163632", "#081712", mode = "dark", bgTop = "#163632", bgBottom = "#081712", accent = "#65ECDA", text = "#F0F5F4", blob = "#209756", hueDeg = 172, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "حبة بحد وتعبئة عند الضغط", cardShape = "قرص كامل (٩٩٩)", cardRadiusDp = 999, layout = "أقسام قابلة للطي · شريط سفلي + زر مركزي بارز"),
        Theme22("تركواز", "#1F7B98", "#F1F9FC", "#D2E5F2", mode = "light", bgTop = "#F1F9FC", bgBottom = "#D2E5F2", accent = "#1F7B98", text = "#101B1E", blob = "#A8F0EB", hueDeg = 194, font = "Readex Pro Regular/Bold", buttonShape = "حبة ممتلئة", cardShape = "مربع بحد مزدوج (١٢)", cardRadiusDp = 12, layout = "شبكة ٣×٢ بلاطات · شريط سفلي بأيقونات فقط ومؤشر خط"),
        Theme22("لجّة", "#65ABEC", "#162736", "#081317", mode = "dark", bgTop = "#162736", bgBottom = "#081317", accent = "#65ABEC", text = "#F0F2F5", blob = "#209097", hueDeg = 209, font = "Noto Naskh Arabic Medium/SemiBold", buttonShape = "مقطوع الزاوية", cardShape = "زاوية مقطوعة (١٢)", cardRadiusDp = 12, layout = "قائمة صفوف بأيقونة يسار · شريط جانبي أيمن (من اليمين إلى اليسار)"),
        Theme22("أفق", "#1F4298", "#F1F4FC", "#D2D5F2", mode = "light", bgTop = "#F1F4FC", bgBottom = "#D2D5F2", accent = "#1F4298", text = "#10141E", blob = "#A8D2F0", hueDeg = 223, font = "Noto Naskh Arabic Medium/SemiBold", buttonShape = "دائرة أيقونة", cardShape = "دائرة/بيضاوي للبلاطات (٩٩٩)", cardRadiusDp = 999, layout = "بطل الصلاة + شريط أفقي · درج جانبي فقط + زر عائم"),
        Theme22("محيط", "#656BEC", "#161836", "#080B17", mode = "dark", bgTop = "#161836", bgBottom = "#080B17", accent = "#656BEC", text = "#F0F0F5", blob = "#205797", hueDeg = 237, font = "Readex Pro Regular/Bold", buttonShape = "مستطيل حاد ممتلئ", cardShape = "مستطيل دائري (١٦)", cardRadiusDp = 16, layout = "كاروسيل صفحات · شريط سفلي عائم (حبة)"),
        Theme22("غدير", "#371F98", "#F3F1FC", "#DDD2F2", mode = "light", bgTop = "#F3F1FC", bgBottom = "#DDD2F2", accent = "#371F98", text = "#13101E", blob = "#A8B0F0", hueDeg = 252, font = "Readex Pro Regular/SemiBold", buttonShape = "مستطيل دائري بحد", cardShape = "مستطيل دائري (٨)", cardRadiusDp = 8, layout = "بنتو (بلاطات بأحجام مختلفة) · تبويبات علوية"),
        Theme22("ليل", "#9F65EC", "#241636", "#0B0817", mode = "dark", bgTop = "#241636", bgBottom = "#0B0817", accent = "#9F65EC", text = "#F2F0F5", blob = "#222097", hueDeg = 266, font = "Readex Pro Regular/SemiBold", buttonShape = "نص بخط سفلي", cardShape = "مستطيل دائري (٢٤)", cardRadiusDp = 24, layout = "دائرة مركزية + أيقونات حولها · شريط سفلي بأسماء ظاهرة"),
        Theme22("خزامى", "#701F98", "#F8F1FC", "#EDD2F2", mode = "light", bgTop = "#F8F1FC", bgBottom = "#EDD2F2", accent = "#701F98", text = "#19101E", blob = "#C3A8F0", hueDeg = 280, font = "Readex Pro Medium/Bold", buttonShape = "حبة بحد وتعبئة عند الضغط", cardShape = "ورقة (زوايا غير متماثلة) (٢٨)", cardRadiusDp = 28, layout = "عمود بطاقات عريضة · شريط سفلي ملتصق بعرض الشاشة"),
        Theme22("ليلك", "#E065EC", "#331636", "#120817", mode = "dark", bgTop = "#331636", bgBottom = "#120817", accent = "#E065EC", text = "#F4F0F5", blob = "#5B2097", hueDeg = 295, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "حبة ممتلئة", cardShape = "مستطيل دائري (٢٨)", cardRadiusDp = 28, layout = "خط زمني رأسي للمواقيت · شريط سفلي + زر مركزي بارز"),
        Theme22("زنبق", "#981F87", "#FCF1FA", "#F2D2E8", mode = "light", bgTop = "#FCF1FA", bgBottom = "#F2D2E8", accent = "#981F87", text = "#1E101C", blob = "#E5A8F0", hueDeg = 309, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "مقطوع الزاوية", cardShape = "مستطيل حاد بحد سفلي (٨)", cardRadiusDp = 8, layout = "شبكة ٢×٣ بلاطات كبيرة · شريط سفلي بأيقونات فقط ومؤشر خط"),
        Theme22("شفق", "#EC65B8", "#36162A", "#170814", mode = "dark", bgTop = "#36162A", bgBottom = "#170814", accent = "#EC65B8", text = "#F5F0F3", blob = "#942097", hueDeg = 323, font = "Readex Pro Regular/Bold", buttonShape = "دائرة أيقونة", cardShape = "زاوية مقطوعة كبيرة (٢٠)", cardRadiusDp = 20, layout = "أقسام قابلة للطي · شريط جانبي أيمن (من اليمين إلى اليسار)"),
        Theme22("ورد", "#981F4D", "#FCF1F5", "#F2D2D8", mode = "light", bgTop = "#FCF1F5", bgBottom = "#F2D2D8", accent = "#981F4D", text = "#1E1015", blob = "#F0A8D9", hueDeg = 337, font = "Noto Naskh Arabic Medium/SemiBold", buttonShape = "مستطيل حاد ممتلئ", cardShape = "قرص كامل (٩٩٩)", cardRadiusDp = 999, layout = "شبكة ٣×٢ بلاطات · درج جانبي فقط + زر عائم"),
        Theme22("جلّنار", "#EC6577", "#36161B", "#17080D", mode = "dark", bgTop = "#36161B", bgBottom = "#17080D", accent = "#EC6577", text = "#F5F0F0", blob = "#972062", hueDeg = 352, font = "Noto Naskh Arabic Medium/SemiBold", buttonShape = "مستطيل دائري بحد", cardShape = "مربع بحد مزدوج (١٢)", cardRadiusDp = 12, layout = "قائمة صفوف بأيقونة يسار · شريط سفلي عائم (حبة)"),
    )

    // 2026-12-12: `ALL` اتشال مع توحيد الكتالوج. النداء بقى على الكتالوج الواحد `Themes41.all()`.
    fun byName(name: String): Theme22? = Themes41.all().firstOrNull { it.name == name } ?: SPEC.firstOrNull { it.name == name }

    fun specByName(name: String): Theme22? = SPEC.firstOrNull { it.name == name }

    /** كل تركيبة (تخطيط + زرار + بطاقة) لازم تكون فريدة، وإلا سمتان بيتبانوا زى بعض. */
    /** التوليفات المختلفة (تخطيط|زر|كارت) على كل السمات المعروضة، مش على الـ٢٢ بس. */
    fun distinctCombos(): Int = Themes41.all().map { it.layout + "|" + it.buttonShape + "|" + it.cardShape }.toSet().size
    fun darkCount(): Int = Themes41.all().count { it.mode == "dark" }

    /** WCAG relative luminance of an RRGGBB hex string. */
    fun luminance(hex: String): Double {
        val v = hex.removePrefix("#")
        fun ch(i: Int): Double {
            val c = v.substring(i, i + 2).toInt(16) / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * ch(0) + 0.7152 * ch(2) + 0.0722 * ch(4)
    }

    /** WCAG contrast ratio between two hex colours, from 1.0 to 21.0. */
    fun contrast(a: String, b: String): Double {
        val la = luminance(a); val lb = luminance(b)
        val hi = maxOf(la, lb); val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    /**
     * Ink for a given ground: the theme's own colour when it already clears [min], and otherwise the nearest shade of
     * that same colour that does. The factor is found by bisection on the WCAG ratio, so every theme clears the
     * threshold by construction instead of one theme being darkened by hand. Measured on the tree: ليمون drew its
     * primary at 2.70:1 on its own surface and ربيع at 2.98:1 — both below the 3.0 a large glyph needs and far below
     * the 4.5 body text needs.
     */
    /**
     * 2026-12-13: الحدود والحسابات اللي الشاشات بترسم بيها — **مكان واحد**، والتستات بتقيس نفس الدوال
     * اللي الشاشات بتستخدمها (مش نسخة تانية من المعادلة).
     *
     * ليه الذهبي بحد ٤٫٥ مش ٣٫٠: الذهبي بيتعبّى وراه الشيبس، والنص اللي فوقه `p.bg`. قبل التغيير ده،
     * خمس سمات من الـ٢٢ كانت بتكتب نص على الذهبي تحت ٤٫٥ (ليمون ٣٫٠١ · ربيع ٣٫٣٩ · يشم ٣٫٥١ ·
     * محيط ٤٫٠٠ · ليل ٤٫٤٦)، والذهبي نفسه كنص/أيقونة على `surface` كان ٢٫٧٠ في ليمون.
     */
    const val INK_MIN = 4.5
    const val SOFT_MIN = 3.0
    const val GOLD_MIN = 4.5

    /** نص الشاشة الأساسي على الخلفية. */
    fun inkFor(t: Theme22): String = inkOn(t.text, t.background, INK_MIN)

    /** النص الخفيف/الوصفي على الخلفية. */
    // 2026-12-20: كان SOFT_MIN = ٣٫٠، وحبر كل سمة بيعدّي ٣٫٠ أصلاً — يعني «الحبر الثانوي»
    // كان بيرجع النص الأساسي نفسه. التوكن بقى في ThemeTokens (تفتيح ٣٤٪ + ٤٫٥:١).
    fun inkSoftFor(t: Theme22): String = ThemeTokens.mutedOf(t.text, t.background)

    /** الذهبي: تعبئة الشيبس (النص فوقها `bg`) وأيقونات/نص على `surface` — فالحد هو حد النص العادي. */
    fun goldFor(t: Theme22): String = inkOn(t.primary, t.background, GOLD_MIN)

    /** الورق = تدرّج أعلى الخلفية. */
    fun paperFor(t: Theme22): String = t.bgTop

    fun inkOn(ink: String, ground: String, min: Double): String {
        if (contrast(ink, ground) >= min) return ink
        val towardBlack = luminance(ground) > 0.5
        var lo = 0.0
        var hi = 1.0
        repeat(24) {
            val mid = (lo + hi) / 2.0
            if (contrast(mix(ink, mid, towardBlack), ground) >= min) hi = mid else lo = mid
        }
        return mix(ink, hi, towardBlack)
    }

    /** [hex] moved [t] of the way to black (or white), channel by channel. */
    private fun mix(hex: String, t: Double, towardBlack: Boolean): String {
        val v = hex.removePrefix("#")
        val target = if (towardBlack) 0 else 255
        val sb = StringBuilder("#")
        for (i in 0 until 3) {
            val c = v.substring(i * 2, i * 2 + 2).toInt(16)
            sb.append("%02X".format((c + (target - c) * t).toInt().coerceIn(0, 255)))
        }
        return sb.toString()
    }

    /** Ink on the primary fill. White on a dark fill, black on a light one: which one is decided by the fill. */
    const val ON_PRIMARY = "#FFFFFF"
    const val ON_PRIMARY_DARK = "#000000"

    /**
     * The luminance where white and black are equally far from the fill: above it black reads better, below it
     * white does. The dark ink has to be black for this cut to hold. With #141A18 as the dark ink the crossover
     * moves to 0.200, and the theme sitting between the two (محيط, primary #656BEC, luminance 0.1934) then lands
     * at 4.31 with white and 4.09 with #141A18: below 4.5 either way.
     */
    const val ON_PRIMARY_CUT = 0.179

    /** The ink this theme's primary fill is drawn in. Computed from the fill, never picked per theme. */
    fun onPrimary(t: Theme22): String = if (luminance(t.primary) > ON_PRIMARY_CUT) ON_PRIMARY_DARK else ON_PRIMARY

    /**
     * The three pairs the app really draws, each with the ink it really uses. The background and surface pairs take
     * the ink from the theme's own `text` field, which is what Theme22Material.scheme puts into onBackground and
     * onSurface. Measuring them against one fixed near-black made every dark palette report a ratio for a pair
     * nothing on screen draws: near-black text on a dark background.
     */
    fun ratioOnPrimary(t: Theme22): Double = contrast(t.primary, onPrimary(t))
    fun ratioOnBackground(t: Theme22): Double = contrast(t.background, t.text)
    fun ratioOnSurface(t: Theme22): Double = contrast(t.surface, t.text)

    /**
     * Item 12: the shape half. A theme that only swaps colour still looks like the same app, so each theme also
     * carries a corner radius, a border width, a letterform and a button style. All four are fixed numbers here;
     * the screen reads them, so a theme really does change the look.
     */
    class Shape22(val radiusDp: Int, val borderDp: Int, val fontKey: String, val buttonStyle: String)

    /** The shape of every theme in the catalogue, derived from the theme's own fields. SPEC is the catalogue: a
     *  parallel table keyed by names from another list was exactly the drift that made the screen and the choice
     *  disagree. */
    val SHAPES: Map<String, Shape22> = SPEC.associate { it.name to shapeFor(it) }

    fun shapeOf(name: String): Shape22 = SHAPES[name] ?: Shape22(14, 0, "naskh", "raised")

    /** شكل السمة مشتق من حقولها هى (استدارة البطاقة + شكل الزرار + شكل البطاقة + الخط)، مش من جدول موازى. */
    fun shapeFor(t: Theme22): Shape22 = Shape22(
        radiusDp = if (t.cardRadiusDp >= 999) 999 else t.cardRadiusDp,
        borderDp = if (t.cardShape.contains("بحد") || t.cardShape.contains("مزدوج")) 1 else 0,
        fontKey = when {
            t.font.contains("Kufi") -> "kufi"
            t.font.contains("Naskh") -> "naskh"
            t.font.contains("Sans") -> "sans"
            else -> "serif"
        },
        buttonStyle = when {
            t.buttonShape.contains("بحد") -> "outlined"
            t.buttonShape.contains("ممتلئة") || t.buttonShape.contains("حاد ممتلئ") -> "flat"
            else -> "raised"
        }
    )

    /** The chosen theme, kept in the encrypted store like the rest of the app state. */
    object Chosen {
        val state = androidx.compose.runtime.mutableStateOf(SPEC[0].name)
        var name: String
            get() = state.value
            // SAFE-MAIN: setter بيتنادى من شاشة الإعدادات على الـmain
            set(v) { state.value = v }

        /**
         * A name this build can paint. The catalogue is [Themes41.all] — ٢٢ من SPEC + ١٥ من Themes41 — مش SPEC لوحده.
         *
         * كان هنا `SPEC.firstOrNull`، وSPEC فيه ٢٢ سمة بس. النتيجة: الـ١٥ سمة اللي شاشة السمات بتعرضهم كان
         * الضغط عليهم بيرجع من غير ما يعمل حاجة (`select` بتعمل `?: return`)، والاسم لو اتخزن بالعافية كان
         * بيترمي أول إقلاع ويرجع للسمة الأولى. يعني ١٥ من ٣٧ سمة معروضة وميتة. اتصلح ٢٠٢٦-١٢-١١.
         */
        internal fun legal(n: String?): String? {
            if (n.isNullOrBlank()) return null
            return Themes41.all().firstOrNull { it.name == n }?.name
        }

        /** هل الاسم ده سمة الشاشة بتعرضها والتطبيق يقدر يرسمها؟ تست الانحدار بيسأل السؤال ده على ٣٧ اسم. */
        fun isPaintable(n: String?): Boolean = legal(n) != null

        /**
         * A name saved by an older build may come from the retired ALL table, which carried four colours and no
         * layout: painting the app with it left the screen half themed. Such a name falls back to SPEC[0] and the
         * stored value is overwritten, so the app never opens on a theme it cannot paint. There is no documented
         * mapping from ALL names to SPEC names, and inventing one would show the user a theme they did not pick.
         */
        fun init() {
            val saved = CryptoStore.read("theme")?.let { String(it) }
            val ok = legal(saved)
            Chosen.name = ok ?: SPEC[0].name
            if (saved != null && ok == null) {
                ErrLog.log("THEME", "saved theme name is not in the catalogue; fell back to the first theme")
                CryptoStore.writeAsync("theme", SPEC[0].name.toByteArray())
            }
        }

        fun select(n: String): Boolean {
        // 2026-12-13: الثيم المختار — الاسم في الذاكرة كان بيتغير قبل ما القرص يقول أيوة.
        val ok = legal(n) ?: return false
        if (!CryptoStore.write("theme", ok.toByteArray())) { WriteFaults.fail("theme"); return false }
        Chosen.name = ok
        return true
    }
    }
}
