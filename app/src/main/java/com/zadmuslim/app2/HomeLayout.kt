/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * تخطيط محتوى الرئيسية — العشرة اللي الـ٣٧ سمة بتعلنها فعلًا.
 *
 * القياس (2026-12-11): `Themes37.all()` فيه ٣٧ سمة، كل واحدة بتعلن `layout`، والنصوص مختلفة ٢٧ نص.
 * أول جزء من كل نص (قبل « · ») بيرجع لعشرة تخطيطات محتوى:
 *   شبكة ٣×٢ · شبكة ٢×٣ بلاطات كبيرة · بنتو · عمود بطاقات عريضة · خط زمني رأسي للمواقيت ·
 *   بطل الصلاة + شريط أفقي · قائمة صفوف بأيقونة يسار · كاروسيل صفحات · دائرة مركزية + أيقونات حولها ·
 *   أقسام قابلة للطي.
 * الجزء التاني من النص («شريط سفلي بأيقونات فقط»، «درج جانبي»، …) هو تنقّل الشاشة (دوك/درج/تبويبات)،
 * مش تخطيط المحتوى، ومش من شغل الملف ده.
 *
 * قبل الملف ده، `HomeScreen.kt` كان بيرسم حاجة واحدة بس (شبكة أو صفوف حسب `d.grid`)، يعني ٢٧ نص تخطيط
 * مكتوبين في السمات ومش بيرسموا. الملف ده بيحوّل النص لتخطيط، و`HomeScreen` بيرسم التخطيط ده فعلًا.
 *
 * [of] دالة كلية (total): أي نص — حتى الفاضي أو نص مش معروف — بيرجع لتخطيط، لأن الرئيسية لازم ترسم حاجة.
 * والاحتياطي هو الشبكة ٣×٢. عشان الاحتياطي ما يبقاش ساتر على نص حقيقي، `HomeLayoutTest` بيثبّت
 * التخطيط المتوقّع لكل واحدة من الـ٣٧ سمة بالاسم: لو نص اتغيّر أو تخطيط اتشال، التست بيفشل.
 */
/**
 * هندسة «الدائرة المركزية» في مكان واحد: [HomeScreen] بترسم بيها، و`HomeRingGeometryTest` بيقيسها على الـJVM.
 *
 * الإزاحة بوحدات ضلع البلاطة. الشرط الحقيقي لعدم التراكب لمستطيلات `w×h` هو
 * `|dx| < w && |dy| < h` **معًا** — مش الوتر بين المركزين: الوتر ممكن يبقى أكبر من الضلع
 * والمستطيلين لسه متراكبين على القُطر.
 *
 * **قيد العرض (2026-12-12، رندر على ٣٦٠dp):** البلاطة كانت مربعة بضلع = أقصى احتياج رأسي
 * (١١٤dp عند fontScale ١)، ونصف القطر ١٫٥×الضلع = ١٧١dp ⇒ الحلقة ٤٥٦dp عرض والمساحة المتاحة
 * ٣٢٨dp. يعني البلاطتين اليمين والشمال كانوا بيتقصّوا ٤٨dp لكل واحدة، وعناوينهم معاهم. القاعدة
 * دلوقتي: العرض من `tileDp`، والارتفاع من النص، ونصف القطر [radiusFor] مقصوص على العرض المتاح.
 *
 * والعدد اللي بيقعد من غير تراكب عند أضيق شاشة (٣٢٠dp − ٣٢ بادينج = ٢٨٨dp ⇒ نصف قطر ٩٨dp) هو
 * **٤ بلاطات**، والـ٤ مستطيلاتهم على المحاور: `|dx| = r` دايمًا، فما فيش تراكب مهما كبر ارتفاع
 * البلاطة (fontScale ٢ كمان). `HomeLayout.RADIAL` بيرسم ٤ حوالين المركز — مقيس في
 * `HomeRingGeometryTest`.
 */
object HomeRing {
    /** نصف القطر = ١٫٥ × ضلع البلاطة — نفس معادلة المواضع الأصلية. */
    const val RADIUS_UNITS = 1.5f
    /** بلاطة المركز = ١٫١٥ × ضلع البلاطة. */
    const val CENTER_UNITS = 1.15f

    /**
     * نصف القطر اللي بيترسم فعلًا: ١٫٥×ضلع البلاطة، **بس مقصوص بالعرض المتاح**.
     *
     * الحلقة لازم تقعد جوّه العرض: `2*(r + w/2) <= width` ⇒ `r <= width/2 - w/2`.
     * أرضية العرض اللي بتخلي ٤ بلاطات من غير تراكب: `r >= w` ⇒ `width >= 3*w` ⇒ ٢٧٦dp بادينج
     * داخله = شاشة ٣٠٨dp، وأصغر شاشة مدعومة ٣٢٠dp.
     */
    fun radiusFor(widthDp: Float, tileW: Float): Float =
        minOf(RADIUS_UNITS * tileW, widthDp / 2f - tileW / 2f).coerceAtLeast(0f)

