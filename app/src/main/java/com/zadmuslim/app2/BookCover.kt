/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * غلاف الكتاب — بيتولّد من بيانات الكتاب نفسها، مفيش صورة ومفيش ملف ومفيش حقوق.
 *
 * المشكلة: المكتبة كانت قايمة صفوف نصّية، فكل الكتب شكلها واحد ومفيش حاجة تعرّفك على الكتاب قبل ما تفتحه.
 * الحل هنا مش صورة محفوظة لكل كتاب (٣١٨ صورة = حجم + حقوق + صيانة)، الحل **دالة**: الكتاب بيدخل، الغلاف بيطلع.
 *
 * ثلاث طبقات، كلها من التوكنز:
 *  ١. [BookCoverArt] — هوية الكتاب: درجة لون من خانة ثابتة، وزخرفة، وموضع للنص. التوزيع بخطوة أولية على
 *     [DesignTokens.COVER_SLOTS] خانة، فمستحيل كتابين ياخدوا نفس الدرجة (والتست بيقيس ده على الكتالوج كله).
 *  ٢. [BookCoverArt.colors] — الألوان: الوضع الفاتح والغامق بيتحسبوا من نفس الدرجة، والحبر بيتأكد تباينه
 *     على أغمق نقطة في التدرّج (BookCoverTest: كل كتاب × الوضعين ≥ [DesignTokens.COVER_INK_MIN_CONTRAST]).
 *  ٣. [BookCover] — الرسم: تدرّج + زخرفة + كعب باليمين عليه علامة التطبيق (النجمة) + النص.
 *
 * مفيش `N.dp` ولا `N.sp` في الملف ده: كل مقاس بيتقرا من [DesignTokens]، زي باقي الشاشات (بوابة
 * handWrittenDpSpDoNotGrow بتقيس ده). مفيش blur: الغلاف سطح مصمت، فمش بياكل من ميزانية التمويه (G30).
 */
object BookCoverArt {

    /** هوية غلاف واحد. [hue] درجة اللون (٠–٣٦٠)، [motif] رقم الزخرفة. */
    class Art(val hue: Float, val motif: Int) {
        /** بصمة الغلاف كنص — بتُستخدم في التست عشان «مفيش غلافين متطابقين» تبقى مقيسة مش موصوفة. */
        val signature: String get() = ar(hue.toInt()) + "-" + motif
    }

    /** ألوان غلاف واحد: تدرّج من [top] لـ[bottom]، والحبر [ink]، ولون الزخرفة والكعب [accent]. */
    class CoverColors(val top: Color, val bottom: Color, val ink: Color, val accent: Color)

    /**
     * غلاف الكتاب رقم [ordinal] في قائمة مرتّبة ثابتة.
     *
     * الدرجة = ٣٦٠ × ((ordinal × ١٩٧) mod ٥١٢) ÷ ٥١٢. الخطوة ١٩٧ أولية مع ٥١٢، فالضرب بيدوّر على الخانات
     * بلا تكرار: كتابين مختلفين = خانتين مختلفتين = درجتين مختلفتين. وفي نفس الوقت كل كتابين متجاورين
     * في القايمة بينهم ~١٣٨°، فالكتب المتجاورة في الشبكة مش متشابهة.
     */
    fun of(ordinal: Int): Art {
        val slot = ((ordinal.toLong() * DesignTokens.COVER_STRIDE) % DesignTokens.COVER_SLOTS).toInt()
        val hue = 360f * slot.toFloat() / DesignTokens.COVER_SLOTS.toFloat()
        return Art(hue, ordinal % DesignTokens.COVER_MOTIFS)
    }

    /**
     * هوية كل كتاب في المكتبة، مرتّبة بمفتاح الكتاب (مش بترتيب الشاشة) عشان الغلاف يفضل هو هو مهما
     * اترتّبت القوائم. المفتاح بيتخزّن مع الغلاف في `Map`، والبحث بمفتاح الكتاب.
     */
    fun assign(books: List<OiBook>): Map<String, Art> {
        val sorted = books.sortedBy { it.key }
        val out = LinkedHashMap<String, Art>(sorted.size * 2)
        for (i in sorted.indices) out[sorted[i].key] = of(i)
        return out
    }

