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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * غلاف الكتاب — بيتولّد من بيانات الكتاب، مفيش صورة ومفيش ملف ومفيش حقوق.
 *
 * الشكل من أربع طبقات، كلها من التوكنز:
 *  ١. **لون العلم** ([Ilm]): التفسير أخضر، الحديث بني نحاسي، الفقه كحلي… فالغلاف بيقول نوع الكتاب
 *     قبل ما تقرا حرف. اللون من التصنيف مش من ترتيب الكتاب في القايمة.
 *  ٢. **إطار ذهبي مزدوج + قوس في الأربع أركان** — زي صفحة المصحف، على ورقة لون مسطح ناعم.
 *  ٣. **كعب الكتاب** على اليمين بلون العلم وخط ذهبي على حرفه.
 *  ٤. **هرمية النص**: العنوان بطل، المؤلف تحته بخط ذهبي فاصل، وشيب العلم في الوسط، وسنة الوفاة صغيرة
 *     فوق الحد السفلي. (الميدالية اللي كانت في الوسط اتشالت: زخرفة مالهاش وظيفة بتبان فراغ —
 *     الشيب بيقول معلومة في نفس المكان.)
 *
 * مفيش `N.dp` ولا `N.sp` هنا: كل مقاس من [DesignTokens] (بوابة handWrittenDpSpDoNotGrow بتقيس ده).
 * مفيش blur: الغلاف سطح مصمت، فمش بياكل من ميزانية التمويه (G30).
 */
object BookCoverArt {

    /** علم واحد: اسمه في الفهرس، اسمه على الشيب، ودرجة لونه. */
    class Ilm(val id: String, val chip: String, val hue: Float)

    /** جدول العلوم. التصنيفات اللي بتشترك في علم واحد (سيرة وتاريخ · تزكية وابن القيم) بتاخد نفس اللون. */
    private val ILM: List<Ilm> = listOf(
        Ilm("tafsir", "تفسير", DesignTokens.COVER_HUE_TAFSIR),
        Ilm("sunna", "حديث", DesignTokens.COVER_HUE_HADITH),
        Ilm("fiqh", "فقه", DesignTokens.COVER_HUE_FIQH),
        Ilm("aqida", "عقيدة", DesignTokens.COVER_HUE_AQIDA),
        Ilm("sira", "سيرة وتاريخ", DesignTokens.COVER_HUE_SIRA),
        Ilm("hist", "سيرة وتاريخ", DesignTokens.COVER_HUE_SIRA),
        Ilm("soul", "رقائق", DesignTokens.COVER_HUE_RAQAIQ),
        Ilm("ibnqy", "رقائق", DesignTokens.COVER_HUE_RAQAIQ),
        Ilm("lugha", "لغة", DesignTokens.COVER_HUE_LUGHA),
        Ilm("adab", "أدب", DesignTokens.COVER_HUE_ADAB),
        Ilm("tajwid", "تجويد", DesignTokens.COVER_HUE_TAJWID),
        Ilm("tibb", "طب", DesignTokens.COVER_HUE_TIBB),
        Ilm("legacy", "متن", DesignTokens.COVER_HUE_MATN),
    )

    /** علم التصنيف، ولو التصنيف مش في الجدول: متن (الذهبي القديم) — مش لون عشوائي. */
    fun ilmOf(cat: String): Ilm = ILM.firstOrNull { it.id == cat } ?: ILM.last()

    /**
     * غلاف كتاب: علمه وعنوانه ودرجته وزخرفته. البصمة = العلم + العنوان، وده اللي بيتقاس في
     * BookCoverTest. الدرجة والزخرفة مش في البصمة عمدًا: الكتابين متمايزين بالعنوان أصلًا،
     * والدرجة والزخرفة وظيفتهم إن العين تفرّق بينهم قبل ما تقرا.
     */
    class Art(val ilm: Ilm, val title: String, val tone: Int = 0, val orna: Int = 0) {
        val signature: String get() = ilm.id + "-" + title
    }

    /** ألوان غلاف واحد: ورقة، حبر، كعب، وذهب. */
    class CoverColors(val page: Color, val ink: Color, val spine: Color, val gold: Color, val chip: Color)

