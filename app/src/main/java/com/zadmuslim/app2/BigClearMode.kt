/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/**
 * وضع «كبير وواضح» — شاشة واحدة لجد محمد وأخوه: **٣ أزرار بس** وزرار رجوع صغير.
 *
 * **قرارات مقيسة، مش ذوق:**
 * · كل هدف لمس **٩٦dp** (`DesignTokens.BIG_TOUCH_DP`) — ضعف الحد المسموح ٤٨، لأن الإيد مش متظبطة.
 * · الخط من توكنز الوضع الكبير: القيمة **٦٤sp**، التسمية **٢٨sp**، العنوان **٤٠sp**.
 * · **صفر عنصر ثانوي**: مفيش دوك، مفيش شرائح، مفيش عدّاد ورد، مفيش أيقونات زينة. كل عنصر على الشاشة
 *   إما زر من التلاتة أو زر الرجوع.
 * · التباين من [SkinC] (حبر غامق على أرضية فاتحة، أو العكس في الليل) — بيتقاس في التست، مش بالعين.
 *
 * المفتاح محفوظ في المخزن المشفّر (`big_clear`)، فالوضع بيفضل شغّال بعد ما التطبيق يتقفل.
 */
object BigClearPrefs {
    private const val KEY = "big_clear"

    /**
     * 2026-12-12 (عيب مقيس): المفتاح كان بيتكتب على القرص وخلاص — الشاشة بتقرا من [CryptoStore] مش من
     * حالة، فسطر «مفتوح / مقفول» ما كانش بيتغيّر بعد الضغط، والوضع ما كانش يتطبّق غير في التشغيل الجاي
     * (`LaunchedEffect(Unit)` في MainActivity). القيمة بقت مقروءة مرة واحدة من القرص، وكل الشاشات بتقرا
     * من الـstate — فالضغط بيبان في نفس اللحظة والوضع بيتطبّق أول ما المستخدم يرجع للرئيسية.
     */
    private val state = mutableStateOf(read())

    private fun read(): Boolean = Guard.safe("bigclear-read", false) {
        CryptoStore.read(KEY)?.let { String(it) } == "1"
    }

    fun isOn(): Boolean = state.value

    /** `false` = الحفظ فشل (والحالة على الشاشة بترجع للمحفوظ). */
    fun set(on: Boolean): Boolean {
        val ok = Guard.safe("bigclear-write", false) { CryptoStore.writeNow(KEY, (if (on) "1" else "0").toByteArray()) }
        state.value = if (ok) on else read()
        return ok
    }
}

/** ستايل الوضع الكبير: حجم من التوكنز، وزن ثقيل، وارتفاع سطر ١٫٢٥ عشان الحروف ما تتقصّش. */
private fun bigStyle(sp: Int, color: Color, fonts: SkinCFonts): TextStyle = TextStyle(
    color = color,
    fontSize = spx(sp.toFloat()),
    lineHeight = spx(sp * 1.25f),
    fontWeight = FontWeight.Bold,
    fontFamily = fonts.bold,
)

