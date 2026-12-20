/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * هندسة الخريطة الذهنية — **أرقام، مش إحساس**.
 *
 * التستات دي بتقيس الحاجات اللي بتخرّب الخريطة فعليًا: عُقد بتتصادم، شجرة بتتحرك لما تعيد الرسم،
 * تكبير بيزحّ اللي تحت الإصبع، سحب بيضيّع الجذر برّه الشاشة.
 */
class SurahMapLayoutTest {

    private fun tree(blocks: Int, topics: Int) = MapNode(
        "root",
        (0 until blocks).map { b ->
            MapNode("b$b", (0 until topics).map { t -> MapNode("t${b}_$t") })
        }
    )

    @Test fun noTwoNodesOverlapWhateverTheShape() {
        val shapes = listOf(tree(1, 2), tree(5, 12), tree(9, 9), tree(3, 20), tree(1, 1))
        for (t in shapes) {
            val spec = KMapLayout.Spec()
            val nodes = KMapLayout.layout(t, spec)
            val clearance = KMapLayout.minClearance(nodes)
            assertTrue(
                "تداخل! أقل هامش = $clearance (المطلوب ≥ ${spec.gap}) في شجرة ${nodes.size} عقدة",
                clearance >= spec.gap - 0.01f
            )
        }
    }

    @Test fun everyNodeIsPlacedExactlyOnce() {
        val nodes = KMapLayout.layout(tree(5, 12))
        assertEquals("العدد", 1 + 5 + 60, nodes.size)
        assertEquals("مفيش تكرار", nodes.size, nodes.map { it.id }.distinct().size)
        val root = nodes.first { it.depth == 0 }
        assertEquals("الجذر في المركز", 0f, root.x, 0.001f)
        assertEquals("الجذر في المركز", 0f, root.y, 0.001f)
    }

    @Test fun layoutIsDeterministic() {
        val a = KMapLayout.layout(tree(4, 7))
        val b = KMapLayout.layout(tree(4, 7))
        assertEquals("نفس الشجرة ⇒ نفس الإحداثيات", a, b)
    }

    @Test fun aSingleChildSitsOnTheStartAngle() {
        val nodes = KMapLayout.layout(MapNode("root", listOf(MapNode("only"))))
        val c = nodes.first { it.id == "only" }
        assertEquals("فوق المحور، مفيش لفّة كاملة", 0f, c.x, 0.01f)
        assertTrue("فوق (y سالب)", c.y < -100f)
    }

    @Test fun zoomKeepsThePointUnderTheFingerStill() {
        val v = MapViewport(1f, 40f, -25f)
        val focusX = 180f
        val focusY = 400f
        val wx = KMapLayout.toWorldX(v, focusX)
        val wy = KMapLayout.toWorldY(v, focusY)
        val z = KMapLayout.zoomAround(v, focusX, focusY, 1.7f)
        assertTrue("اتكبّر", z.scale > v.scale)
        assertEquals("النقطة ما اتحركتش أفقي", focusX, KMapLayout.toScreenX(z, wx), 0.01f)
        assertEquals("النقطة ما اتحركتش رأسي", focusY, KMapLayout.toScreenY(z, wy), 0.01f)
    }

    @Test fun zoomStopsAtBothEnds() {
        var v = MapViewport(1f, 0f, 0f)
        repeat(40) { v = KMapLayout.zoomAround(v, 100f, 100f, 2f) }
        assertEquals("الحد الأقصى", KMapLayout.MAX_SCALE, v.scale, 0.0001f)
        repeat(80) { v = KMapLayout.zoomAround(v, 100f, 100f, 0.5f) }
        assertEquals("الحد الأدنى", KMapLayout.MIN_SCALE, v.scale, 0.0001f)
    }

    @Test fun hitTestPicksTheNearestNodeAndNothingOutside() {
        val nodes = listOf(
            PlacedNode("a", 0f, 0f, 0, 20f),
            PlacedNode("b", 200f, 0f, 1, 20f)
        )
        val v = MapViewport(1f, 0f, 0f)
        assertEquals("داخل a", "a", KMapLayout.hitTest(nodes, v, 5f, 5f)?.id)
        assertEquals("داخل b", "b", KMapLayout.hitTest(nodes, v, 210f, -6f)?.id)
        assertNull("في الفراغ", KMapLayout.hitTest(nodes, v, 100f, 100f))
        assertNotNull("سماحية واسعة بتلقط", KMapLayout.hitTest(nodes, v, 24f, 0f, tolerancePx = 10f))
    }

    @Test fun panCannotThrowTheRootOffScreen() {
        var v = MapViewport(1f, 0f, 0f)
        repeat(50) { v = KMapLayout.panBy(v, -400f, -400f) }
        val c = KMapLayout.clampPan(v, 400f, 800f, slack = 96f)
        val cx = KMapLayout.toScreenX(c, 0f)
        val cy = KMapLayout.toScreenY(c, 0f)
        assertTrue("الجذر لسه على الشاشة أفقي: $cx", cx >= -96.01f && cx <= 400f + 96.01f)
        assertTrue("الجذر لسه على الشاشة رأسي: $cy", cy >= -96.01f && cy <= 800f + 96.01f)
    }

    @Test fun fitScaleNeverGoesBelowTheFloor() {
        val nodes = KMapLayout.layout(tree(9, 9))
        val s = KMapLayout.fitScale(nodes, 360f, 640f)
        assertTrue("مش أقل من الحد", s >= KMapLayout.MIN_SCALE)
        assertTrue("مش أكبر من الحد", s <= KMapLayout.MAX_SCALE)
        val b = KMapLayout.boundsAtScale(nodes, s)
        assertTrue("الحدود منطقية", b[2] > b[0] && b[3] > b[1])
        assertEquals("حساب مش تخمين", abs((b[0] + b[2]) / 2f) < 1f, true)
    }
}
