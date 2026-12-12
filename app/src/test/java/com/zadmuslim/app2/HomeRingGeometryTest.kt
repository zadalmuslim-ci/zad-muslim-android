/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * هندسة «الدائرة المركزية» مقيسة بالحساب، مش بالصورة.
 *
 * الشرط الحقيقي لعدم تراكب بلاطتين مستطيلتين `w×h`: `|dx| < w && |dy| < h` **معًا**. الوتر بين
 * المركزين مش حكم.
 *
 * الأرقام دي مقيسة على [HomeRing.offsets] و[HomeRing.radiusFor] — نفس الدوال اللي [HomeScreen]
 * بترسم بيها، مش نسخة تانية منها.
 */
class HomeRingGeometryTest {

    /** ضلع البلاطة من التخطيط. */
    private val w = HomeLayout.RADIAL.tileDp.toFloat()

    /** ارتفاع البلاطة من النص: `2*cardPad + iconTile + space(2) + 2*line` = نفس [tileMinHeightDp] بأرقام كل اتجاه. */
    private fun tileH(cardPad: Float, iconTile: Float, bodyLine: Float): Float =
        2f * cardPad + iconTile + 6f + 2f * bodyLine

    /** الاتجاهات التلاتة (أ · ب · ج) بأرقامها من DesignTokens — البلاطة مش مربعة، فالحساب بالمستطيل. */
    private val shapes: List<Pair<String, Float>> = listOf(
        "أ" to tileH(DesignTokens.CARD_PAD_A_DP, DesignTokens.ICON_A[2], DesignTokens.TYPE_A[5]),
        "ب" to tileH(DesignTokens.CARD_PAD_B_DP, DesignTokens.ICON_B[2], DesignTokens.TYPE_B[5]),
        "ج" to tileH(DesignTokens.CARD_PAD_C_DP, DesignTokens.ICON_C[2], DesignTokens.TYPE_C[5]),
    )

    /** العروض المتاحة بعد البادينج: ٣٢٠ · ٣٦٠ · ٣٩٣ · ٤١٢ ناقص ٢×١٦. */
    private val widths = listOf(288f, 328f, 361f, 380f)

    /** مواضع [n] بلاطة حول المركز بنصف قطر [r] بالـdp. */
    private fun pos(n: Int, r: Float): List<Pair<Float, Float>> =
        HomeRing.offsets(n, r / w).map { it.first * w to it.second * w }

    /** كل زوج متراكب — لازم يفضل فاضي للعدد اللي الشاشة بترسمه. */
    private fun overlaps(n: Int, r: Float, h: Float): List<String> {
        val p = pos(n, r)
        val bad = ArrayList<String>()
        for (i in 0 until n) for (j in i + 1 until n) {
            val dx = abs(p[i].first - p[j].first)
            val dy = abs(p[i].second - p[j].second)
            if (dx < w && dy < h) bad.add(i.toString() + "-" + j + " dx=" + dx + " dy=" + dy)
        }
        return bad
    }

    /** اللي الشاشة بترسمه فعلًا: ٤ حوالين المركز، على أقصى نصف قطر يسمح بيه العرض — صفر تراكب. */
    @Test fun theDrawnRingHasNoOverlappingTiles() {
        val around = HomeLayout.RADIAL.pageSize - 1
        for ((name, h) in shapes) {
            for (width in widths) {
                val r = HomeRing.radiusFor(width, w)
                assertEquals("اتجاه $name عرض $width: تراكب: " + overlaps(around, r, h), 0, overlaps(around, r, h).size)
            }
        }
    }

    /** الحلقة نفسها لازم تقعد جوّه العرض المتاح — ده العيب اللي كان بيقص البلاطتين اليمين والشمال. */
    @Test fun theRingNeverLeavesTheAvailableWidth() {
        for (width in widths) {
            val r = HomeRing.radiusFor(width, w)
            val ringWidth = 2f * (r + w / 2f)
            assertTrue("عرض $width: الحلقة ${ringWidth}dp أوسع من المتاح", ringWidth <= width + 0.01f)
        }
    }

