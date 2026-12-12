/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import kotlin.math.max

/** اسم مكان جاهز للرسم في مساحة الشاشة (مش مساحة الكانفس المكبّرة). */
data class PlacedLabel(
    val text: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    /** أساس الموضع — كل اسم بمصدره، زي أي محتوى. */
    val source: String,
    val fromRegion: Boolean,
) {
    val left: Float get() = x - w / 2f
    val right: Float get() = x + w / 2f
    val top: Float get() = y - h
    val bottom: Float get() = y

    fun overlaps(o: PlacedLabel, pad: Float): Boolean =
        left - pad < o.right && o.left - pad < right && top - pad < o.bottom && o.top - pad < bottom
}

/**
 * **أسماء الأماكن على الخريطة.** قبل كده الخريطة كانت **صورة مش خريطة**: ١٩ نقطة و٨ مناطق بلا اسم.
 *
 * **ليه الملف ده لوحده:** `SurahMap.kt` ملك وكيل الخرائط (منطق `verify` لسه مركون)، فالشغل هنا كله
 * حساب نقي في ملفي — بلا Compose في المنطق، وبلا لمس ملفه.
 *
 * **قاعدة الزحمة:** الأسماء **ما بتتقصّش** — الاسم اللي مش لاقي مكان **بيتشال**، ما بيتقصّش ولا بيتصغّرش.
 * الاختيار جشِع بترتيب أولوية ثابت (المناطق الكبيرة → المناطق → النقاط، وبعدها الأقصر)، فالناتج **حتمي**:
 * نفس المكان ونفس التكبير ⇒ نفس الأسماء بالحرف.
 *
 * **وليه سقف رقم؟** التداخل وحده مش كفاية: ١٢ اسم مش متداخلين لسه بيعملوا كتلة نص. [MAX_LABELS] سقف
 * مقيس في التست (تغطية الحبر ≤ ٦٪ من الشاشة) والتداخل هو الضمانة الصلبة.
 */
object KMapLabels {

    /** أقصى عدد أسماء على الشاشة في وقت واحد. */
    const val MAX_LABELS = 12

    /** هامش حول كل اسم — مساحة تنفّس مقيسة بالبكسل، مش إحساس. */
    const val LABEL_PAD_PX = 3f

    /**
     * مقياس ظهور الاسم: **المنطقة الكبيرة بدري، والصغيرة بعدها، والدبوس آخر واحد** —
     * عشان أول ما الخريطة تفتح تشوف «مصر» و«الشام» مش «الحِجر».
     */
    fun labelScaleFor(pl: KPlace): Float = when {
        pl.coord == COORD_REGION && pl.regionScale == "كبير" -> 1.0f
        pl.coord == COORD_REGION -> 1.5f
        else -> 2.0f
    }

    /** المجموعة اللي ليها اسم: بتاخد أول مكان فيها بيمثّلها في ترتيب الأولوية. */
    private fun rep(cl: KCluster): KPlace =
        cl.places.firstOrNull { it.coord == COORD_POINT }
            ?: cl.places.firstOrNull { it.coord == COORD_REGION }
            ?: cl.places.first()

    /** أولوية ثابتة: منطقة كبيرة (٠) → منطقة (١) → نقطة (٢)، وبعدها الأقصر فالاسم. */
    private fun priority(cl: KCluster): Triple<Int, Int, String> {
        val pl = rep(cl)
        val tier = when {
            pl.coord == COORD_REGION && pl.regionScale == "كبير" -> 0
            pl.coord == COORD_REGION -> 1
            else -> 2
        }
        return Triple(tier, cl.title.length, cl.title)
    }

