/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

/**
 * مساحة صغط أوسع من الصف بلا أى تغيير في الشكل.
 *
 * الصف بيفضل بنفس ارتفاعه المرئى (٢٨dp في سطر الآية)، واللمسة بتتحسب على **أقرب صف** لموضع الصباع،
 * بمساحة سماحية [slopPx] فوق وتحت. القاعدة:
 *  - كل نقطة جوّه القائمة بتتحوّل لصف واحد بالظبط: الأقرب مركزًا. مفيش نقطة ميتة ومفيش صفين بيتنافسوا.
 *  - النقطة اللى على الحد بين صفين بالظبط بتروح للأقرب؛ ولو المسافتين متساويتين بالحرف، الأول (اللى فوق) بيفوز،
 *    فالناتج ثابت ومش بيعتمد على ترتيب الرسم.
 *  - السحب مش بيتأثر: أى حركة تعدّى الـtouch slop بتخلّى [waitForUpOrCancellation] ترجّع null، فالسكرول بيمشى
 *    زى ما هو ومفيش لمسة بتتسجل.
 *
 * **الحد الهندسى المقيس:** في قائمة صفوفها متلاصقة كل ٢٨dp، أوسع مساحة *حصرية* للصف = ٢٨dp، لأن الجار أقرب
 * لأى نقطة بعد ١٤dp من المركز. السماحية بتزوّد المدى على أطراف القائمة بس (أول صف وآخر صف) + بتمنع الفراغات
 * بين الصفوف. عشان الصف ياخد ٤٨dp حصرية لازم يتلاصق كل ٤٨dp، وده بيزوّد طول القائمة ٢٠dp لكل آية.
 */
fun Modifier.nearestItemTap(state: LazyListState, slopPx: Float, onTap: (key: Any?) -> Unit): Modifier =
    pointerInput(state, slopPx) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // 2026-12-11: لو عنصر جوّه الصف خد اللمسة (ضغط كلمة في الآية)، الصف ما بيفتحش نافذته كمان.
            // من غير السطر ده، اللمسة الواحدة بتفتح نافذتين: معنى الكلمة ونافذة الآية.
            if (down.isConsumed) return@awaitEachGesture
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            val y = up.position.y
            val items = state.layoutInfo.visibleItemsInfo
            if (items.isEmpty()) return@awaitEachGesture
            val best = items.minByOrNull { abs(y - (it.offset + it.size / 2f)) } ?: return@awaitEachGesture
            val distance = abs(y - (best.offset + best.size / 2f))
            if (distance <= best.size / 2f + slopPx) {
                up.consume()
                onTap(best.key)
            }
        }
    }
