/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad

/**
 * تبويبات المكتبة الثلاثة (قرار المالك 2026-12-10): التصنيفات · الكتب · بحث النص.
 *
 * التبويب بيبدّل الجذر المعروض بس، والتنقّل جوه المكتبة (تصنيف ← كتاب ← جزء ← فصل ← نص) زي ما هو.
 * الاختيار بيتحفظ بمفتاح [KEY] في نفس المخزن المشفّر بتاع باقي الإعدادات، والكتابة على خيط منفصل
 * (V47: أى كتابة على خيط الرسم مرفوضة) — الاختيار أربع بايتات، والخيط المنفصل بيمنع حجز خيط الواجهة.
 */
object LibTabs {
    const val COUNT = 3
    const val KEY = "li_tab"

    val LABELS = listOf("التصنيفات", "الكتب", "بحث النص")

    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "libtab-writer").apply { isDaemon = true }
    }

    /** تثبيت الاختيار جوه التلات تبويبات — دالة نقية، عشان تتقاس على الـJVM بلا جهاز. */
    fun clamp(i: Int): Int = i.coerceIn(0, COUNT - 1)

    /** الاختيار المخزَّن؛ وقبل ما المخزن يبقى جاهز، أو لو القيمة بايظة، بيرجع ٠ (التصنيفات). */
    fun read(): Int = Guard.safe("libtab-read", 0) {
        val raw = CryptoStore.read(KEY)?.let { String(it) } ?: ""
        clamp(raw.toIntOrNull() ?: 0)
    }

    fun write(i: Int) {
        val v = clamp(i).toString()
        writer.execute {
            // 2026-12-13: الكتابة على خيط منفصل، فالنتيجة مالهاش مستدعي — بس ما بتتبلاش:
            // العدّاد في CryptoStore.commit بيسجلها، والسطر ده بيسجل الاسم.
            if (!Guard.safe("libtab-write", false) { CryptoStore.write(KEY, v.toByteArray()) }) {
                ErrLog.log("STATE", "libtab not saved: " + v)
            }
        }
    }
}

/**
 * الشريط العلوي: نص التبويب، والتبويب المختار بلون التمييز وخط تحته — طابع «تبويبات علوية» اللي في
 * السمات (`Themes22.kt`)، مش `TabRow` أندرويد الافتراضي.
 */
@Composable
fun LibTabBar(tab: Int, onPick: (Int) -> Unit, tag: String) {
    val accent = zadPalette().primary
    val ink = zadPalette().ink
    // قرار المالك 2026-12-11: الزجاج في كل حاجة — شريط التبويبات بقى سطح زجاج واحد، والخط تحت
    // التبويب المختار فضل زي ما هو (هو اللي بيقول مين المختار).
    val glassLevel = LocalGlassLevel.current ?: DesignTokens.GLASS.getOrNull(1) ?: DesignTokens.GLASS[0]
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = Pad.s4)
            .zadGlass(glassLevel, 20, zadPalette().surface, zadPalette().primary)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Pad.s4, vertical = dpx(ZadIdentity.space(1))),
        horizontalArrangement = Arrangement.spacedBy(Pad.s3)) {
        LibTabs.LABELS.forEachIndexed { i, label ->
            Column(Modifier.testTag(tag + "_tab_" + i)) {
                ZadTextButton({ onPick(i) }, Modifier.testTag(tag + "_tab_btn_" + i)) {
                    Text(label, fontSize = Type.label, color = if (i == tab) accent else ink.copy(alpha = 0.70f))
                }
                Box(
                    Modifier.fillMaxWidth().height(dpx(if (i == tab) 2f else 1f))
                        .background(if (i == tab) accent else ink.copy(alpha = 0.12f))
                        .testTag(tag + "_tab_rule_" + i)
                )
            }
        }
    }
}
