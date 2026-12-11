package com.zadmuslim.app2

/**
 * الـ١٥ سمة الناقصة — بند M4 (٢٢ سمة × ٣٧ صورة).
 *
 * ليه ملف جديد ومش تعديل على Themes22.kt: الملف ده مش بيتلمس من وكيل البناء، فدمجه سطر واحد
 * (`Themes37.all()` بدل `Themes22.SPEC`)، وما فيهوش تعارض دمج مع شغل حد تانى.
 *
 * المصدر: spec/themes_37.json — نفس التوكنز اللى اتولدت منها الصور في themes/، واللى اتحسب
 * عليها جدول التباين ٣٧×٥ من البكسل (spec/contrast_37x5.csv).
 * الحقول الستة الأخيرة (font/buttonShape/cardShape/cardRadiusDp/layout) بنفس مفردات
 * Themes22.SPEC بالحرف، عشان shapeFor() وG-THEME-FIELDS يشتغلوا عليها بلا استثناءات.
 */
object Themes37 {

    /** الثمانية معادن — أمر المستخدم 2026-12-05 22:51 (الجولد والسيلفر والكوبر والبرونز). */
    val METALS: List<Themes22.Theme22> = listOf(
        Themes22.Theme22("فضة", "#5E6A75", "#E8EBEE", "#E8EBEE", mode = "light", bgTop = "#F2F4F6", bgBottom = "#DDE2E7", accent = "#5E6A75", text = "#16181A", blob = "#5E6A75", hueDeg = 209, font = "Noto Kufi Arabic Regular/ExtraBold", buttonShape = "مستطيل دائري بحد", cardShape = "مستطيل حاد بحد سفلي", cardRadiusDp = 8, layout = "خط زمني رأسي للمواقيت · شريط سفلي بأسماء ظاهرة"),
        Themes22.Theme22("برونز", "#6E4A20", "#E6D8C3", "#E6D8C3", mode = "light", bgTop = "#F0E6D8", bgBottom = "#DCC9AE", accent = "#6E4A20", text = "#1B1410", blob = "#6E4A20", hueDeg = 32, font = "Noto Kufi Arabic Regular/ExtraBold", buttonShape = "حبة بحد وتعبئة عند الضغط", cardShape = "مربع بحد مزدوج", cardRadiusDp = 12, layout = "شبكة ٣×٢ بلاطات · شريط سفلي بأيقونات فقط ومؤشر خط"),
        Themes22.Theme22("بلاتين", "#55605A", "#E8E9E6", "#E8E9E6", mode = "light", bgTop = "#F5F5F3", bgBottom = "#DCDDD9", accent = "#55605A", text = "#141614", blob = "#55605A", hueDeg = 147, font = "Noto Sans Arabic Regular/SemiBold", buttonShape = "مستطيل دائري بحد", cardShape = "مستطيل دائري", cardRadiusDp = 8, layout = "بنتو (بلاطات بأحجام مختلفة) · تبويبات علوية"),
        Themes22.Theme22("ذهب وردي", "#8E4531", "#F2E0DA", "#F2E0DA", mode = "light", bgTop = "#FAEDE9", bgBottom = "#EBD3CA", accent = "#8E4531", text = "#1E1310", blob = "#8E4531", hueDeg = 13, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "مقطوع الزاوية", cardShape = "مستطيل حاد بحد سفلي", cardRadiusDp = 8, layout = "شبكة ٢×٣ بلاطات كبيرة · شريط سفلي بأيقونات فقط ومؤشر خط"),
        Themes22.Theme22("تيتانيوم", "#46525E", "#E2E2E4", "#E2E2E4", mode = "light", bgTop = "#EFEFEF", bgBottom = "#D5D6D8", accent = "#46525E", text = "#12151A", blob = "#46525E", hueDeg = 210, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "مستطيل دائري بحد", cardShape = "زاوية مقطوعة", cardRadiusDp = 12, layout = "شبكة ٣×٢ بلاطات · شريط سفلي ملتصق بعرض الشاشة"),
        Themes22.Theme22("فولاذ", "#2F4E62", "#DEE4EA", "#DEE4EA", mode = "light", bgTop = "#EDF1F4", bgBottom = "#CFD8DF", accent = "#2F4E62", text = "#101619", blob = "#2F4E62", hueDeg = 204, font = "Noto Sans Arabic Condensed Regular/Bold", buttonShape = "مقطوع الزاوية", cardShape = "مستطيل دائري", cardRadiusDp = 24, layout = "بنتو (بلاطات بأحجام مختلفة) · درج جانبي فقط + زر عائم"),
        Themes22.Theme22("كروم", "#41606F", "#E8ECEF", "#E8ECEF", mode = "light", bgTop = "#F7F9FA", bgBottom = "#D9E0E4", accent = "#41606F", text = "#0F1417", blob = "#41606F", hueDeg = 200, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "نص بخط سفلي", cardShape = "زاوية مقطوعة", cardRadiusDp = 20, layout = "شبكة ٢×٣ بلاطات كبيرة · شريط سفلي ملتصق بعرض الشاشة"),
        Themes22.Theme22("نحاس أصفر", "#77560F", "#EEE0C0", "#EEE0C0", mode = "light", bgTop = "#F7EFD9", bgBottom = "#E4D2A6", accent = "#77560F", text = "#1C1607", blob = "#77560F", hueDeg = 41, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "دائرة أيقونة", cardShape = "قرص كامل", cardRadiusDp = 999, layout = "بطل الصلاة + شريط أفقي · درج جانبي فقط + زر عائم"),
    )