    /** ألوان الغلاف في الوضع الفاتح أو الغامق — نفس الدرجة، أرضية وحبر مختلفين. */
    fun colors(a: Art, dark: Boolean): CoverColors {
        val top = if (dark) DesignTokens.COVER_DARK_TOP else DesignTokens.COVER_LIGHT_TOP
        val bottom = if (dark) DesignTokens.COVER_DARK_BOTTOM else DesignTokens.COVER_LIGHT_BOTTOM
        val ink = if (dark) DesignTokens.COVER_DARK_INK else DesignTokens.COVER_LIGHT_INK
        val accent = if (dark) DesignTokens.COVER_DARK_ACCENT else DesignTokens.COVER_LIGHT_ACCENT
        return CoverColors(
            top = hsl(a.hue, top[0], top[1]),
            bottom = hsl(a.hue, bottom[0], bottom[1]),
            ink = hsl(a.hue, ink[0], ink[1]),
            accent = hsl(a.hue, accent[0], accent[1]),
        )
    }

    /**
     * المؤلف من بيانات الكتاب نفسها: سطر الرخصة بيبدأ بـ«<اسم الكتاب> - <المؤلف> (ت …هـ) والنص …».
     * «مؤلف الكتاب» نص بديل في المصدر مش اسم، فمايتعرضش على الغلاف.
     */
    fun authorOf(b: OiBook): String {
        val end = b.lic.indexOf(" والنص")
        val head = if (end > 0) b.lic.substring(0, end) else b.lic
        val dash = head.lastIndexOf(" - ")
        if (dash < 0) return ""
        val raw = head.substring(dash + 3).replace(Regex("\\(ت[^)]*\\)"), "").trim()
        return if (raw == "مؤلف الكتاب" || raw.length < 3) "" else raw
    }

    /** سنة الوفاة زي ما هي في الفهرس: «(ت ٧٧٤هـ)» ← «ت ٧٧٤هـ». فاضية لو الفهرس مش ذاكرها. */
    fun yearsOf(b: OiBook): String {
        val m = Regex("\\(ت\\s*([^)]*)\\)").find(b.note) ?: Regex("\\(ت\\s*([^)]*)\\)").find(b.lic)
        // المصدر بيكتب «1182 هـ» بمسافة في بعض الصفوف و«1376هـ» في غيرها — الشكل واحد على الغلاف.
        return if (m == null) "" else "توفي " + ar(m.groupValues[1].trim()).replace(Regex("\\s+هـ"), "هـ")
    }

    /** سطر الغلاف الثاني: المؤلف وسنة الوفاة، وواحد بس لو التاني ناقص. */
    fun bylineOf(b: OiBook): String {
        val a = authorOf(b)
        val y = yearsOf(b)
        return when {
            a.isNotEmpty() && y.isNotEmpty() -> a + " · " + y
            a.isNotEmpty() -> a
            else -> y
        }
    }

