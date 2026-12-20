/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * أرضية البطاقة على الـ٢٢ سمة: النص بيتقري، وحبر السمة مقروء، والبلوب مش بيبان من ورا البطاقة.
 *
 * الأرقام كلها من التوكنز اللي التطبيق بيرسم بيها فعلًا ([DesignTokens.BLOB_ALPHA_BLURRED] ·
 * [DesignTokens.CARD_TINT_MIN] · `DesignTokens.GLASS[0].tintAlpha`)، والتركيب بنفس ترتيب الرسم:
 * خلفية السمة ← البلوب ← أرضية البطاقة ← صبغة المستوى. فالتست بيمسك اللي بيترسم، مش رقم مكتوب فى تعليق.
 *
 * القياس قبل الإصلاح (نفس الحساب على الصبغتين القديمتين ٠٫٥٥ للبلوب و٠٫١٠ للبطاقة):
 *  - حبر السمة على البطاقة: ٥ مواضع تحت ٣:١ اللي بيحتاجها الخط الكبير (ليمون 2.53 و2.64 · ربيع 2.94 · يشم 2.94 · محيط 2.97).
 *  - البلوب من ورا البطاقة: الفرق بين «بطاقة فوق بلوب» و«بطاقة فوق خلفية» ٠٫٨٢ — البطاقة كانت شبه شفافة تمامًا.
 *  - النص العادى: أسوأ نسبة ٧٫٠١:١ (بعد الإصلاح ٩٫٠٠:١).
 */
class GlassCardContrastTest {

    @Test
    fun everyThemeIsReadableOnACard() {
        val fails = ArrayList<String>()
        for (t in Themes22.SPEC) {
            val ground = CardGround.worst(t)
            val body = Themes22.contrast(t.text, ground)
            if (body < 4.5) fails.add(t.name + ": نص " + fmt(body))
            val ink = Themes22.inkOn(t.primary, ground, 4.5)
            val inkRatio = Themes22.contrast(ink, ground)
            if (inkRatio < 4.5) fails.add(t.name + ": حبر السمة " + fmt(inkRatio))
        }
        assertEquals("سمة مش مقروءة على البطاقة", emptyList<String>(), fails)
        println("ZAD_CARD_CONTRAST themes=" + Themes22.SPEC.size + " fails=0")
    }

    @Test
    fun theBlobDoesNotShowThroughTheCard() {
        var worst = 0.0
        var worstName = ""
        for (t in Themes22.SPEC) {
            val level = DesignTokens.GLASS[0].tintAlpha
            val overBlob = CardGround.blend(
                t.surface, level,
                CardGround.blend(
                    t.surface, DesignTokens.CARD_TINT_MIN,
                    CardGround.blend(t.blob, DesignTokens.BLOB_ALPHA_BLURRED, t.bgTop)
                )
            )
            val overBg = CardGround.blend(
                t.surface, level,
                CardGround.blend(t.surface, DesignTokens.CARD_TINT_MIN, t.bgTop)
            )
            val ghost = abs(Themes22.contrast(overBlob, overBg) - 1.0)
            if (ghost > worst) {
                worst = ghost
                worstName = t.name
            }
        }
        println("ZAD_BLOB_GHOST worst=" + fmt3(worst) + " theme=" + worstName + " cap=0.25")
        assertTrue(
            "البلوب بيبان من ورا البطاقة على " + worstName + ": " + fmt3(worst),
            worst <= 0.25
        )
    }

    /** التوكنز نفسها: البلوب هادى والبطاقة ليها أرضية. الرقم لو اتغيّر بيتحمّر هنا قبل ما يتحمّر فى العين. */
    @Test
    fun theTokensStayInRange() {
        assertTrue("البلوب رجع قوى", DesignTokens.BLOB_ALPHA_BLURRED <= 0.35f)
        assertTrue("أرضية البطاقة رجعت شفافة", DesignTokens.CARD_TINT_MIN >= 0.40f)
        assertTrue("أرضية البطاقة أكبر من صبغة المستوى", DesignTokens.CARD_TINT_MIN > DesignTokens.GLASS[0].tintAlpha)
    }

    private fun fmt(v: Double): String = "%.2f".format(v)
    private fun fmt3(v: Double): String = "%.3f".format(v)
}
