/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * هندسة الخريطة الذهنية للسورة — **حساب نقي: بلا Compose وبلا أصل وبلا حالة**.
 *
 * ليه ملف لوحده: `SurahMap.kt` ملك وكيل الخرائط وبينتظر پاتشه (منطق `verify`).
 * الملف ده **ما بيلمسوش**، وبيتحسب لوحده ويتست لوحده، وبعدين يتركّب فوقه.
 *
 * **قواعد ثابتة:**
 * - **مفيش عشوائية ولا `Random`:** نفس الشجرة ⇒ نفس الإحداثيات بالحرف (تست التكرار).
 * - **مفيش تداخل:** نصف قطر الحلقة بيتحسب من **أصغر قطاع** مش المتوسط، فمهما اختلفت أوزان الفروع
 *   مفيش عقدتين بتلمس بعض. لو الأرقام ماكفتش، الحلقة بتكبر — مش العُقد بتصغر.
 * - **التكبير حوالين نقطة:** النقطة اللي تحت الإصبع بتفضل مكانها بالحرف. ده اللي بيمنع «الشاشة تتلخبط».
 */
data class MapNode(val id: String, val children: List<MapNode> = emptyList())

data class PlacedNode(val id: String, val x: Float, val y: Float, val depth: Int, val radius: Float)

/** حالة العرض: التكبير والإزاحة. `screen = world * scale + offset`. */
data class MapViewport(val scale: Float = 1f, val dx: Float = 0f, val dy: Float = 0f)

object KMapLayout {

    class Spec(
        val ringStep: Float = 165f,
        val gap: Float = 14f,
        val startAngleDeg: Double = -90.0,
        val maxDepth: Int = 4
    ) {
        /** نصف قطر العقدة حسب عمقها: الجذر أكبر، والأوراق أصغر. */
        fun radiusAt(depth: Int): Float = when (depth) {
            0 -> 34f
            1 -> 24f
            2 -> 17f
            else -> 14f
        }
    }

    /**
     * **سقف عمق حساب الوزن.** الشجرة الحقيقية (خريطة سورة) عمقها **٢** — جذر ← بلوك ← موضوع
     * (مقيس على الـ١١٤ خريطة: `surah_map_*.json`). السقف ٣٢ = **١٦× هامش**، ووظيفته الوحيدة
     * إن سلسلة عميقة (اختبار أو بيانات بايظة) ما تفجّرش الستاك.
     */
    const val MAX_WEIGHT_DEPTH = 32

    private fun weight(n: MapNode, depth: Int = 0): Int =
        if (n.children.isEmpty() || depth >= MAX_WEIGHT_DEPTH) 1
        else n.children.fold(0) { a, c -> a + weight(c, depth + 1) }

    private class Slot(val id: String, val depth: Int, val angleDeg: Double)