    /** HSL ← Color. التشبع والإضاءة من التوكنز، والدرجة من هوية الكتاب. */
    fun hsl(h: Float, s: Float, l: Float): Color {
        val hh = ((h % 360f) + 360f) % 360f
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((hh / 60f) % 2f - 1f))
        val m = l - c / 2f
        val r: Float; val g: Float; val b: Float
        when {
            hh < 60f -> { r = c; g = x; b = 0f }
            hh < 120f -> { r = x; g = c; b = 0f }
            hh < 180f -> { r = 0f; g = c; b = x }
            hh < 240f -> { r = 0f; g = x; b = c }
            hh < 300f -> { r = x; g = 0f; b = c }
            else -> { r = c; g = 0f; b = x }
        }
        return Color(r + m, g + m, b + m)
    }

    /** إضاءة نسبية (WCAG) — بتُستخدم لقياس التباين، مش للرسم. */
    fun luminance(c: Color): Float {
        fun lin(v: Float): Float = if (v <= 0.03928f) v / 12.92f else ((v + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
        return 0.2126f * lin(c.red) + 0.7152f * lin(c.green) + 0.0722f * lin(c.blue)
    }

    /** نسبة التباين بين لونين (١:١ ← ٢١:١). */
    fun contrast(a: Color, b: Color): Float {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
    }
}

/** نجمة ثمانية — علامة التطبيق نفسها (أيقونته نجمة) وزخرفة الغلاف. */
private fun DrawScope.drawZadStar(center: Offset, radius: Float, color: Color, strokePx: Float) {
    val p = Path()
    for (k in 0 until 16) {
        val r = if (k % 2 == 0) radius else radius * 0.45f
        val a = Math.PI * k / 8.0 - Math.PI / 2.0
        val x = center.x + (r * cos(a)).toFloat()
        val y = center.y + (r * sin(a)).toFloat()
        if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, color, style = Stroke(strokePx))
}

/**
 * الزخرفة: ست أشكال هندسية إسلامية، كلها خطوط — بتترسم بالكود على مقاس الغلاف، فمفيش صور ولا أصول.
 * الشكل بيتختار من هوية الكتاب ([BookCoverArt.Art.motif])، وبيترسم بنفس اللون على كل المقاسات.
 */
private fun DrawScope.drawCoverMotif(index: Int, color: Color) {
    val w = size.width
    val h = size.height
    val idx = index % DesignTokens.COVER_MOTIFS
    // كل شكل بياخد سُمكه من جدول الوزن، عشان الستة يطلعوا بنفس الثقل البصري.
    val sw = dpx(DesignTokens.COVER_MOTIF_STROKE_DP).toPx() * DesignTokens.COVER_MOTIF_WEIGHT.getOrElse(idx) { 1f }
    when (idx) {
        0 -> {
            /* نجوم على شبكة ٣×٥. */
            val cols = 4
            val rows = 6
            val cw = w / cols
            val ch = h / rows
            for (r in 0 until rows) for (c in 0 until cols) {
                drawZadStar(Offset(cw * (c + 0.5f), ch * (r + 0.5f)), minOf(cw, ch) * 0.26f, color, sw)
            }
        }
        1 -> {
            /* أقواس متراكبة من فوق — قوس المحراب. */
            for (k in 1..4) {
                val inset = w * 0.11f * k
                val side = w - inset * 2f
                if (side <= 0f) continue
                drawArc(
                    color = color, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                    topLeft = Offset(inset, h * 0.86f - side), size = Size(side, side), style = Stroke(sw),
                )
            }
        }
        2 -> {
            /* أشرطة زجزاج أفقية. */
            var y = h * 0.10f
            val step = w / 6f
            while (y < h) {
                val p = Path()
                p.moveTo(0f, y)
                var x = 0f
                var up = true
                while (x < w) {
                    x += step
                    p.lineTo(minOf(x, w), y + if (up) -h * 0.022f else h * 0.022f)
                    up = !up
                }
                drawPath(p, color, style = Stroke(sw))
                y += h * 0.095f
            }
        }
        3 -> {
            /* معينات متشابكة — خطوط ٤٥°. */
            val step = w / 2.5f
            var x = -h
            while (x < w + h) {
                drawLine(color, Offset(x, 0f), Offset(x + h, h), strokeWidth = sw)
                drawLine(color, Offset(x, h), Offset(x + h, 0f), strokeWidth = sw)
                x += step
            }
        }
        4 -> {
            /* إطارات متداخلة — إطار جوه إطار، بيفضل برّه منطقة النص. */
            for (k in 1..3) {
                val inset = w * 0.09f * k
                if (w - inset * 2f <= 0f || h - inset * 2f <= 0f) continue
                drawRect(
                    color = color,
                    topLeft = Offset(inset, inset),
                    size = Size(w - inset * 2f, h - inset * 2f),
                    style = Stroke(sw),
                )
            }
        }
        else -> {
            /* شبكة نقط. */
            val step = w / 6f
            var y = step * 0.5f
            while (y < h) {
                var x = step * 0.5f
                while (x < w) {
                    drawCircle(color, radius = sw * DesignTokens.COVER_DOT_RADIUS_X, center = Offset(x, y))
                    x += step
                }
                y += step
            }
        }
    }
}

/** كعب الكتاب على اليمين (اتجاه عربي) وعليه علامة التطبيق — النجمة — قرب الأرض. */
private fun DrawScope.drawCoverSpine(accent: Color, ink: Color) {
    val w = size.width
    val h = size.height
    val sw = w * DesignTokens.COVER_SPINE_FRAC
    drawRect(color = accent.copy(alpha = DesignTokens.COVER_MOTIF_ALPHA), topLeft = Offset(w - sw, 0f), size = Size(sw, h))
    // علامة التطبيق: النجمة في وسط الكعب أفقيًا، ونفس حبر الغلاف — عنصر مقصود مش زخرفة سايبة.
    drawZadStar(Offset(w - sw * 0.5f, h * 0.90f), sw * 0.34f, ink, dpx(DesignTokens.COVER_MOTIF_STROKE_DP).toPx())
}

/**
 * غلاف كتاب واحد.
 *
 * [big] = الغلاف المكبّر (صفحة الكتاب): عنوان أكبر وأربع سطور بدل تلات. كل المقاسات نسب من عرض الغلاف
 * ([DesignTokens.COVER_PAD_FRAC] و[DesignTokens.COVER_SPINE_FRAC])، فالغلاف صح على أى مقاس وأى شبكة.
 */
@Composable
fun BookCover(
    book: OiBook,
    art: BookCoverArt.Art,
    catTitle: String,
    d: ZadIdentity.Direction,
    dark: Boolean,
    modifier: Modifier = Modifier,
    big: Boolean = false,
    tag: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = remember(art, dark) { BookCoverArt.colors(art, dark) }
    val author = remember(book) { BookCoverArt.authorOf(book) }
    val years = remember(book) { BookCoverArt.yearsOf(book) }
    val shape = RoundedCornerShape(dpx(DesignTokens.COVER_RADIUS_DP.toFloat()))
    val clickable = if (onClick == null) Modifier else Modifier.zadClickable { onClick() }
    val tagged = if (tag == null) Modifier else Modifier.testTag(tag)
    BoxWithConstraints(
        modifier
            .aspectRatio(DesignTokens.COVER_ASPECT)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(colors.top, colors.bottom)))
            .then(clickable)
            .then(tagged)
    ) {
        val wDp = maxWidth.value
        val padStart = wDp * DesignTokens.COVER_PAD_FRAC
        val padEnd = wDp * (DesignTokens.COVER_PAD_FRAC + DesignTokens.COVER_SPINE_FRAC)
        val padV = wDp * DesignTokens.COVER_PAD_FRAC
        Canvas(Modifier.fillMaxSize()) {
            // الزخرفة بتخف على المقاس الصغير: على ١٤٨dp نفس النقشة بتتحول بقع لو قوتها ثابتة.
            val fade = (size.width / dpx(DesignTokens.COVER_MOTIF_FULL_W_DP).toPx()).coerceIn(0.35f, 1f)
            // الزخرفة بتترسم جوّه منطقة ما قبل الكعب بس: الكعب بيطلى بعدها، فنجمة كانت بتتقص عند حرفه.
            val spinePx = size.width * DesignTokens.COVER_SPINE_FRAC
            clipRect(0f, 0f, size.width - spinePx, size.height) {
                drawCoverMotif(
                    art.motif,
                    colors.accent.copy(
                        alpha = (if (dark) DesignTokens.COVER_MOTIF_ALPHA_DARK else DesignTokens.COVER_MOTIF_ALPHA) * fade,
                    ),
                )
            }
            drawCoverSpine(colors.accent, colors.ink)
            drawRect(
                color = colors.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                style = Stroke(dpx(DesignTokens.COVER_RIM_DP).toPx()),
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = dpx(padStart), end = dpx(padEnd), top = dpx(padV), bottom = dpx(padV)),
        ) {
            // السطر العلوي = المؤلف. سطر القسم كان بيتكرر على كل كتب التصنيف الواحد، فمكانه ضايع:
            // المؤلف هو اللي بيفرّق كتاب عن كتاب في نفس القسم.
            if (author.isNotEmpty()) ZadType(
                text = author,
                role = ZadIdentity.Role.CAPTION,
                d = d,
                color = colors.ink,
                maxLines = 1,
            )
            ZadType(
                text = book.name,
                role = if (big) ZadIdentity.Role.TITLE
                else if (book.name.length > DesignTokens.COVER_LONG_TITLE_CHARS) ZadIdentity.Role.CAPTION
                else ZadIdentity.Role.LABEL,
                d = d,
                color = colors.ink,
                maxLines = if (big) DesignTokens.COVER_TITLE_LINES_BIG else DesignTokens.COVER_TITLE_LINES,
                modifier = Modifier.padding(top = dpx(ZadIdentity.space(0))),
            )
            // الفاصل بعرض كتلة النص كلها وبحبر الغلاف: تباينه هو تباين النص على أى سمة،
            // مش لون زخرفة بيقرب من الأرضية في غلاف ويبعد في غلاف تاني.
            Spacer(
                Modifier
                    .padding(vertical = dpx(ZadIdentity.space(1)))
                    .fillMaxWidth()
                    .height(dpx(DesignTokens.COVER_RIM_DP))
                    .background(colors.ink)
            )
            // المساحة الحرة بين العنوان والسنة: هي اللي بتمنع «٥٥٪ من الغلاف فاضي».
            Spacer(Modifier.weight(1f))
            if (years.isNotEmpty()) ZadType(
                text = years,
                role = ZadIdentity.Role.CAPTION,
                d = d,
                color = colors.ink,
                maxLines = 1,
            )
        }
    }
}

