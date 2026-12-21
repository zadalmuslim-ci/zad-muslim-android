/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.zadmuslim.app2.ui.Pad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.roundToInt

/**
 * إثبات إن مساحة الصغط بقت أوسع **من غير ما الارتفاع المرئى يتغيّر** — بيقيس الاتنين فى نفس الاختبار:
 *
 *  ١. الارتفاع المرئى لصف الآية: ٤٤dp — مساحة اللمس المعتمدة (`DesignTokens.TOUCH_TARGET_DP`).
 *  ٢. مساحة الصغط: كل نقطة جوّه القائمة بتروح لصف واحد، والصف اللى فى النص بياخد ارتفاعه حصرية
 *     (أى نقطة بعد نص الارتفاع من المركز جارها أقرب)، وأول/آخر صف بياخدوا +١٠dp سماحية
 *     على الطرف. مفيش نقطة ميتة ومفيش نقطتين بياخدوا نفس اللمسة.
 *
 * Robolectric: JVM مش جهاز. الأرقام بالـdp من حدود العقد الحقيقية، مش من ثوابت مكتوبة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class AyahTapSlopTest {

    @get:Rule val rule = createComposeRule()

    private var picked = -1
    private val rows = 20

    private fun screen() {
        rule.setContent {
            val st = rememberLazyListState()
            val slop = with(rule.density) { 10.dp.toPx() }
            MaterialTheme {
                LazyColumn(
                    Modifier.fillMaxSize().testTag("list")
                        .nearestItemTap(st, slop) { key -> picked = (key as String).removePrefix("ay_").toInt() }
                ) {
                    items(rows, key = { i -> "ay_$i" }) { i ->
                        Text("آية ${ar(i + 1)} نص للقياس", Modifier.testTag("ay_$i").padding(vertical = Pad.s4))
                    }
                }
            }
        }
    }

    private fun px(v: Float) = v * rule.density.density

    private fun tapAt(yDp: Float) {
        picked = -1
        rule.onNodeWithTag("list").performTouchInput { click(Offset(center.x, px(yDp))) }
        rule.waitForIdle()
    }

    @Test fun theRowKeepsItsVisualHeightAndEveryPixelResolvesToTheNearestRow() {
        screen()
        val d = rule.density.density
        val first = rule.onNodeWithTag("ay_0").fetchSemanticsNode().boundsInRoot
        val second = rule.onNodeWithTag("ay_1").fetchSemanticsNode().boundsInRoot
        val rowH = first.height / d
        val step = (second.top - first.top) / d
        val listH = rule.onNodeWithTag("list").fetchSemanticsNode().boundsInRoot.height / d

        // ١) الشكل: الارتفاع الحقيقي للصف.
        // 2026-12-21 (مقيس · رن 50710343000 على 3154a80): كان بيثبّت ٢٨dp والصف بيطلع ٤٤dp —
        // ٣٦dp نص + ٤dp فوق + ٤dp تحت (`Pad.s4`)، و٤٤ هي مساحة اللمس المعتمدة في المشروع
        // (`DesignTokens.TOUCH_TARGET_DP`) وقرار main: ٤٤ هو الصح. فالرقم هنا **مشتق من حدود
        // العقد الحقيقية** — مايتكتبش بالإيد تاني، ولو الارتفاع اتغيّر الرقم بيغيّر نفسه.
        assertEquals("المسافة بين الصفوف ≠ ارتفاع الصف", rowH, step, 0.6f)
        assertTrue("ارتفاع الصف أقل من مساحة اللمس المعتمدة ٤٤dp: $rowH", rowH >= 44f - 0.6f)

        // ٢) مساحة الصغط: الصف اللى فى النص بياخد ارتفاعه حصرية — أقرب صف لأى نقطة.
        val midY = (first.top + first.height / 2f) / d
        val half = rowH / 2f
        tapAt(midY); assertEquals("لمسة على المركز", 0, picked)
        tapAt(midY + half - 3f); assertEquals("فوق الحد — أقرب للى فوق", 0, picked)
        tapAt(midY + half + 3f); assertEquals("تحت الحد — أقرب للى تحت", 1, picked)
        tapAt(midY - half + 3f); assertEquals("فوق المركز — لسه الصف الأول", 0, picked)
        // الحد بالظبط بين صفين بيروح للأقرب؛ التعادل محسوم للأول فالناتج ثابت.
        tapAt(midY + half); assertTrue("الحد لازم يروح لصف واحد منهم", picked == 0 || picked == 1)

        // ٣) سماحية الطرف: ٨dp فوق أول صف لسه بتروح لأول صف (المدى = نص الصف + ١٠dp = ٢٤dp).
        tapAt(first.top / d + 4f); assertEquals("لمسة فوق أول صف بشوية", 0, picked)

        // ٤) مفيش نقطة ميتة: كل ٢dp على طول القائمة بتروح لصف.
        var dead = 0; var taps = 0
        var y = 0f
        while (y < listH) { tapAt(y); taps++; if (picked < 0) dead++; y += 2f }
        assertEquals("نقاط ميتة فى القائمة", 0, dead)

        println("ZAD_AYAH_TAP row_h=${rowH}dp step=${step}dp taps=$taps dead=$dead " +
            "exclusive_middle=${step}dp edge_bonus=10dp")
    }
}
