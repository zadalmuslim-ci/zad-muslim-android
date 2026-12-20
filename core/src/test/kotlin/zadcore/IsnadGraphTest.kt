/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** رسم الشبكة من نص الحديث: الدواير والخطوط والدمج، وصفر معلومة مش من النص. */
class IsnadGraphTest {

    private fun text(vararg links: String): String =
        links.joinToString(" ") + " رسول الله ﷺ قال: «إنما الأعمال بالنيات»."

    @Test fun aStraightChainIsNodesAndEdges() {
        val g = IsnadGraphs.ofText(text("حدثنا مالك بن أنس", "عن نافع", "عن ابن عمر"))
        assertEquals(4, g.nodeCount)   // ٣ رواة + لفظ النبي
        assertEquals(3, g.edgeCount)
        assertEquals(0, g.merges)
        assertEquals(0, g.repeats)
        assertTrue(g.nodes.last().prophet)
    }

    @Test fun aRepeatThatWouldCloseACircleIsDrawnAsASecondNode() {
        // سندان في نص واحد: مالك عن نافع عن ابن عمر، ثم سفيان عن نافع. دمج «نافع» هنا بيرسم دورة
        // (نافع ← ابن عمر ← سفيان ← نافع) وده بيوهم إن نافع سمع من نفسه، فبنسيبه عقدة تانية ونقولها.
        val g = IsnadGraphs.ofText(text("حدثنا مالك بن أنس", "عن نافع", "عن ابن عمر", "حدثنا سفيان بن عيينة", "عن نافع"))
        assertEquals(0, g.merges)
        assertEquals(1, g.repeats)
        assertEquals(2, g.nodes.count { it.name == "نافع" })
    }

    @Test fun theSameNarratorBackToBackIsOneNode() {
        val g = IsnadGraphs.ofText(text("حدثنا نافع", "عن نافع", "عن ابن عمر"))
        assertEquals(1, g.merges)
        assertEquals(1, g.nodes.count { it.name == "نافع" })
        assertEquals(2, g.nodes.first { it.name == "نافع" }.occurrences)
    }

    @Test fun aRepeatThatWouldMakeACycleStaysASecondNode() {
        val g = IsnadGraphs.ofText(text("حدثنا أحمد بن حنبل", "عن بشر", "عن أحمد بن حنبل"))
        assertEquals("الرسم ما ينفعش يبقى فيه دورة", 0, g.merges)
        assertEquals(1, g.repeats)
        assertEquals(2, g.nodes.count { it.name == "أحمد بن حنبل" })
    }

    @Test fun everyNodeNameComesFromTheSourceText() {
        val src = text("حدثنا مالك بن أنس", "عن نافع", "عن ابن عمر")
        val g = IsnadGraphs.ofText(src)
        for (n in g.nodes) assertTrue("اسم مخترع: " + n.name, src.contains(n.name))
    }

    @Test fun aTextWithoutChainHasNoGraph() {
        val g = IsnadGraphs.ofText("إنما الأعمال بالنيات وإنما لكل امرئ ما نوى")
        assertEquals(0, g.nodeCount)
        assertEquals(0, g.edgeCount)
    }
}
