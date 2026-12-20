/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * حراسات `SurahMapLayout` اللي اتضافت 2026-12-12:
 * - `weight` بتعاود على العمق كله، فشجرة عميقة كانت بتوصل StackOverflow ⇒ سقف [KMapLayout.MAX_WEIGHT_DEPTH].
 * - `sin(minGap/2)` بلا حارس صفر كان بيطلع Infinity ثم NaN ⇒ حارس `minGap <= 1e-9`.
 */
class SurahMapLayoutGuardTest {

    @Test fun aVeryDeepTreeDoesNotOverflowTheStackAndStaysFinite() {
        var node = MapNode("leaf")
        for (i in 1..5000) node = MapNode("n" + i, listOf(node))
        val placed = KMapLayout.layout(node)
        assertTrue("الشجرة العميقة رجّعت صفر عُقد", placed.isNotEmpty())
        for (p in placed) {
            assertTrue("إحداثي مش منتهٍ: " + p.id, p.x.isFinite() && p.y.isFinite())
            assertTrue("نصف قطر مش منتهٍ: " + p.id, p.radius.isFinite())
        }
    }

    @Test fun aNormalTreeHasNoOverlappingNodes() {
        val tree = MapNode(
            "root",
            listOf(
                MapNode("a", listOf(MapNode("a1"), MapNode("a2"), MapNode("a3"))),
                MapNode("b", listOf(MapNode("b1"), MapNode("b2"))),
                MapNode("c"),
            ),
        )
        val placed = KMapLayout.layout(tree)
        assertTrue("مفيش عُقد", placed.size == 9)
        for (p in placed) assertTrue("إحداثي مش منتهٍ: " + p.id, p.x.isFinite() && p.y.isFinite())
        assertTrue("عُقد متداخلة", KMapLayout.minClearance(placed) >= 0f)
    }
}
