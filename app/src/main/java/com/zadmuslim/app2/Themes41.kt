package com.zadmuslim.app2

/**
 * الـ١٥ سمة الناقصة — بند M4 (٢٢ سمة × ٣٧ صورة).
 *
 * ليه ملف جديد ومش تعديل على Themes22.kt: الملف ده مش بيتلمس من وكيل البناء، فدمجه سطر واحد
 * (`Themes41.all()` بدل `Themes22.SPEC`)، وما فيهوش تعارض دمج مع شغل حد تانى.
 *
 * المصدر: spec/themes_37.json — نفس التوكنز اللى اتولدت منها الصور في themes/، واللى اتحسب
 * عليها جدول التباين ٣٧×٥ من البكسل (spec/contrast_37x5.csv).
 * الحقول الستة الأخيرة (font/buttonShape/cardShape/cardRadiusDp/layout) بنفس مفردات
 * Themes22.SPEC بالحرف، عشان shapeFor() وG-THEME-FIELDS يشتغلوا عليها بلا استثناءات.
 */
object Themes41 {

    /** الثمانية معادن — أمر المستخدم 2026-12-05 22:51 (الجولد والسيلفر والكوبر والبرونز). */
    // 2026-12-21: المصدر بقى Themes37.METALS — النسختين كانوا متكررين، والبوابة كانت بتعدّ Themes37 بلا مستهلك.
    val METALS: List<Themes22.Theme22> = Themes37.METALS

    /** العتيق والمخطوطة — ورق قديم، إطار صفحة، وخط نسخ. */
    val HERITAGE: List<Themes22.Theme22> = listOf(
        Themes22.Theme22("العتيق", "#6B4B22", "#E5D5B4", "#E5D5B4", mode = "light", bgTop = "#EFE3C9", bgBottom = "#D9C49B", accent = "#6B4B22", text = "#241A0C", blob = "#6B4B22", hueDeg = 34, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "مستطيل دائري بحد", cardShape = "زاوية مقطوعة", cardRadiusDp = 14, layout = "شبكة ٣×٢ بلاطات · شريط سفلي ملتصق بعرض الشاشة"),
        Themes22.Theme22("مخطوطة", "#7A4A1E", "#EADCBE", "#EADCBE", mode = "light", bgTop = "#F3E9D2", bgBottom = "#E0CDA6", accent = "#7A4A1E", text = "#221708", blob = "#7A4A1E", hueDeg = 29, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "مستطيل دائري بحد", cardShape = "مربع بحد مزدوج (١٠)", cardRadiusDp = 10, layout = "عمود بطاقات عريضة · شريط سفلي بأسماء ظاهرة"),
    )

    /** الخمسة اللى المستخدم وافق عليهم 2026-12-05 (الحرم · كسوة · النيل · الأزهر · مصحف الليل). */
    val APPROVED: List<Themes22.Theme22> = listOf(
        Themes22.Theme22("الحرم", "#6E5733", "#FFFFFF", "#FFFFFF", mode = "light", bgTop = "#F4F1EA", bgBottom = "#EDE8DE", accent = "#B08D57", text = "#1E1B16", blob = "#0E5C46", hueDeg = 36, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "مستطيل دائري بحد", cardShape = "قرص كامل", cardRadiusDp = 16, layout = "شبكة ٣×٢ بلاطات · شريط سفلي + زر مركزي بارز"),
        Themes22.Theme22("كسوة", "#C9A227", "#121214", "#121214", mode = "dark", bgTop = "#0B0B0C", bgBottom = "#070708", accent = "#C9A227", text = "#F2EFE9", blob = "#6B6B70", hueDeg = 46, font = "Noto Kufi Arabic Regular/ExtraBold", buttonShape = "نص بخط سفلي", cardShape = "مستطيل حاد بحد سفلي", cardRadiusDp = 16, layout = "قائمة صفوف بأيقونة يسار · شريط جانبي أيمن (من اليمين إلى اليسار)"),
        Themes22.Theme22("النيل", "#92B89F", "#12494A", "#12494A", mode = "dark", bgTop = "#0F3D3E", bgBottom = "#0A2C2D", accent = "#5A8F6E", text = "#EFEAE0", blob = "#D8CBB0", hueDeg = 143, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "حبة بحد وتعبئة عند الضغط", cardShape = "قرص كامل", cardRadiusDp = 16, layout = "بطل الصلاة + شريط أفقي · شريط سفلي عائم (حبة)"),
        Themes22.Theme22("الأزهر", "#1F5F5B", "#E7E2D8", "#E7E2D8", mode = "light", bgTop = "#D9D2C5", bgBottom = "#CFC7B8", accent = "#1F5F5B", text = "#1A1917", blob = "#8A8375", hueDeg = 176, font = "Noto Kufi Arabic Regular/ExtraBold", buttonShape = "مقطوع الزاوية", cardShape = "مربع بحد مزدوج", cardRadiusDp = 16, layout = "عمود بطاقات عريضة · تبويبات علوية"),
        Themes22.Theme22("مصحف الليل", "#D4AF37", "#0D1429", "#0D1429", mode = "dark", bgTop = "#0A1024", bgBottom = "#060A18", accent = "#D4AF37", text = "#B4BAC4", blob = "#8A8F98", hueDeg = 46, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "نص بخط سفلي", cardShape = "مستطيل دائري", cardRadiusDp = 16, layout = "مدالية الصلاة القادمة · إطار زخرفي · شريط سفلي بأيقونات فقط"),
    )