    /** إزاحة البلاطة [i] من [n] على المحيط، بوحدات [radiusUnits] (افتراضيًا ضلع البلاطة)، من فوق (−٩٠°) وبالتساوي. */
    fun offsets(n: Int, radiusUnits: Float = RADIUS_UNITS): List<Pair<Float, Float>> {
        require(n > 0) { "n=$n" }
        return (0 until n).map { i ->
            val angle = (-90.0 + 360.0 * i / n) * Math.PI / 180.0
            (Math.cos(angle) * radiusUnits).toFloat() to (Math.sin(angle) * radiusUnits).toFloat()
        }
    }

    /**
     * عدد الشاشات في شريحة الدايرة عند عرض متاح [widthDp]: المركز + أقصى عدد بيقعد على المحيط.
     *
     * **دالة في العرض، مش رقم ثابت** (2026-12-12): الشاشة بتحسب ب[radiusFor] و[maxAround]، فالنتيجة
     * ٤ حوالين المركز على ٣٢٠dp، و٦ على ٣٦٠dp وطالع. رقم ثابت واحد لمقاس متغيّر = عيب مستني.
     */
    fun pageSize(widthDp: Float, tileW: Float, tileH: Float): Int =
        1 + maxAround(radiusFor(widthDp, tileW), tileW, tileH)

    /**
     * أقصى عدد بلاطات على المحيط من غير تراكب عند نصف القطر [radiusDp]، لمستطيلات [tileW]×[tileH].
     * عدّاد واحد بيتقاس عليه عدد الشاشات في الشريحة — مش تقدير.
     */
    fun maxAround(radiusDp: Float, tileW: Float, tileH: Float): Int {
        if (radiusDp <= 0f || tileW <= 0f || tileH <= 0f) return 0
        var best = 0
        for (n in 2..12) {
            val p = offsets(n, radiusDp / tileW).map { it.first * tileW to it.second * tileW }
            var clean = true
            for (i in 0 until n) {
                for (j in i + 1 until n) {
                    if (Math.abs(p[i].first - p[j].first) < tileW && Math.abs(p[i].second - p[j].second) < tileH) clean = false
                }
            }
            if (clean) best = n
        }
        return best
    }
}

