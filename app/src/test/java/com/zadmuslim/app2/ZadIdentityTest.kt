/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قياس نظام الهوية نفسه — مش الشاشات. كل رقم في التقرير بيطلع من هنا.
 *
 * الاختبار ده على الـJVM (بلا أندرويد وبلا Robolectric) لأنه بيقيس حساب ألوان وخطوط وحركة،
 * والحساب ده هو اللي الشاشة بترسمه: نفس الدالة [ZadIdentity.roles] هي اللي بتغذّي [ZadIdentity.palette].
 *
 * الحدود المقيسة:
 *  - الحبر: تباينه على أرضيته ≥ عتبة الاتجاه.
 *  - الحبر الباهت: ≥ هدف الاتجاه (أ ٤٫٥ · ب ٧ · ج ٥٫٥)، ومش بيزيد عن السقف فيبان زي الحبر العادي.
 *  - لون السمة: ≥ ٣:١ (حد الرسم الكبير).
 *  - الحد (الشعرة): بين ١٫١ و٢٫٠ — بيبان ومش بيبقى حبر تاني.
 */
class ZadIdentityTest {

    private val directions = ZadIdentity.ALL
    private val themes = Themes22.SPEC

    @Test fun everyDirectionHasSevenTypeStepsWithLineHeights() {
        assertEquals("اتجاهات النظام", 3, directions.size)
        for (d in directions) {
            val steps = d.type.steps
            assertEquals("عدد الأدوار في " + d.id, ZadIdentity.Role.values().size, steps.size)
            assertTrue("السلّم لازم ٦ أدوار على الأقل + دور القرآن", steps.size >= 7)
            var prevSize = 0f
            for (i in 0 until 6) {
                val s = steps[i]
                assertTrue("حجم غير تصاعدي في " + d.id + " عند " + i, s.size > prevSize)
                assertTrue("ارتفاع سطر مش أكبر من الحجم في " + d.id + " عند " + i, s.line > s.size)
                prevSize = s.size
            }
            println("TYPE " + d.id + " " + steps.joinToString(" ") { it.size.toInt().toString() + "/" + it.line.toInt() })
        }
    }

    @Test fun theTwoMoodsDifferInLeadingNotOnlyInColour() {
        val a = ZadIdentity.A.type.steps.map { it.leading }
        val b = ZadIdentity.B.type.steps.map { it.leading }
        val c = ZadIdentity.C.type.steps.map { it.leading }
        // متوسط ارتفاع السطر: «ورق» أوسع من «عمق» بفرق ملموس، و«قوس» بينهما.
        val ma = a.average()
        val mb = b.average()
        val mc = c.average()
        println("LEADING A=%.3f B=%.3f C=%.3f".format(ma, mb, mc))
        assertTrue("«ورق» لازم يكون أوسع ارتفاع سطر من «عمق»", ma > mb + 0.10)
        assertTrue("«قوس» بين الاتنين", mc in (mb + 0.02)..(ma - 0.02))
    }

    @Test fun theThreeDirectionsDifferOnTheAxesThatShowOnScreen() {
        val axes = listOf<(ZadIdentity.Direction) -> Any>(
            { it.enterMs },
            { it.riseDp },
            { it.scaleFrom },
            { it.radiusCapDp },
            { it.mutedTarget },
            { it.raiseMix },
            { it.rowPadDp },
            { it.grid },
            { it.arch },
            { it.cardPadDp },
        )
        val a = ZadIdentity.A
        val b = ZadIdentity.B
        val c = ZadIdentity.C
        val ab = axes.count { it(a) != it(b) }
        val ac = axes.count { it(a) != it(c) }
        val bc = axes.count { it(b) != it(c) }
        println("AXES a/b=" + ab + " a/c=" + ac + " b/c=" + bc + " of " + axes.size)
        assertTrue("أ و ب لازم يختلفوا في ٦ محاور على الأقل", ab >= 6)
        assertTrue("أ و ج لازم يختلفوا في ٦ محاور على الأقل", ac >= 6)
        assertTrue("ب و ج لازم يختلفوا في ٦ محاور على الأقل", bc >= 6)
    }

    @Test fun everyThemeClearsItsInkThresholdInEveryDirection() {
        var worstInk = 99.0
        var worstPrimary = 99.0
        var worstMuted = 99.0
        var lowestBorder = 99.0
        var highestBorder = 0.0
        var n = 0
        for (d in directions) {
            for (t in themes) {
                val r = ZadIdentity.roles(t, d)
                n++
                worstInk = minOf(worstInk, r.inkContrast)
                worstMuted = minOf(worstMuted, r.mutedContrast)
                worstPrimary = minOf(worstPrimary, r.primaryContrast)
                lowestBorder = minOf(lowestBorder, r.borderContrast)
                highestBorder = maxOf(highestBorder, r.borderContrast)
                assertTrue("حبر " + t.name + " في " + d.id + " = " + r.inkContrast, r.inkContrast >= d.inkMin)
                assertTrue(
                    "حبر باهت " + t.name + " في " + d.id + " = " + r.mutedContrast + " والهدف " + d.mutedTarget,
                    r.mutedContrast >= d.mutedTarget - 0.05,
                )
                assertTrue("لون السمة " + t.name + " في " + d.id + " = " + r.primaryContrast, r.primaryContrast >= 3.0)
                assertTrue("الحد " + t.name + " في " + d.id + " = " + r.borderContrast, r.borderContrast > 1.10)
                assertTrue("الحد بقى حبر تاني " + t.name + " في " + d.id, r.borderContrast < 2.0)
                assertTrue("صبغة الحبر الباهت فوق السقف " + t.name + " في " + d.id, r.mutedAlpha <= d.mutedCap + 0.0001f)
            }
        }
        assertEquals("عدد التركيبات المقيسة (٢٢ سمة × ٣ اتجاهات)", 66, n)
        println(
            "CONTRAST combos=" + n + " ink_min=%.2f muted_min=%.2f primary_min=%.2f border=%.2f..%.2f".format(
                worstInk, worstMuted, worstPrimary, lowestBorder, highestBorder,
            )
        )
    }