    /** هوية كل كتاب في المكتبة، بمفتاح الكتاب. */
    fun assign(books: List<OiBook>): Map<String, Art> {
        val out = LinkedHashMap<String, Art>(books.size * 2)
        val slots = DesignTokens.COVER_TONE_STEPS * DesignTokens.COVER_ORNAMENTS
        // مجموعة الدرجة: soul+ibnqy (٢٩٢) وhist+sira (٣٥٠) بيتشاركوا اللون، فالخانات بتتوزّع عليهم مع بعض.
        val byHue = LinkedHashMap<Float, MutableList<OiBook>>()
        for (b in books) byHue.getOrPut(ilmOf(b.cat).hue) { ArrayList() }.add(b)
        for ((_, group) in byHue) {
            // الترتيب أبجدي مش ترتيب الإضافة، والخانة من هاش المفتاح مع أوّل خانة فاضية:
            // صفر تصادم، وكتاب جديد بياخد خانة فاضية من غير ما يحرّك حد (مقيس: ٠ تغيير مقابل ٣٢).
            val taken = HashMap<Int, String>()
            for (b in group.sortedBy { it.key }) {
                var s = (b.key.hashCode() and 0x7fffffff) % slots
                var guard = 0
                while (taken.containsKey(s) && guard < slots) { s = (s + 1) % slots; guard++ }
                taken[s] = b.key
                out[b.key] = Art(
                    ilmOf(b.cat), b.name,
                    tone = DesignTokens.COVER_TONE_ORDER[s % DesignTokens.COVER_TONE_ORDER.size],
                    orna = (s / DesignTokens.COVER_TONE_ORDER.size) % DesignTokens.COVER_ORNAMENTS,
                )
            }
        }
        return out
    }

    /** ألوان الغلاف في الوضع الفاتح أو الغامق: نفس العلم، ورق وحبر بيتقلبوا. */
    fun colors(a: Art, dark: Boolean): CoverColors {
        val t = a.tone.coerceIn(0, DesignTokens.COVER_TONE_STEPS - 1)
        // الدرجة بتلفّ حوالين درجة العلم (±) وبتحرّك التشبع والإضاءة على سلّم واحد — عيلة واحدة.
        val h = a.ilm.hue + DesignTokens.COVER_TONE_HUE_STEP * (t - (DesignTokens.COVER_TONE_STEPS - 1) / 2f)
        val toneS = if (dark) DesignTokens.COVER_TONE_DARK_S else DesignTokens.COVER_TONE_S
        val toneL = if (dark) DesignTokens.COVER_TONE_DARK_L else DesignTokens.COVER_TONE_L
        val pageC = hsl(h, toneS[t], toneL[t])
        val spineC = hsl(h, 0.60f, if (dark) 0.52f + 0.01f * t else 0.26f + 0.02f * t)
        val ink = if (dark) DesignTokens.COVER_DARK_INK else DesignTokens.COVER_LIGHT_INK
        val gold = if (dark) DesignTokens.COVER_DARK_GOLD else DesignTokens.COVER_LIGHT_GOLD
        val chip = if (dark) DesignTokens.COVER_DARK_CHIP else DesignTokens.COVER_LIGHT_CHIP
        return CoverColors(
            page = pageC,
            ink = hsl(h, ink[0], ink[1]),
            spine = spineC,
            gold = hsl(DesignTokens.COVER_GOLD_HUE, gold[0], gold[1]),
            chip = hsl(h, chip[0], chip[1]),
        )
    }

    /**
     * المؤلف من بيانات الكتاب نفسها: سطر الرخصة بيبدأ بـ«<اسم الكتاب> - <المؤلف> (ت …هـ) والنص …».
     * «مؤلف الكتاب» نص بديل في المصدر مش اسم، فمايتعرضش على الغلاف.
     */
    fun authorOf(b: OiBook): String =
        authorFromLic(b.lic).ifEmpty { authorFromNote(b.note) }.ifEmpty { authorFromTitle(b) }

    /**
     * المؤلف من الرخصة، بأربع صيغ في الفهرس: «<الكتاب> - <الاسم> (ت …)» · «…؛ المؤلف: <الاسم> (ت …)» ·
     * «<الاسم> (ت …) والنص…» · «<الكتاب> (ت …): <الاسم>». وغير الأربعة دول مفيش اسم، فبيفضل فاضي —
     * مفيش اسم بيتخترع ولا بيتقرا من اسم ملف المصدر.
     */
    private fun authorFromLic(lic: String): String {
        var head = lic.substringBefore(" والنص").substringBefore("، والنص")
        val tag = head.indexOf("المؤلف:")
        if (tag >= 0) {
            head = head.substring(tag + "المؤلف:".length)
        } else {
            val dash = head.lastIndexOf(" - ")
            if (dash >= 0) head = head.substring(dash + 3)
        }
        return nameOrEmpty(head.replace(Regex("\\(ت[^)]*\\)"), ""))
    }