@Composable
fun BigClearScreen(
    dark: Boolean,
    fonts: SkinCFonts,
    nextLabel: String,
    nextName: String,
    nextTime: String,
    nextRemaining: String,
    mushafLabel: String,
    mushafPage: String,
    azkarLabel: String,
    azkarMeta: String,
    backLabel: String,
    onNextPrayer: () -> Unit = {},
    onMushaf: () -> Unit = {},
    onAzkar: () -> Unit = {},
    onExit: () -> Unit = {},
) {
    val p = SkinC.pal(dark)
    var pressed by remember { mutableStateOf(-1) }

    Column(
        // الأزرار بتقسّم الشاشة كلها بالوزن: مفيش فراغ ميت، وكل هدف لمس ضخم (الأساسي ضعف التانيين).
        Modifier.fillMaxSize().background(p.bg).padding(horizontal = SkinC.S.g16),
        verticalArrangement = Arrangement.Center,
    ) {
        // ١) الصلاة الجاية: الاسم والوقت بخط ضخم، والعدّاد تحته.
        BigButton(
            p, pressed == 0, DesignTokens.BIG_TOUCH_DP * 2,
            onClick = { pressed = 0; onNextPrayer() }, modifier = Modifier.weight(2f).testTag("bigclear_next"),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(nextLabel, style = bigStyle(DesignTokens.BIG_LABEL_SP, p.inkSoft, fonts), maxLines = 1)
                Spacer(Modifier.height(SkinC.S.g4))
                Text(nextTime, style = bigStyle(DesignTokens.BIG_VALUE_SP, p.ink, fonts), maxLines = 1, modifier = Modifier.testTag("bigclear_next_time"))
                Spacer(Modifier.height(SkinC.S.g2))
                Text(
                    nextName + " · " + nextRemaining,
                    style = bigStyle(DesignTokens.BIG_LABEL_SP, p.ink, fonts),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(SkinC.S.g16))

        // ٢) المصحف: آخر صفحة وقف عندها.
        BigButton(
            p, pressed == 1, DesignTokens.BIG_TOUCH_DP,
            onClick = { pressed = 1; onMushaf() }, modifier = Modifier.weight(1f).testTag("bigclear_mushaf"),
        ) {
            Row3(VIcon.MUSHAF, p) {
                Text(mushafLabel, style = bigStyle(DesignTokens.BIG_HEADLINE_SP, p.ink, fonts), maxLines = 1)
                Spacer(Modifier.height(SkinC.S.g2))
                Text(mushafPage, style = bigStyle(DesignTokens.BIG_LABEL_SP, p.inkSoft, fonts), maxLines = 1)
            }
        }
        Spacer(Modifier.height(SkinC.S.g16))

        // ٣) الأذكار.
        BigButton(
            p, pressed == 2, DesignTokens.BIG_TOUCH_DP,
            onClick = { pressed = 2; onAzkar() }, modifier = Modifier.weight(1f).testTag("bigclear_azkar"),
        ) {
            Row3(VIcon.AZKAR, p) {
                Text(azkarLabel, style = bigStyle(DesignTokens.BIG_HEADLINE_SP, p.ink, fonts), maxLines = 1)
                Spacer(Modifier.height(SkinC.S.g2))
                Text(azkarMeta, style = bigStyle(DesignTokens.BIG_LABEL_SP, p.inkSoft, fonts), maxLines = 1)
            }
        }

        Spacer(Modifier.height(SkinC.S.g24))
        // زر الرجوع: صغير عن قصد — هو الطريق الوحيد للخروج، ومش هدف أساسي.
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(SkinC.R.chip))
                .zadClickable(
                    indication = LocalIndication.current,
                    interactionSource = remember { MutableInteractionSource() },
                ) { onExit() }
                .testTag("bigclear_exit")
                .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                backLabel,
                style = SkinC.style(SkinC.Role.BODY, p.inkSoft, fonts),
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** زر كبير: حد رقيق + أرضية السطح + الظل الواحد، والارتفاع من التوكنز. */
@Composable
private fun BigButton(
    p: SkinC.Pal,
    pressed: Boolean,
    minDp: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = dpx(minDp.toFloat()))
            .clip(RoundedCornerShape(SkinC.R.card))
            .background(p.surface)
            .border(
                dpx(DesignTokens.DIVIDER_DP),
                if (pressed) p.gold else p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                RoundedCornerShape(SkinC.R.card),
            )
            .zadClickable(
                indication = LocalIndication.current,
                interactionSource = remember { MutableInteractionSource() },
            ) { onClick() }
            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
            .padding(SkinC.S.g16),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** أيقونة + نص جنب بعض في صف واحد — الأيقونة من المجموعة الواحدة، والحجم من التوكنز. */
@Composable
private fun Row3(icon: VIcon, p: SkinC.Pal, text: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            ZadVectors.of(icon),
            null,
            Modifier.size(dpx(DesignTokens.BIG_TOUCH_DP.toFloat() / 2f)),
            tint = p.gold,
        )
        Spacer(Modifier.width(SkinC.S.g16))
        Column(horizontalAlignment = Alignment.Start) { text() }
    }
}