    @Test fun theMutedInkIsStrongerInBAndWeakerInA() {
        val worst = HashMap<String, Double>()
        for (d in directions) {
            worst[d.id] = themes.minOf { ZadIdentity.roles(it, d).mutedContrast }
        }
        println("MUTED_FLOOR " + worst)
        assertTrue("«عمق» لازم حبره الباهت أقوى من «ورق»", worst.getValue("B") > worst.getValue("A") + 1.5)
        assertTrue("«قوس» بين الاتنين", worst.getValue("C") in (worst.getValue("A") + 0.3)..(worst.getValue("B") - 0.3))
    }

    @Test fun theRaisedSurfaceIsFlatInPaperAndLiftedInTheOthers() {
        val t = themes.first { it.mode == "light" }
        assertEquals("«ورق» مصمت: مفيش سطح مرفوع", 1.0, ZadIdentity.roles(t, ZadIdentity.A).raiseContrast, 0.0001)
        assertTrue("«عمق» بيرفع السطح", ZadIdentity.roles(t, ZadIdentity.B).raiseContrast > 1.05)
        assertTrue("«قوس» بيرفع أقل من «عمق»", ZadIdentity.roles(t, ZadIdentity.C).raiseContrast < ZadIdentity.roles(t, ZadIdentity.B).raiseContrast)
    }

    @Test fun theSpacingScaleGrowsAndIsShared() {
        val s = DesignTokens.SPACE
        assertTrue("سلّم المسافات لازم ٨ درجات على الأقل", s.size >= 8)
        for (i in 1 until s.size) assertTrue("درجة مسافة مش تصاعدية عند " + i, s[i] > s[i - 1])
        // الاتجاهات بتختار درجات من نفس السلّم، مش سلالم مختلفة.
        for (d in directions) {
            assertTrue("هامش صف خارج السلّم: " + d.id, s.any { it.toFloat() == d.rowPadDp })
            assertTrue("فاصل مجموعات خارج السلّم: " + d.id, s.any { it.toFloat() == d.sectionGapDp })
        }
    }

    @Test fun theMotionRhythmIsOrderedAndShort() {
        for (d in directions) {
            assertTrue("الضغط أسرع من الانتقال " + d.id, d.pressMs < d.switchMs)
            assertTrue("الانتقال مش أطول من الدخول " + d.id, d.switchMs <= d.enterMs)
            assertTrue("أقصى مدة في الاتجاه " + d.id, d.enterMs <= 400)
            assertTrue("أقل مدة " + d.id, d.pressMs >= 80)
            assertTrue("تتابع موجب " + d.id, d.staggerMs > 0)
            assertTrue("الدخول بيصعد " + d.id, d.riseDp > 0f)
            assertTrue("التصغير في نطاق معقول " + d.id, d.scaleFrom in 0.90f..1.0f)
        }
        // «عمق» أسرع من «ورق»: الحركة جزء من المزاج مش تفصيلة.
        assertTrue(ZadIdentity.B.enterMs < ZadIdentity.A.enterMs)
        assertTrue(ZadIdentity.B.riseDp > ZadIdentity.A.riseDp)
        assertEquals("«ورق» بلا تصغير", 1.0f, ZadIdentity.A.scaleFrom, 0.0001f)
    }

    @Test fun theIconSizesGrowInsideOneSet() {
        for (d in directions) {
            val sizes = listOf(d.iconInlineDp, d.iconRowDp, d.iconTileDp, d.iconHeroDp)
            for (i in 1 until sizes.size) assertTrue("مقاس أيقونة مش تصاعدي " + d.id, sizes[i] > sizes[i - 1])
            assertTrue("أصغر أيقونة " + d.id, d.iconInlineDp >= 16f)
        }
    }

    @Test fun theRadiusStaysInsideTheAllowedScale() {
        for (d in directions) {
            assertTrue("سقف الاستدارة خارج المقياس " + d.id, DesignTokens.radiusOk(d.radiusCapDp))
            for (t in themes) {
                val r = ZadIdentity.radiusDp(t, d)
                assertTrue("استدارة " + t.name + " في " + d.id + " = " + r, DesignTokens.radiusOk(r))
            }
        }
        // «قوس»: العلوى ضعف السفلى، ومقصوص على المقياس.
        val base = ZadIdentity.C.radiusCapDp
        assertTrue(ZadIdentity.archTopDp(base) > base)
        assertTrue(ZadIdentity.archBottomDp(base) < base)
        assertTrue(DesignTokens.radiusOk(ZadIdentity.archTopDp(base)))
    }

    @Test fun theQuranStepIsPinnedToTheRowHeightDecision() {
        // قرار المالك: صف الآية ٢٨dp. دور القرآن مثبّت على ١٨/٢٨ في كل الاتجاهات، فمفيش اتجاه بيكسر القرار.
        for (d in directions) {
            val q = d.type.of(ZadIdentity.Role.QURAN)
            assertEquals("حجم نص القرآن في " + d.id, 18f, q.size, 0.001f)
            assertEquals("ارتفاع سطر القرآن في " + d.id, 28f, q.line, 0.001f)
        }
    }
}