    /**
     * الاسم من الهامش لما الرخصة تسيبه بديل: «الآجري (ت 360هـ)» · «(ت 852هـ) ابن حجر» ·
     * «تفسير البغوي — الحسين بن مسعود الفراء (ت 516هـ)» (الاسم بعد الشرطة).
     */
    private fun authorFromNote(note: String): String {
        Regex("^\\(ت[^)]*\\)\\s*(.+)$").find(note)?.let { return nameOrEmpty(it.groupValues[1]) }
        val before = Regex("^(.*?)\\(ت[^)]*\\)").find(note)?.groupValues?.get(1).orEmpty()
        if (before.isBlank()) return ""
        return nameOrEmpty(before.trim().substringAfterLast(" — "))
    }

    /**
     * بيتشال الشرح اللي حوالين الاسم، و«مؤلف الكتاب» نص بديل في المصدر مش اسم.
     * سقف خمس كلمات وأربعين حرفًا: اللي أطول من كده نَسَب كامل مش سطر مؤلف على غلاف.
     */
    private fun nameOrEmpty(raw: String): String {
        var s = raw.trim().trimStart(':').trim().trimEnd('،', '؛', ' ')
        for (sep in listOf(" — ", " · ", "؛", "،")) {
            val i = s.indexOf(sep)
            if (i > 0) s = s.substring(0, i).trim()
        }
        // نَسَب طويل («محمد بن حبان بن أحمد بن حبان…»): أول مقطعين هو الاسم المتعارف عليه،
        // والاسم الكامل بيفضل في الفهرس زي ما هو (BookCoverTest بيتحقق منه).
        Regex("^(\\S+ بن \\S+)").find(s)?.let { if (s.split(" ").size > 5) s = it.groupValues[1] }
        val words = s.split(" ").count { it.isNotEmpty() }
        return if (s == "مؤلف الكتاب" || s == "المؤلف" || s.length < 3 || s.length > 40 || words > 5) "" else s
    }

    /** أنواع كتب في عنوانها اسم مؤلفها: «سنن <الاسم>» · «موطأ <الاسم>». قايمة مقفولة، مش تخمين من أي عنوان. */
    private val titlePrefixes = listOf("سنن الإمام ", "موطأ الإمام ", "سنن ", "موطأ ")

    private fun stripTitlePrefix(s: String): String? {
        val p = titlePrefixes.firstOrNull { s.startsWith(it) } ?: return null
        var t = s.substring(p.length).trim()
        for (sep in listOf(" · ", " — ", "برواية", "،", "؛", "(", ":")) {
            val i = t.indexOf(sep)
            if (i > 0) t = t.substring(0, i).trim()
        }
        return t
    }

    /**
     * آخر ملجأ: الاسم من العنوان بالحرف، بلا زيادة. ولو العنوان جايب نَسَب («مالك بن أنس») بناخد
     * عنوان الكتاب نفسه («موطأ الإمام مالك» ← «مالك»)، لأن النَّسَب مش الاسم المتعارف عليه على غلاف.
     */
    private fun authorFromTitle(b: OiBook): String {
        val fromNote = stripTitlePrefix(b.note)
        if (fromNote != null && !fromNote.contains(" بن ") && fromNote.length in 3..40) return fromNote
        val fromName = stripTitlePrefix(b.name) ?: return ""
        return if (fromName.length in 3..40) fromName else ""
    }

    /** سنة الوفاة زي ما هي في الفهرس: «(ت ١١٨٢ هـ)» ← «توفي ١١٨٢هـ». فاضية لو الفهرس مش ذاكرها. */
    fun yearsOf(b: OiBook): String {
        // الرقم لازم ييجي بعد «ت» مباشرة: «(تحقق ١٠ ديسمبر ٢٠٢٦)» تاريخ تحقق مش سنة وفاة.
        val re = Regex("\\(ت\\s*([0-9٠-٩][^)]*)\\)")
        val m = re.find(b.note) ?: re.find(b.lic)
        if (m == null) return ""
        val digits = ar(m.groupValues[1].trim()).replace(Regex("\\s+هـ"), "هـ")
        return "توفي " + digits
    }