    /** العتيق والمخطوطة — ورق قديم، إطار صفحة، وخط نسخ. */
    val HERITAGE: List<Themes22.Theme22> = listOf(
        Themes22.Theme22("العتيق", "#6B4B22", "#E5D5B4", "#E5D5B4", mode = "light", bgTop = "#EFE3C9", bgBottom = "#D9C49B", accent = "#6B4B22", text = "#241A0C", blob = "#6B4B22", hueDeg = 34, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "مستطيل دائري بحد", cardShape = "زاوية مقطوعة", cardRadiusDp = 14, layout = "شبكة ٣×٢ بلاطات · شريط سفلي ملتصق بعرض الشاشة"),
        Themes22.Theme22("مخطوطة", "#7A4A1E", "#EADCBE", "#EADCBE", mode = "light", bgTop = "#F3E9D2", bgBottom = "#E0CDA6", accent = "#7A4A1E", text = "#221708", blob = "#7A4A1E", hueDeg = 29, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "مستطيل دائري بحد", cardShape = "مربع بحد مزدوج", cardRadiusDp = 10, layout = "عمود بطاقات عريضة · شريط سفلي بأسماء ظاهرة"),
    )

    /** الخمسة اللى المستخدم وافق عليهم 2026-12-05 (الحرم · كسوة · النيل · الأزهر · مصحف الليل). */
    val APPROVED: List<Themes22.Theme22> = listOf(
        Themes22.Theme22("الحرم", "#6E5733", "#FFFFFF", "#FFFFFF", mode = "light", bgTop = "#F4F1EA", bgBottom = "#EDE8DE", accent = "#B08D57", text = "#1E1B16", blob = "#0E5C46", hueDeg = 36, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "مستطيل دائري بحد", cardShape = "قرص كامل", cardRadiusDp = 16, layout = "شبكة ٣×٢ بلاطات · شريط سفلي + زر مركزي بارز"),
        Themes22.Theme22("كسوة", "#C9A227", "#121214", "#121214", mode = "dark", bgTop = "#0B0B0C", bgBottom = "#070708", accent = "#C9A227", text = "#F2EFE9", blob = "#6B6B70", hueDeg = 46, font = "Noto Kufi Arabic Regular/ExtraBold", buttonShape = "نص بخط سفلي", cardShape = "مستطيل حاد بحد سفلي", cardRadiusDp = 16, layout = "قائمة صفوف بأيقونة يسار · شريط جانبي أيمن (من اليمين إلى اليسار)"),
        Themes22.Theme22("النيل", "#92B89F", "#12494A", "#12494A", mode = "dark", bgTop = "#0F3D3E", bgBottom = "#0A2C2D", accent = "#5A8F6E", text = "#EFEAE0", blob = "#D8CBB0", hueDeg = 143, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "حبة بحد وتعبئة عند الضغط", cardShape = "قرص كامل", cardRadiusDp = 16, layout = "بطل الصلاة + شريط أفقي · شريط سفلي عائم (حبة)"),
        Themes22.Theme22("الأزهر", "#1F5F5B", "#E7E2D8", "#E7E2D8", mode = "light", bgTop = "#D9D2C5", bgBottom = "#CFC7B8", accent = "#1F5F5B", text = "#1A1917", blob = "#8A8375", hueDeg = 176, font = "Noto Kufi Arabic Regular/ExtraBold", buttonShape = "مقطوع الزاوية", cardShape = "مربع بحد مزدوج", cardRadiusDp = 16, layout = "عمود بطاقات عريضة · تبويبات علوية"),
        Themes22.Theme22("مصحف الليل", "#D4AF37", "#0D1429", "#0D1429", mode = "dark", bgTop = "#0A1024", bgBottom = "#060A18", accent = "#D4AF37", text = "#B4BAC4", blob = "#8A8F98", hueDeg = 46, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "نص بخط سفلي", cardShape = "مستطيل دائري", cardRadiusDp = 16, layout = "أقسام قابلة للطي · شريط سفلي بأيقونات فقط ومؤشر خط"),
    )

