/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * تخطيط الأفرع — الزحمة بتتقاس **بالعدد على إطار حقيقي**، مش بالإحساس.
 *
 * كل رقم هنا مطبوع في رسالة الفشل: الإطار · عدد الأفرع · الأعمدة · عرض البطاقة · المسافة.
 * القاعدة اللي بتتحرس: البطاقة ما تنزلش تحت [TopicPageLayout.MIN_CARD_DP]، والأعمدة ما تطلعش
 * بره الإطار، والتكبير بينزّل الأعمدة لعمود واحد بدل ما يقصّ العنوان.
 */
class TopicPageLayoutTest {

    private val frames = listOf(320f, 360f, 412f, 480f)
    private val counts = listOf(4, 5, 6)

    /** كل إطار × كل عدد أفرع: صفر تداخل، وصفر خروج بره الإطار. */
    @Test fun everyFrameAndBranchCountFitsWithoutOverlap() {
        var measured = 0
        for (w in frames) for (n in counts) for (z in listOf(TopicPageLayout.ZOOM_MIN, TopicPageLayout.ZOOM_MAX)) {
            val p = TopicPageLayout.plan(w, n, z)
            val usable = (w - 2 * p.gutterDp) / z
            val used = p.columns * p.cardWidthDp + (p.columns - 1) * p.gapDp
            assertTrue(
                "إطار ${w}dp × $n فرع × تكبير $z: استعملنا ${used}dp من ${usable}dp",
                used <= usable + 0.01f,
            )
            assertTrue(
                "إطار ${w}dp × $n فرع: ${p.columns} عمود × ${p.cardWidthDp}dp تحت الأرضية",
                p.cardWidthDp >= TopicPageLayout.MIN_CARD_DP || p.columns == 1,
            )
            assertEquals("صفوف غلط عند ${w}dp × $n", (n + p.columns - 1) / p.columns, p.rows)
            measured++
        }
        assertEquals("عدد القياسات", frames.size * counts.size * 2, measured)
    }

    /** التكبير بينزّل الأعمدة لعمود واحد على شاشة ٣٦٠dp — العنوان بيكسب مساحة بدل ما يتقص. */
    @Test fun zoomingDropsToASingleColumnOnAPhoneFrame() {
        val wide = TopicPageLayout.plan(360f, 6, TopicPageLayout.ZOOM_MIN)
        val zoomed = TopicPageLayout.plan(360f, 6, TopicPageLayout.ZOOM_MAX)
        assertEquals("على ٣٦٠dp لازم عمودان", 2, wide.columns)
        assertEquals("عند أقصى تكبير لازم عمود واحد", 1, zoomed.columns)
        assertTrue(
            "البطاقة المفردة لازم تكون أوسع من بطاقة العمودين (${zoomed.cardWidthDp} مقابل ${wide.cardWidthDp})",
            zoomed.cardWidthDp > wide.cardWidthDp,
        )
        assertEquals("الصفوف بتزيد مع العمود الواحد", 6, zoomed.rows)
    }

    /** التكبير بخطوة وبحدود مقصوصة، والتسمية بالنسبة المئوية بالعربي. */
    @Test fun theZoomStepsAndStopsAtItsBounds() {
        assertEquals(1.2f, TopicPageLayout.zoomBy(1f, 1), 0.0001f)
        assertEquals(TopicPageLayout.ZOOM_MIN, TopicPageLayout.zoomBy(TopicPageLayout.ZOOM_MIN, -1), 0.0001f)
        assertEquals(TopicPageLayout.ZOOM_MAX, TopicPageLayout.zoomBy(TopicPageLayout.ZOOM_MAX, 5), 0.0001f)
        assertEquals("١٠٠٪", TopicPageLayout.zoomLabel(1f))
        assertEquals("١٦٠٪", TopicPageLayout.zoomLabel(TopicPageLayout.ZOOM_MAX))
    }

    /** صفر أفرع مش حالة حقيقية، بس التخطيط ما ينهارش عليها. */
    @Test fun anEmptyPlanDoesNotThrow() {
        val p = TopicPageLayout.plan(360f, 0, 1f)
        assertEquals(0, p.rows)
        assertTrue(p.cardWidthDp > 0f)
    }

    /** العمود الفقري: المساران + العمود + الوصلتان + الهامشان = عرض الإطار بالحرف، مفيش تمدد ولا فراغ. */
    @Test fun spineFillsTheFrameExactlyAndKeepsTheLaneAboveTheFloor() {
        for (w in listOf(320f, 344f, 360f, 411f, 480f)) {
            val sp = TopicPageLayout.spine(w)
            assertEquals("مجموع أعمدة العمود الفقري مش عرض الإطار عند $w", w, sp.totalDp(), 0.01f)
            assertTrue("مفيش وصلة ظاهرة عند $w", sp.stubDp > 0f)
            assertTrue("العمود الفقري مش موجود عند $w", sp.railDp > 0f)
            if (w >= 344f) {
                assertTrue("مسار أضيق من الأرضية المقروءة عند $w: ${sp.laneDp}", sp.laneDp >= TopicPageLayout.MIN_CARD_DP)
            }
        }
    }

    /** الهامش بيتقلّص على الإطار الضيّق بدل ما المسار ينزل تحت الأرضية. */
    @Test fun theGutterGivesWayBeforeTheLaneDoes() {
        val narrow = TopicPageLayout.spine(320f)
        val wide = TopicPageLayout.spine(360f)
        assertTrue("الهامش الضيّق مش أصغر", narrow.gutterDp < wide.gutterDp)
        assertTrue("المسار الضيّق مش أضيق", narrow.laneDp < wide.laneDp)
    }
}