    /** HSL ← Color. التشبع والإضاءة من التوكنز، والدرجة من العلم. */
    fun hsl(h: Float, s: Float, l: Float): Color {
        val hh = ((h % 360f) + 360f) % 360f
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((hh / 60f) % 2f - 1f))
        val m = l - c / 2f
        val r: Float
        val g: Float
        val b: Float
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

/** قوس ركن واحد: ربع دايرة بيفتح ناحية جوّه الغلاف. */
private fun DrawScope.drawCoverCorner(cx: Float, cy: Float, r: Float, sx: Float, sy: Float, color: Color, strokePx: Float) {
    val start = when {
        sx > 0f && sy > 0f -> 180f
        sx < 0f && sy > 0f -> 270f
        sx > 0f -> 90f
        else -> 0f
    }
    drawArc(
        color = color, startAngle = start, sweepAngle = 90f, useCenter = false,
        topLeft = Offset(cx - r, cy - r), size = Size(r * 2f, r * 2f), style = Stroke(strokePx),
    )
}

/**
 * زخرفة الغلاف: نمط من [DesignTokens.COVER_ORNAMENTS] في شريط الرأس وشريط الذيل بس.
 * الحدود من التوكنز (فوق العنوان وتحت السنة) — الزخرفة مبتقربش من النص، لأن العنوان أهم منها.
 */
private fun DrawScope.drawCoverOrnament(orna: Int, gold: Color, strokePx: Float, spineW: Float, inset: Float) {
    val w = size.width
    val h = size.height
    val x0 = inset
    val x1 = w - spineW - inset * 0.6f
    if (x1 <= x0) return
    val paint = gold.copy(alpha = DesignTokens.COVER_ORNA_ALPHA)
    val bands = listOf(
        h * DesignTokens.COVER_ORNA_TOP0 to h * DesignTokens.COVER_ORNA_TOP1,
        h * DesignTokens.COVER_ORNA_BOT0 to h * DesignTokens.COVER_ORNA_BOT1,
    )
    val step = (x1 - x0) / 9f
    for ((ya, yb) in bands) {
        val cy = (ya + yb) / 2f
        val q = (yb - ya) * 0.45f
        when (orna % DesignTokens.COVER_ORNAMENTS) {
            0 -> { // خطوط رأسية
                var x = x0
                while (x <= x1) { drawLine(paint, Offset(x, ya), Offset(x, yb), strokePx); x += step }
            }
            1 -> { // زجزاج
                val path = Path()
                var x = x0
                var up = true
                path.moveTo(x, if (up) ya else yb)
                while (x <= x1) {
                    path.lineTo(x, if (up) ya else yb)
                    up = !up
                    x += step
                }
                drawPath(path, paint, style = Stroke(strokePx))
            }
            2 -> { // نقط
                var x = x0
                while (x <= x1) { drawCircle(paint, radius = strokePx * 1.6f, center = Offset(x, cy)); x += step }
            }
            3 -> { // معينات
                var x = x0
                while (x <= x1) {
                    val path = Path()
                    path.moveTo(x, cy - q); path.lineTo(x + q, cy); path.lineTo(x, cy + q); path.lineTo(x - q, cy)
                    path.close()
                    drawPath(path, paint, style = Stroke(strokePx))
                    x += step * 1.2f
                }
            }
            4 -> { // متقاطع
                drawLine(paint, Offset(x0, yb), Offset(x1, ya), strokePx)
                drawLine(paint, Offset(x0, ya), Offset(x1, yb), strokePx)
            }
            5 -> { // ضلع مزدوج
                var x = x0
                while (x <= x1) {
                    drawLine(paint, Offset(x, ya), Offset(x + step * 0.5f, yb), strokePx)
                    drawLine(paint, Offset(x + step * 0.5f, ya), Offset(x, yb), strokePx)
                    x += step
                }
            }
            6 -> { // إطار مزدوج
                drawRect(paint, Offset(x0, ya), Size(x1 - x0, yb - ya), style = Stroke(strokePx))
                drawRect(paint, Offset(x0 + step * 0.3f, ya + q * 0.4f), Size(x1 - x0 - step * 0.6f, (yb - ya) - q * 0.8f), style = Stroke(strokePx))
            }
            else -> { // مثلثات
                var x = x0
                while (x <= x1) {
                    val path = Path()
                    path.moveTo(x, cy); path.lineTo(x + step * 0.35f, ya); path.lineTo(x + step * 0.7f, cy)
                    drawPath(path, paint, style = Stroke(strokePx))
                    val path2 = Path()
                    path2.moveTo(x, cy); path2.lineTo(x + step * 0.35f, yb); path2.lineTo(x + step * 0.7f, cy)
                    drawPath(path2, paint, style = Stroke(strokePx))
                    x += step * 0.9f
                }
            }
        }
    }
}

/**
 * الإطار الذهبي المزدوج + قوس في الأربع أركان + الكعب. بيترسم كله في طبقة واحدة تحت النص،
 * فمفيش زخرفة بتعدّي من ورا الكلام (ده كان عيب مقيس في الدورة الأولى).
 */
private fun DrawScope.drawCoverFrame(spine: Color, gold: Color, strokePx: Float) {
    val w = size.width
    val h = size.height
    val spineW = w * DesignTokens.COVER_SPINE_FRAC
    // الكعب على اليمين (اتجاه عربي)
    drawRect(color = spine, topLeft = Offset(w - spineW, 0f), size = Size(spineW, h))
    drawLine(
        color = gold.copy(alpha = DesignTokens.COVER_GOLD_LINE_ALPHA),
        start = Offset(w - spineW, 0f), end = Offset(w - spineW, h), strokeWidth = strokePx,
    )
    // إطار مزدوج
    val f1 = w * DesignTokens.COVER_FRAME_FRAC
    val f2 = w * DesignTokens.COVER_FRAME2_FRAC
    drawRect(color = gold.copy(alpha = DesignTokens.COVER_GOLD_FRAME_ALPHA), topLeft = Offset(f1, f1), size = Size(w - f1 * 2f, h - f1 * 2f), style = Stroke(strokePx))
    drawRect(color = gold.copy(alpha = DesignTokens.COVER_GOLD_INNER_ALPHA), topLeft = Offset(f2, f2), size = Size(w - f2 * 2f, h - f2 * 2f), style = Stroke(strokePx))
    // قوس في كل ركن، جوّه الإطار
    val r = w * DesignTokens.COVER_CORNER_FRAC
    drawCoverCorner(f1 + r, f1 + r, r, 1f, 1f, gold.copy(alpha = DesignTokens.COVER_GOLD_CORNER_ALPHA), strokePx)
    drawCoverCorner(w - f1 - r, f1 + r, r, -1f, 1f, gold.copy(alpha = DesignTokens.COVER_GOLD_CORNER_ALPHA), strokePx)
    drawCoverCorner(f1 + r, h - f1 - r, r, 1f, -1f, gold.copy(alpha = DesignTokens.COVER_GOLD_CORNER_ALPHA), strokePx)
    drawCoverCorner(w - f1 - r, h - f1 - r, r, -1f, -1f, gold.copy(alpha = DesignTokens.COVER_GOLD_CORNER_ALPHA), strokePx)
}

/**
 * غلاف كتاب واحد.
 *
 * [big] = الغلاف المكبّر (صفحة الكتاب). الغلاف اللي عرضه أصغر من [DesignTokens.COVER_COMPACT_MAX_DP]
 * بيدخل وضعًا مصغّرًا: أول كلمة من العنوان بحجم مقروء + لون العلم + الإطار، لأن النص الصغير على ٤٨dp بيبقى نقط.
 */
@Composable
fun BookCover(
    book: OiBook,
    art: BookCoverArt.Art,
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
            .background(colors.page)
            .then(clickable)
            .then(tagged)
    ) {
        val wDp = maxWidth.value
        val compact = wDp < DesignTokens.COVER_COMPACT_MAX_DP
        val strokePx = with(LocalDensity.current) { dpx(DesignTokens.COVER_RIM_DP).toPx() }
        Canvas(Modifier.fillMaxSize()) {
            drawCoverFrame(colors.spine, colors.gold, strokePx)
            // الزخرفة في شريطي الرأس والذيل، فوق الإطار ومش على منطقة النص.
            drawCoverOrnament(
                orna = art.orna,
                gold = colors.gold,
                strokePx = strokePx,
                spineW = size.width * DesignTokens.COVER_SPINE_FRAC,
                inset = size.width * DesignTokens.COVER_FRAME2_FRAC,
            )
        }
        if (compact) {
            // ٤٨dp: مفيش نص صغير — أول كلمة من العنوان بحجم مقروء، والباقي لون وإطار.
            Column(
                Modifier.fillMaxSize().padding(start = dpx(wDp * DesignTokens.COVER_PAD_FRAC), end = dpx(wDp * (DesignTokens.COVER_PAD_FRAC + DesignTokens.COVER_SPINE_FRAC))),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ZadType(
                    text = book.name.split(" ").firstOrNull() ?: book.name,
                    role = ZadIdentity.Role.LABEL,
                    d = d,
                    color = colors.ink,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
            return@BoxWithConstraints
        }
        val padStart = wDp * DesignTokens.COVER_PAD_FRAC
        val padEnd = wDp * (DesignTokens.COVER_PAD_FRAC + DesignTokens.COVER_SPINE_FRAC)
        val frame = wDp * DesignTokens.COVER_FRAME_FRAC
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = dpx(padStart), end = dpx(padEnd), top = dpx(wDp * DesignTokens.COVER_TITLE_TOP_FRAC), bottom = dpx(frame)),
        ) {
            ZadType(
                text = book.name,
                role = when {
                    big -> ZadIdentity.Role.HEADLINE
                    // عنوان طويل بينزل درجة خط واحدة بدل ما يتقطع بـ«…».
                    book.name.length > DesignTokens.COVER_LONG_TITLE_CHARS -> ZadIdentity.Role.CAPTION
                    else -> ZadIdentity.Role.TITLE
                },
                d = d,
                color = colors.ink,
                maxLines = if (big) DesignTokens.COVER_TITLE_LINES_BIG else DesignTokens.COVER_TITLE_LINES,
            )
            // الخط الذهبي تحت العنوان: الفاصل الوحيد في الغلاف، وبعرض كتلة النص كلها.
            Spacer(
                Modifier
                    .padding(vertical = dpx(ZadIdentity.space(1)))
                    .fillMaxWidth()
                    .height(dpx(DesignTokens.COVER_RULE_DP))
                    .background(colors.gold)
            )
            if (author.isNotEmpty()) ZadType(
                text = author,
                role = ZadIdentity.Role.CAPTION,
                d = d,
                color = colors.ink,
                maxLines = 1,
            )
            // شيب العلم في وسط الغلاف: بيقول المعلومة في المكان اللي كان فاضي.
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = dpx(wDp * DesignTokens.COVER_CHIP_GAP_FRAC)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(dpx(DesignTokens.COVER_CHIP_RADIUS_DP.toFloat())))
                        .background(colors.chip)
                        .padding(horizontal = dpx(ZadIdentity.space(3)), vertical = dpx(DesignTokens.COVER_CHIP_PAD_V_DP)),
                ) {
                    ZadType(
                        text = art.ilm.chip,
                        role = ZadIdentity.Role.CAPTION,
                        d = d,
                        color = Color(DesignTokens.COVER_CHIP_INK),
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            // سنة الوفاة: أصغر سطر في الغلاف، وبتطلع عن الحد السفلي مش ملزوقة فيه.
            if (years.isNotEmpty()) {
                Spacer(Modifier.height(dpx(DesignTokens.COVER_YEAR_LIFT_DP)))
                ZadType(
                    text = years,
                    role = ZadIdentity.Role.CAPTION,
                    d = d,
                    color = colors.ink.copy(alpha = DesignTokens.COVER_YEAR_ALPHA),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * شبكة أغطية الكتب — عمودين على شاشة عادية، وأكتر على شاشة أعرض، والعدد بيتحسب من
 * [DesignTokens.COVER_MIN_W_DP] مش مكتوب.
 *
 * [onOpen] بياخد رقم الكتاب في القايمة (نفس اللي التاج بيستخدمه) والكتاب نفسه، و[tagOf] بيدي تاج كل غلاف
 * عشان العقد القديم (`<tag>_book_<i>` و`<tag>_need_<i>`) يفضل زي ما هو والتستات ما تتكسرش.
 */
@Composable
fun BookCoversGrid(
    books: List<OiBook>,
    art: Map<String, BookCoverArt.Art>,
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
                            val a = art[b.key] ?: BookCoverArt.Art(BookCoverArt.ilmOf(b.cat), b.name)
                            BookCover(
                                book = b,
                                art = a,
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