/**
 * شبكة أغطية الكتب — عمودين على شاشة عادية، وأكتر على شاشة أعرض، والعدد بيتحسب من
 * [DesignTokens.COVER_MIN_W_DP] مش مكتوب. الغلاف الأول في كل صف بياخد عرض متساوي مع اللي جنبه،
 * والصف الأخير الناقص بيتكمّل بفراغات بنفس الوزن عشان الأغطية تفضل متراصة.
 *
 * [onOpen] بياخد رقم الكتاب في القايمة (نفس اللي التاج بيستخدمه) والكتاب نفسه، و[tagOf] بيدي تاج كل غلاف
 * عشان العقد القديم (`<tag>_book_<i>` و`<tag>_need_<i>`) يفضل زي ما هو والتستات ما تتكسرش.
 */
@Composable
fun BookCoversGrid(
    books: List<OiBook>,
    art: Map<String, BookCoverArt.Art>,
    catTitleOf: (String) -> String,
    d: ZadIdentity.Direction,
    dark: Boolean,
    tagOf: (Int, OiBook) -> String,
    onOpen: (Int, OiBook) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cols = (maxWidth.value / DesignTokens.COVER_MIN_W_DP).toInt().coerceIn(1, 4)
        val rows = (books.size + cols - 1) / cols
        val gap = dpx(ZadIdentity.space(DesignTokens.COVER_GRID_GAP_STEP))
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = dockReserve()),
        ) {
            items(count = rows, key = { r -> "cover_row_" + r }) { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = dpx(ZadIdentity.space(1)))) {
                    for (c in 0 until cols) {
                        val i = r * cols + c
                        val b = books.getOrNull(i)
                        if (b == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val a = art[b.key] ?: BookCoverArt.of(i)
                            BookCover(
                                book = b,
                                art = a,
                                catTitle = catTitleOf(b.cat),
                                d = d,
                                dark = dark,
                                modifier = Modifier.weight(1f),
                                tag = tagOf(i, b),
                                onClick = { onOpen(i, b) },
                            )
                        }
                        if (c < cols - 1) Spacer(Modifier.width(gap))
                    }
                }
            }
        }
    }
}