    /**
     * **مرحلتين:** الزوايا الأول (من أوزان الفروع، مستقلة عن المسافات)، وبعدها **حلقة واحدة لكل عمق**.
     *
     * ليه حلقات عامة مش لكل أب: الحلقة الخاصة بكل أب بتخلي أولاد فرعين متجاورين على نفس
     * المسافة تقريبًا وبيتصادموا. الحلقة الواحدة لكل عمق بتحسب **أصغر فرق زاوية في العمق كله**
     * وتوسّع الحلقة عليه — فالضمانة رياضية مش تقديرية.
     */
    fun layout(root: MapNode, spec: Spec = Spec()): List<PlacedNode> {
        val slots = ArrayList<Slot>()
        slots.add(Slot(root.id, 0, 0.0))
        assignAngles(root, 0, spec.startAngleDeg, 360.0, spec, slots)

        val maxDepth = slots.fold(0) { a, s -> max(a, s.depth) }
        val ringR = FloatArray(maxDepth + 1)
        for (d in 1..maxDepth) {
            val angs = slots.filter { it.depth == d }.map { it.angleDeg }.sorted()
            var minGap = 360.0
            if (angs.size > 1) {
                for (i in angs.indices) {
                    val g = if (i == 0) angs[0] + 360.0 - angs[angs.size - 1] else angs[i] - angs[i - 1]
                    minGap = min(minGap, g)
                }
            }
            val r = spec.radiusAt(d)
            // **حارس `minGap`:** عقدتين على نفس الزاوية ⇒ `minGap = 0` ⇒ القسمة على `sin(0)` = Infinity ⇒
            // إحداثيات NaN. الحل مش «صفر» (العقدتين هيتكدّسوا) بل **توزيع متساوي** على الحلقة.
            val gapDeg = if (minGap <= 1e-9) 360.0 / angs.size else minGap
            val raw = if (angs.size <= 1) 0.0
            else (2.0 * r + spec.gap) / (2.0 * sin(Math.toRadians(gapDeg) / 2.0))
            val need = if (raw.isFinite() && raw > 0.0) raw else 0.0
            ringR[d] = max(ringR[d - 1] + spec.ringStep, need.toFloat())
        }

        val out = ArrayList<PlacedNode>(slots.size)
        for (sl in slots) {
            val rr = if (sl.depth == 0) 0f else ringR[sl.depth]
            val rad = Math.toRadians(sl.angleDeg)
            out.add(PlacedNode(sl.id, (rr * cos(rad)).toFloat(), (rr * sin(rad)).toFloat(), sl.depth, spec.radiusAt(sl.depth)))
        }
        return out
    }

    private fun assignAngles(
        parent: MapNode,
        depth: Int,
        startDeg: Double,
        spanDeg: Double,
        spec: Spec,
        slots: MutableList<Slot>
    ) {
        if (parent.children.isEmpty() || depth + 1 > spec.maxDepth) return
        val cd = depth + 1
        val n = parent.children.size
        val total = parent.children.fold(0) { a, c -> a + weight(c) }.toDouble()
        var a0 = startDeg
        for (c in parent.children) {
            val sub = if (n == 1) spanDeg else spanDeg * weight(c) / total
            val mid = if (n == 1) startDeg else a0 + sub / 2.0
            slots.add(Slot(c.id, cd, mid))
            assignAngles(c, cd, a0, sub, spec, slots)
            a0 += sub
        }
    }

    // ——— العرض ———

    fun toScreenX(v: MapViewport, x: Float): Float = x * v.scale + v.dx
    fun toScreenY(v: MapViewport, y: Float): Float = y * v.scale + v.dy
    fun toWorldX(v: MapViewport, sx: Float): Float = (sx - v.dx) / v.scale
    fun toWorldY(v: MapViewport, sy: Float): Float = (sy - v.dy) / v.scale

    const val MIN_SCALE = 0.55f
    const val MAX_SCALE = 3.0f

    /** تكبير حوالين نقطة على الشاشة: النقطة دي ما بتتحركش. */
    fun zoomAround(
        v: MapViewport,
        focusX: Float,
        focusY: Float,
        factor: Float,
        minScale: Float = MIN_SCALE,
        maxScale: Float = MAX_SCALE
    ): MapViewport {
        if (v.scale <= 0f || factor <= 0f) return v
        val ns = (v.scale * factor).coerceIn(minScale, maxScale)
        if (ns == v.scale) return v
        val k = ns / v.scale
        return MapViewport(ns, focusX - (focusX - v.dx) * k, focusY - (focusY - v.dy) * k)
    }

    fun panBy(v: MapViewport, ddx: Float, ddy: Float): MapViewport =
        MapViewport(v.scale, v.dx + ddx, v.dy + ddy)