    /** الـ١٥ كلهم، بترتيب الصور في themes/ (٢٣ ← ٣٧). */
    val EXTRA: List<Themes22.Theme22> = METALS + HERITAGE + APPROVED

    /** الـ٣٧: الـ٢٢ بتوع SPEC + الـ١٥ دول. ده اللى شاشة السمات لازم تعرضه. */

    /**
     * الأربعة الأخيرة (2026-12-13) — طلب المستخدم ٤١ سمة والكتالوج كان ٣٧. التوكنز بنفس مفاتيح
     * `spec/themes_41.json` (نفس المفاتيح بالحرف، قيم مختلفة)، والاسم بيعبّر عن نفسه:
     * الأوقات = تدرّج فجر→ليل وألوان المواقيت · الفسيفساء = تباين عالي وحدود مزدوجة ·
     * الرخام والذهب = رخام فاتح هادي بلكنة ذهبية واحدة · الزجاج = شفافية عالية (blur ٢٨ وحد ٠٫٣).
     * كل واحدة بصمة (layout · buttonShape · cardShape) مختلفة عن الـ٣٧ اللي قبلها.
     */
    val NEW4: List<Themes22.Theme22> = listOf(
        Themes22.Theme22("الأوقات", "#2E6E6A", "#FDF3E7", "#FBF8F2", mode = "light", bgTop = "#FDF3E7", bgBottom = "#E4ECF5", accent = "#2E6E6A", text = "#13202A", blob = "#E4B45C", hueDeg = 176, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "مستطيل دائري بحد", cardShape = "مستطيل دائري (١٦)", cardRadiusDp = 16, layout = "بطل الصلاة + شريط أفقي · شريط سفلي بأسماء ظاهرة"),
        Themes22.Theme22("الفسيفساء", "#0F5A80", "#FBF6EC", "#FFFFFF", mode = "light", bgTop = "#FBF6EC", bgBottom = "#EFE3CE", accent = "#0F5A80", text = "#0D1720", blob = "#B8342A", hueDeg = 200, font = "Noto Kufi Arabic Regular/Bold", buttonShape = "مستطيل حاد ممتلئ", cardShape = "مربع بحد مزدوج (١٠)", cardRadiusDp = 10, layout = "بنتو (بلاطات بأحجام مختلفة) · تبويبات علوية"),
        Themes22.Theme22("الرخام والذهب", "#7E6014", "#FBFAF7", "#F6F4EC", mode = "light", bgTop = "#FBFAF7", bgBottom = "#EDEAE1", accent = "#7E6014", text = "#1B1914", blob = "#CBB273", hueDeg = 43, font = "Noto Naskh Arabic Regular/Bold", buttonShape = "مستطيل دائري بحد", cardShape = "ورقة (زوايا غير متماثلة) (١٤)", cardRadiusDp = 14, layout = "عمود بطاقات عريضة · شريط جانبي أيمن (من اليمين إلى اليسار)"),
        Themes22.Theme22("الزجاج", "#246A88", "#EFF6FA", "#FFFFFF", mode = "light", bgTop = "#EFF6FA", bgBottom = "#D8E7F0", accent = "#246A88", text = "#0E1A21", blob = "#7FD3E8", hueDeg = 198, font = "Noto Sans Arabic Regular/Bold", buttonShape = "حبة ممتلئة", cardShape = "قرص كامل (٢٤)", cardRadiusDp = 24, layout = "شبكة ٢×٣ بلاطات كبيرة · شريط سفلي عائم (حبة)"),
    )

    fun all(): List<Themes22.Theme22> = Themes22.SPEC + EXTRA + NEW4

}