    /** الـ١٥ كلهم، بترتيب الصور في themes/ (٢٣ ← ٣٧). */
    val EXTRA: List<Themes22.Theme22> = METALS + HERITAGE + APPROVED

    /**
     * خلفية الزرار المليان لكل سمة، لو حبيت تفصلها عن `primary`.
     * `primary` هنا = accentInk (الحبر)، لأن HomeScreen.kt:79 بيرسم بيه نص، وZadButton بيعبى بيه.
     * الحبر بيعدّى كحبر على السطح وكملوّن للزرار الاتنين (أقل رقم ٤٫٦١ و٥٫٠٠).
     */
    val CTA_FILL: Map<String, String> = mapOf(
        "فضة" to "#5E6A75",
        "برونز" to "#6E4A20",
        "بلاتين" to "#55605A",
        "ذهب وردي" to "#8E4531",
        "تيتانيوم" to "#46525E",
        "فولاذ" to "#2F4E62",
        "كروم" to "#41606F",
        "نحاس أصفر" to "#77560F",
        "العتيق" to "#6B4B22",
        "مخطوطة" to "#7A4A1E",
        "الحرم" to "#B08D57",
        "كسوة" to "#C9A227",
        "النيل" to "#5A8F6E",
        "الأزهر" to "#1F5F5B",
        "مصحف الليل" to "#D4AF37",
    )

    /**
     * الألوان المقيسة بالبكسل (spec/contrast_37x5.csv): الحبر على الزرار، والنص الخفيف، والزجاج.
     * حطّها في DesignTokens لما تعمل الترحيل؛ مش مستخدمة في الملف ده دلوقتي.
     */
    val ON_CTA: Map<String, String> = mapOf(
        "فضة" to "#FFFFFF",
        "برونز" to "#FFFFFF",
        "بلاتين" to "#FFFFFF",
        "ذهب وردي" to "#FFFFFF",
        "تيتانيوم" to "#FFFFFF",
        "فولاذ" to "#FFFFFF",
        "كروم" to "#FFFFFF",
        "نحاس أصفر" to "#FFFFFF",
        "العتيق" to "#FFFFFF",
        "مخطوطة" to "#FFFFFF",
        "الحرم" to "#141414",
        "كسوة" to "#141414",
        "النيل" to "#141414",
        "الأزهر" to "#FFFFFF",
        "مصحف الليل" to "#141414",
    )

    /** الـ٣٧: الـ٢٢ بتوع SPEC + الـ١٥ دول. ده اللى شاشة السمات لازم تعرضه. */
    fun all(): List<Themes22.Theme22> = Themes22.SPEC + EXTRA

    /**
     * أسماء موجودة في `Themes22.ALL` وبرضه في الـ٣٧. `Themes22.ALL` (٢٢ اسم) مش معروضة في شاشة السمات
     * أصلاً (الشاشة بتقرا `SPEC` بس)، فلو حد وصّل `ALL` للشاشة لازم يعالج التعارض الأول:
     * «النيل» موجود في الاتنين بلونين مختلفين — واحدة في `ALL` (#225B77) وواحدة في الخمسة المعتمدة
     * (غامقة #12494A). المفروض ترجع قائمة فاضية لو الأسماء اتظبطت.
     */
    fun collisionsWithAll(): List<String> =
        all().map { it.name }.filter { n -> Themes22.ALL.any { it.name == n } }.distinct()

    /** أسماء مكررة بين الـSPEC والدول — بتفشل G-THEME-FIELDS لو موجودة. المفروض ترجع فاضية. */
    fun duplicateNames(): List<String> {
        val seen = HashSet<String>(); val dup = ArrayList<String>()
        for (t in all()) if (!seen.add(t.name)) dup.add(t.name)
        return dup
    }
}