    /**
     * **الإزاحة بتتقصّ** عشان الجذر ما يتوهش برّه الشاشة. `slack` = كم بكسل من الجذر يفضل باين.
     * ده اللي بيمنع المستخدم يسحب الشجرة كلها لبرّه وما يرجعش يلاقيها.
     */
    fun clampPan(v: MapViewport, viewW: Float, viewH: Float, slack: Float = 96f): MapViewport {
        val cx = toScreenX(v, 0f)
        val cy = toScreenY(v, 0f)
        val ncx = cx.coerceIn(-slack, viewW + slack)
        val ncy = cy.coerceIn(-slack, viewH + slack)
        return MapViewport(v.scale, v.dx + (ncx - cx), v.dy + (ncy - cy))
    }

    /** أقرب عقدة للنقطة، لو جوه نصف قطرها + سماحية. غلط لو مفيش. */
    fun hitTest(
        nodes: List<PlacedNode>,
        v: MapViewport,
        sx: Float,
        sy: Float,
        tolerancePx: Float = 10f
    ): PlacedNode? {
        var best: PlacedNode? = null
        var bestD = Float.MAX_VALUE
        for (n in nodes) {
            val nx = toScreenX(v, n.x)
            val ny = toScreenY(v, n.y)
            val d = sqrt((nx - sx) * (nx - sx) + (ny - sy) * (ny - sy))
            val reach = n.radius * v.scale + tolerancePx
            if (d <= reach && d < bestD) {
                best = n
                bestD = d
            }
        }
        return best
    }

    /** أقل مسافة بين أي عقدتين — بيتقاس في التست، وبيدخل في تقرير المقاسات. */
    fun minPairDistance(nodes: List<PlacedNode>): Float {
        var best = Float.MAX_VALUE
        for (i in nodes.indices) for (j in i + 1 until nodes.size) {
            val a = nodes[i]
            val b = nodes[j]
            val d = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
            if (d < best) best = d
        }
        return if (best == Float.MAX_VALUE) 0f else best
    }

    /** أقل هامش فعلي بين عقدتين (مسافة − نصفي القطرين). سالب = تداخل. */
    fun minClearance(nodes: List<PlacedNode>): Float {
        var best = Float.MAX_VALUE
        for (i in nodes.indices) for (j in i + 1 until nodes.size) {
            val a = nodes[i]
            val b = nodes[j]
            val d = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y)) - a.radius - b.radius
            if (d < best) best = d
        }
        return if (best == Float.MAX_VALUE) 0f else best
    }

    /** حدود الشجرة بالبكسل عند مقياس معيّن — عشان «ملاءمة الشاشة» تتحسب مش تتخمّن. */
    fun boundsAtScale(nodes: List<PlacedNode>, scale: Float): FloatArray {
        if (nodes.isEmpty()) return floatArrayOf(0f, 0f, 0f, 0f)
        var l = Float.MAX_VALUE
        var t = Float.MAX_VALUE
        var r = -Float.MAX_VALUE
        var b = -Float.MAX_VALUE
        for (n in nodes) {
            l = min(l, n.x * scale - n.radius * scale)
            t = min(t, n.y * scale - n.radius * scale)
            r = max(r, n.x * scale + n.radius * scale)
            b = max(b, n.y * scale + n.radius * scale)
        }
        return floatArrayOf(l, t, r, b)
    }

    /** مقياس يخلّي الشجرة كلها جوه الشاشة، من غير ما ينزل تحت الحد الأدنى. */
    fun fitScale(nodes: List<PlacedNode>, viewW: Float, viewH: Float, padding: Float = 24f): Float {
        if (nodes.isEmpty() || viewW <= 0f || viewH <= 0f) return 1f
        val b = boundsAtScale(nodes, 1f)
        val w = b[2] - b[0]
        val h = b[3] - b[1]
        if (w <= 0f || h <= 0f) return 1f
        val s = min((viewW - 2 * padding) / w, (viewH - 2 * padding) / h)
        return s.coerceIn(MIN_SCALE, MAX_SCALE)
    }
}