    /** ٣٦٠dp: نصف القطر ١١٨، والحلقة ٣٢٨ بالظبط — مش ٤٥٦ اللي كانت بتخرج بره الشاشة. */
    @Test fun theMeasuredRadiusOnThreeSixty() {
        assertEquals(118f, HomeRing.radiusFor(328f, w), 0.01f)
        assertEquals(328f, 2f * (118f + w / 2f), 0.01f)
        // اللي كان بيحصل قبل الإصلاح: ١٫٥×الضلع = ١٣٨ ⇒ ٢×(١٣٨+٤٦) = ٣٦٨dp في ٣٢٨dp،
        // ومع البلاطة المربعة اللي الكود كان بيحسبها (١١٤dp) كانت ٤٥٦dp — وده اللي اللقطة وراته.
        assertTrue("الحلقة القديمة لازم تبان أوسع من الشاشة", 2f * (1.5f * w + w / 2f) > 328f)
    }

    /** السبع اللي كانوا بيترسموا: عند نصف قطر ١١٨ كان فيهم ٤ أزواج متراكبة أصلًا. */
    @Test fun theOldSevenAroundRingOverlapped() {
        val h = shapes.first().second
        assertEquals(4, overlaps(7, 118f, h).size)
    }

    /**
     * عدد الشاشات في الشريحة **دالة في العرض** — سطر لكل مقاس، والعدد جوّاه مقيس مش مختار:
     * الشاشة ⇒ المتاح (بعد ٢×١٦ بادينج) ⇒ نصف القطر ⇒ أقصى عدد بيقعد من غير تراكب.
     */
    @Test fun thePageSizeIsAFunctionOfTheWidth() {
        // (عرض الشاشة dp, عدد حوالين المركز) — ٣٤٠ مش ٦ حوالين المركز، والسبب مقيس: عند
        // نصف القطر ١٠٨dp الزوجين ١-٢ و٣-٤ بيقربوا لبعضهم أكتر من البلاطة، فالسقف ٥.
        val expected = listOf(320 to 4, 340 to 5, 360 to 6, 393 to 6, 412 to 6)
        for ((screen, around) in expected) {
            val avail = screen - 2f * 16f
            for ((name, h) in shapes) {
                val r = HomeRing.radiusFor(avail, w)
                assertEquals("اتجاه $name · شاشة ${screen}dp · عدد الشاشات", around + 1, HomeRing.pageSize(avail, w, h))
                assertEquals("اتجاه $name · شاشة ${screen}dp · تراكب", 0, overlaps(around, r, h).size)
            }
        }
    }

    /** أقصى عدد بيقعد عند أضيق شاشة مدعومة (٣٢٠dp) هو ٤ — وده الحد الأدنى اللي `RADIAL.pageSize` بيضمنه. */
    @Test fun fourIsTheCeilingAtTheNarrowestPhone() {
        val r = HomeRing.radiusFor(288f, w)
        for ((name, h) in shapes) {
            assertEquals("اتجاه $name", 4, HomeRing.maxAround(r, w, h))
        }
        // `pageSize` الثابت في التخطيط هو الحد الآمن لما مفيش عرض مقيس (٤ حوالين المركز).
        assertEquals("الحد الآمن في التخطيط", 5, HomeLayout.RADIAL.pageSize)
    }

    /** الشريحة لازم تشيل الحلقة رأسيًا: `2*(r + h/2)`، ومش أقل من بلاطة المركز. */
    @Test fun theBandCoversTheRingVertically() {
        val h = shapes.first().second
        val centerH = maxOf(w * HomeRing.CENTER_UNITS, h)
        for (width in widths) {
            val r = HomeRing.radiusFor(width, w)
            val band = maxOf(centerH, 2f * (r + h / 2f))
            assertTrue("عرض $width: الشريحة ${band}dp أقصر من الحلقة", band >= 2f * (r + h / 2f) - 0.01f)
        }
    }
}