enum class HomeLayout(
    /** أعمدة المحتوى في الشريحة الواحدة. ١ = عمود واحد (صفوف/بطاقات/خط زمني). */
    val columns: Int,
    /** عدد الشاشات في الصفحة/الشريحة الواحدة — وحدة التقسيم في [homePages]. */
    val pageSize: Int,
    /** ارتفاع البلاطة بالـdp لهذا التخطيط. الشبكة الكبيرة أعلى، والخط الزمني أقصر. */
    val tileDp: Int,
) {
    /** شبكة ٣ أعمدة × ٢ صفوف — الافتراضي، وأكتر تخطيط معلن. */
    GRID_3X2(3, 6, 104),

    /** شبكة عمودين × ٣ صفوف ببلاطات كبيرة — أقل عدد في الصف وبلاطة أعلى. */
    GRID_2X3_LARGE(2, 6, 148),

    /** بنتو: ٣ أعمدة، أول بلاطة في الشريحة بعرض عمودين، والباقي بعرض عمود — ٥ في الشريحة. */
    BENTO(3, 5, 112),

    /** عمود واحد من بطاقات عريضة بعرض الشاشة. */
    WIDE_CARDS(1, 4, 112),

    /** خط زمني رأسي: نقطة وخط لكل عنصر، والمواقيت أول الخط. */
    TIMELINE(1, 5, 72),

    /** بطل الصلاة أول الشاشة (من الرأس) + شريط أفقي بيتسحب لكل الأقسام. */
    HERO_STRIP(4, 8, 88),

    /** صفوف بأيقونة يسار وفاصل — صف واحد لكل شاشة. */
    LIST_ROWS(1, 7, 64),

    /** كاروسيل: صفحات أفقية، كل صفحة شبكة عمودين × ٣ صفوف. */
    CAROUSEL(2, 6, 132),

    /**
     * دائرة مركزية (بلاطة في النص) + بلاطات حولها.
     *
     * [pageSize] هنا **حد آمن لما مفيش عرض مقيس** (٤ حوالين المركز = أضيق شاشة ٣٢٠dp). الشاشة بتحسب
     * العدد الحقيقي من العرض المقيس بـ[HomeRing.pageSize]: ٤ على ٣٢٠dp، ٦ على ٣٦٠dp وطالع.
     * السبع الثابت القديم كان بيخرج بره الشاشة على ٣٦٠dp (٤٥٦dp دايرة في ٣٢٨dp مساحة).
     */
    RADIAL(1, 5, 92),

    /** أقسام قابلة للطي: كل شريحة مجموعة بتتفتح وتتقفل. */
    COLLAPSIBLE(1, 6, 88),

    /**
     * الرئيسية المعتمدة ٢٠٢٦-١٢-١٢: إطار زخرفي بنجمة ثمانية، كارتوش العنوان، مدالية الصلاة القادمة،
     * العدّاد بشريط وماسة، صف المواقيت الستة، ٣ كروت، سطر متابعة القراءة، كارت الموقع والتاريخ.
     */
    ORNATE(1, 6, 96);

    /** بطل الصلاة في أول الشاشة؟ */
    val hero: Boolean get() = this == HERO_STRIP

    /** بيتقسم صفحات بتتسحب أفقي؟ */
    val paged: Boolean get() = this == CAROUSEL

    /** خط رأسي ونقط؟ */
    val timeline: Boolean get() = this == TIMELINE

    /** دائرة مركزية وحولها؟ */
    val ring: Boolean get() = this == RADIAL

    /** أقسام بتتفتح وتتقفل؟ */
    val collapsible: Boolean get() = this == COLLAPSIBLE

    /** التصميم الزخرفي المعتمد (مدالية + إطار)؟ */
    val ornate: Boolean get() = this == ORNATE

    /** بطاقات عريضة بعرض الشاشة؟ */
    val wideCards: Boolean get() = this == WIDE_CARDS

    /** صفوف نظام بفاصل؟ */
    val rows: Boolean get() = this == LIST_ROWS

    /**
     * عدد الأعمدة اللي البلاطة رقم [indexInPage] بتاخده. كل التخطيطات عمود واحد لكل بلاطة،
     * ما عدا البنتو: أول بلاطة في الشريحة بعرض عمودين، عشان «بلاطات بأحجام مختلفة» تبقى حقيقية.
     */
    fun spanOf(indexInPage: Int): Int = if (this == BENTO && indexInPage == 0) 2 else 1

    companion object {
        /**
         * النص اللي السمة بتعلنه ← التخطيط اللي بيترسم.
         *
         * المطابقة على أول جزء من النص بكلمات مميزة، مش على النص كامل: النص فيه تنقّل كمان
         * («شريط سفلي بأيقونات فقط ومؤشر خط»)، وده بيتغيّر من سمة لسمة من غير ما يغيّر تخطيط المحتوى.
         */
        fun of(layout: String): HomeLayout {
            val s = layout.trim()
            fun has(vararg keys: String): Boolean = keys.any { s.contains(it) }
            return when {
                has("مدالية") -> ORNATE
                has("دائرة مركزية") -> RADIAL
                has("كاروسيل") -> CAROUSEL
                has("خط زمني") -> TIMELINE
                has("بطل الصلاة") -> HERO_STRIP
                has("بنتو") -> BENTO
                has("بطاقات عريضة") -> WIDE_CARDS
                // «شبكة ٢×٣» قبل «شبكة ٣×٢»: الاتنين فيهم كلمة شبكة، واللي بيفرّقهم عدد الأعمدة.
                has("شبكة ٢") -> GRID_2X3_LARGE
                has("شبكة ٣") -> GRID_3X2
                has("قائمة صفوف") -> LIST_ROWS
                has("قابلة للطي") -> COLLAPSIBLE
                else -> GRID_3X2
            }
        }

        /** تخطيط السمة من حقلها هى — نقطة النداء الوحيدة للشاشة والتست. */
        fun ofTheme(t: Themes22.Theme22): HomeLayout = of(t.layout)
    }
}

/**
 * توزيع الشاشات على صفحات/شرائح حسب التخطيط — دالة نقية (مش Composable، ومش بتلمس أي حالة).
 *
 * العقد التلاتة اللي `HomeLayoutTest` بيقيسها على كل تخطيط وعلى أحجام ٠ · ١ · ٥ · ٦ · ٧ · ٨٠:
 *  ١. كل شاشة بتظهر **مرة واحدة بالظبط** (مفيش تكرار ومفيش فقد)،
 *  ٢. الترتيب محفوظ زي ما جه،
 *  ٣. كل صفحة غير الأخيرة بارتفاع [HomeLayout.pageSize] بالظبط.
 */
fun homePages(defs: List<ScreenDef>, layout: HomeLayout, pageSize: Int = layout.pageSize): List<List<ScreenDef>> {
    if (defs.isEmpty()) return emptyList()
    return defs.chunked(pageSize.coerceAtLeast(1))
}

/**
 * تقسيم الصفحة الواحدة لصفوف حسب أعمدة التخطيط، مع احترام [HomeLayout.spanOf] في البنتو.
 * نفس العقد: كل عنصر مرة واحدة، والترتيب محفوظ.
 */
fun homeRows(page: List<ScreenDef>, layout: HomeLayout): List<List<ScreenDef>> {
    val out = ArrayList<List<ScreenDef>>()
    var i = 0
    while (i < page.size) {
        val row = ArrayList<ScreenDef>()
        var span = 0
        while (i < page.size && span < layout.columns) {
            row.add(page[i])
            span += layout.spanOf(i)
            i++
        }
        out.add(row)
    }
    return out
}