    /**
     * بيختار الأسماء اللي تترسم.
     *
     * @param measure دالة قياس النص: (عرض، ارتفاع). التست بيدّيها قياس ثابت محسوب، والرسم بيدّيها
     *        `TextMeasurer` الحقيقي — فالمنطق واحد في الحالتين.
     */
    fun pick(
        clusters: List<KCluster>,
        scale: Float,
        w: Float,
        h: Float,
        dx: Float,
        dy: Float,
        measure: (String) -> Pair<Float, Float>,
        pad: Float = LABEL_PAD_PX,
        maxLabels: Int = MAX_LABELS,
    ): List<PlacedLabel> {
        if (w <= 0f || h <= 0f || scale <= 0f) return emptyList()
        val candidates = clusters
            .filter { it.title.isNotBlank() && scale >= labelScaleFor(rep(it)) }
            .sortedWith(compareBy({ priority(it).first }, { priority(it).second }, { priority(it).third }))
        val out = ArrayList<PlacedLabel>(maxLabels)
        for (cl in candidates) {
            if (out.size >= maxLabels) break
            val pl = rep(cl)
            val o = KGeo.offset(pl.lon, pl.lat, w, h)
            // نفس معادلة `graphicsLayer`: screen = w/2 + s·(p − w/2) + d
            val sx = w / 2f + scale * (o.x - w / 2f) + dx
            val sy = h / 2f + scale * (o.y - h / 2f) + dy
            val (tw, th) = measure(cl.title)
            if (tw <= 0f || th <= 0f) continue
            val label = PlacedLabel(cl.title, sx, sy, tw, th, basisOf(pl), pl.coord == COORD_REGION)
            // **برّه الشاشة ما بيترسمش** — اسم بيتقص عند الحرف الأول أسوأ من اسم مش موجود.
            if (label.left - pad < 0f || label.right + pad > w) continue
            if (label.top - pad < 0f || label.bottom + pad > h) continue
            if (out.any { it.overlaps(label, pad) }) continue
            out.add(label)
        }
        return out
    }

    /** أساس الموضع — للمنطقة اللي بلا أساس صريح بنقول مصدرها بدل ما نسيبه فاضي. */
    fun basisOf(pl: KPlace): String =
        pl.basis.ifBlank { pl.src.ifBlank { "بلا مصدر" } }

    /** مساحة الحبر لكل الأسماء ÷ مساحة الشاشة — الرقم اللي بيتقاس في التست. */
    fun inkRatio(labels: List<PlacedLabel>, w: Float, h: Float, pad: Float = LABEL_PAD_PX): Float {
        if (w <= 0f || h <= 0f) return 0f
        val ink = labels.fold(0f) { a, l -> a + (l.w + 2 * pad) * (l.h + 2 * pad) }
        return ink / (w * h)
    }

    /** أقل مسافة بين أي اسمين (بالبكسل) — سالبة معناها تداخل. */
    fun minGap(labels: List<PlacedLabel>): Float {
        var best = Float.MAX_VALUE
        for (i in labels.indices) for (j in i + 1 until labels.size) {
            val a = labels[i]
            val b = labels[j]
            val gapX = max(b.left - a.right, a.left - b.right)
            val gapY = max(b.top - a.bottom, a.top - b.bottom)
            val gap = if (gapX > 0f && gapY > 0f)
                kotlin.math.sqrt(gapX * gapX + gapY * gapY)
            else max(gapX, gapY)
            if (gap < best) best = gap
        }
        return if (best == Float.MAX_VALUE) 0f else best
    }
}

/**
 * رسم الأسماء **برّه `graphicsLayer`**: النص جوّه الطبقة المكبّرة بيتكبّر معاها، فاسم واحد بيغطي
 * الشاشة عند ٣×. هنا المواضع محسوبة بالشاشة والحجم ثابت.
 */
fun DrawScope.drawLabels(
    labels: List<PlacedLabel>,
    ink: Color,
    bg: Color,
    measurer: TextMeasurer,
    textSizePx: Float,
    padPx: Float,
) {
    for (l in labels) {
        val style = TextStyle(
            fontSize = textSizePx.toSp(),
            color = ink,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
        )
        val layout = measurer.measure(AnnotatedString(l.text), style)
        val bx = l.x - layout.size.width / 2f
        val by = l.y - layout.size.height - padPx
        drawRoundRect(
            color = bg.copy(alpha = 0.86f),
            topLeft = Offset(bx - padPx, by - padPx * 0.5f),
            size = androidx.compose.ui.geometry.Size(
                layout.size.width + padPx * 2f,
                layout.size.height + padPx,
            ),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(padPx * 2f, padPx * 2f),
        )
        drawText(layout, topLeft = Offset(bx, by))
    }
}
