/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.os.Bundle
import android.os.SystemClock
import android.view.Choreographer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * مضيف القياس بتاع HarmonyProbe: نشاط واحد بيعرض شاشة واحدة في المرة.
 *
 * ليه نشاط واحد وليس ٧١: ActivityScenario لكل شاشة معناه ٧١ عملية إنشاء نشاط — بطيء وبيدخّل
 * ضجيج على الرقم اللي بنقيسه. النشاط بيفضل موجود، واللي بيتغيّر هو المحتوى.
 *
 * الرقم اللي بيتسجّل: من لحظة طلب العرض (قبل تغيير الحالة) لحد **الإطار اللي بعده** —
 * إطارين مش إطار واحد، لأن أول إطار ممكن يكون الإطار اللي لسه بيعمل recomposition.
 *
 * الحقنة: [plantedMs] نوم مقصود **جوه مسار التركيب** (على الخيط الرئيسي، قبل ما الإطار
 * يتولّد)، مش بعد الإطار. يعني الإطار بيتأخر فعلًا، والقياس بيمسك التأخير لأنه حصل في
 * نفس المسار اللي بيقيسه — مش مجرد عداد بيثبت إنه شغال.
 */
class HarmonyProbeActivity : ComponentActivity() {
    private var which by mutableIntStateOf(-1)
    private var plantedMs by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val i = which
            if (i >= 0) {
                val defs = Registry.all()
                if (i < defs.size) {
                    val p = plantedMs
                    if (p > 0) {
                        // الحقنة: الخيط الرئيسي بيتحبس جوه التركيب، فالإطار اللي هيرسم الشاشة بيتأخر.
                        SystemClock.sleep(p.toLong())
                    }
                    defs[i].content()
                }
            }
        }
    }

    /** يعرض الشاشة رقم [index] وينادي [onFirstFrame] برقم المللي ثانية. */
    fun showScreen(index: Int, planted: Int, onFirstFrame: (Double) -> Unit) {
        val t0 = System.nanoTime()
        runOnUiThread {
            plantedMs = planted
            which = index
            Choreographer.getInstance().postFrameCallback {
                Choreographer.getInstance().postFrameCallback {
                    onFirstFrame((System.nanoTime() - t0) / 1_000_000.0)
                }
            }
        }
    }

    /** نص الـprobe للشاشة المعروضة — بيتنفذ على خيط الواجهة ويرمي لو البيانات ناقصة. */
    fun probeText(index: Int): String {
        val defs = Registry.all()
        return if (index in defs.indices) defs[index].probe() else ""
    }
}
