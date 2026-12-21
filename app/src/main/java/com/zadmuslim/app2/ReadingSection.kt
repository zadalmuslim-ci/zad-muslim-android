/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow

/**
 * قسم «طرق القراءة» — **أول قسم في الإعدادات**، وفيه:
 * (١) سلّم الحجم الخمس درجات مع **معاينة حقيقية** لنفس النص بخطّه الفعلي وحجمه الفعلي،
 * (٢) الأنواع الثلاثة (مصحف · تفسير · كتب) كل واحد بحجمه المحفوظ،
 * (٣) الأوضاع الخمسة بأسمائها العربية ومعاينة لكل واحد.
 *
 * النص جاي كمعامل ([sample] للقرآن، [prose] للتفسير/الكتب) — الشاشة بترسم، مش بتروي.
 */
@Composable
fun ZadReadingSection(
    dark: Boolean,
    fonts: SkinCFonts,
    title: String,
    sample: String,
    prose: String,
    modes: List<DisplayModes.Mode>,
    onChanged: () -> Unit = {},
) {
    val p = SkinC.pal(dark)
    // النوع المحفوظ، مش المصحف ثابت: الاختيار بيفضل بعد ما الشاشة تتقفل وتتفتح.
    val startKind = remember { ReadingPrefs.kind() }
    var kind by remember { mutableStateOf(startKind) }
    var index by remember { mutableIntStateOf(ReadingPrefs.index(startKind)) }
    // 2026-12-13: كل اختيار هنا بيتكتب على القرص. اللي ما اتحفظش بيرجع للقيمة المحفوظة، والسطر ده
    // بيقول للمستخدم — قبل كده الاختيار كان بيتعرض على إنه اتحفظ وهو ما اتكتبش.
    var fail by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
                    .clip(RoundedCornerShape(SkinC.R.iconSquare))
                    .background(p.gold.copy(alpha = DesignTokens.ICON_SLOT_TINT_ALPHA)),
                contentAlignment = Alignment.Center,
            ) { Icon(ZadVectors.of(VIcon.READING), null, Modifier.size(SkinC.S.rowIcon), tint = p.gold) }
            Spacer(Modifier.width(SkinC.S.g12))
            Text(title, style = SkinC.style(SkinC.Role.TITLE, p.ink, fonts), maxLines = 1)
        }
        Spacer(Modifier.height(SkinC.S.g8))

        // (١) الأنواع الثلاثة — كل نوع بحجمه المحفوظ لوحده
        Row(Modifier.fillMaxWidth()) {
            ReadingPrefs.TextKind.values().forEachIndexed { i, k ->
                if (i > 0) Spacer(Modifier.width(SkinC.S.g8))
                val on = k == kind
                Box(
                    Modifier.weight(1f).heightIn(SkinC.S.touch).clip(RoundedCornerShape(SkinC.R.chip))
                        .background(if (on) p.gold else p.surface)
                        // تاج لكل نوع: العنصر بيتداس، فلازم اسم يتداس عليه من التست.
                        .testTag("read_kind_" + k.key)
                        // 2026-12-14: الاختيار هنا بيبان باللون بس، وبصمة القياس نصوص+تاجات ⇒ الشريحة
                        // كانت بتطلع «بلا أثر» وهي شغالة. `selected` بيخلي الحالة مقيسة بلا صور.
                        .semantics { selected = on }
                        .zadClickable {
                            kind = k
                            fail = SaveNote.prefs(ReadingPrefs.setKind(k))
                            index = ReadingPrefs.index(k)
                            onChanged()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        k.label,
                        style = SkinC.style(SkinC.Role.CAPTION, if (on) p.bg else p.inkSoft, fonts),
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(SkinC.S.g12))

        // (٢) سلّم الحجم + المعاينة الحقيقية
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ReadingPrefs.steps().forEachIndexed { i, sp ->
                if (i > 0) Spacer(Modifier.width(SkinC.S.g8))
                val on = i == index
                Box(
                    Modifier.weight(1f).heightIn(SkinC.S.touch).clip(RoundedCornerShape(SkinC.R.chip))
                        .background(if (on) p.gold.copy(alpha = DesignTokens.ICON_SLOT_TINT_ALPHA) else p.surface)
                        .border(
                            dpx(DesignTokens.DIVIDER_DP),
                            if (on) p.gold else p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                            RoundedCornerShape(SkinC.R.chip),
                        )
                        .testTag("read_size_" + i)
                        .semantics { selected = on }
                        .zadClickable {
                            fail = SaveNote.prefs(ReadingPrefs.setIndex(kind, i))
                            index = ReadingPrefs.index(kind)
                            onChanged()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(Digits.num(sp), style = SkinC.style(SkinC.Role.LABEL, if (on) p.gold else p.inkSoft, fonts))
                }
            }
        }
        Spacer(Modifier.height(SkinC.S.g8))
        // المعاينة: نفس النص، بنفس الخط، وبالحجم المختار بالظبط.
        Text(
            if (kind == ReadingPrefs.TextKind.MUSHAF) sample else prose,
            style = SkinC.style(SkinC.Role.CAPTION, p.ink, fonts).copy(
                fontFamily = if (kind == ReadingPrefs.TextKind.MUSHAF) (fonts.quran ?: fonts.regular) else fonts.regular,
                fontSize = spx(ReadingPrefs.SCALE[index].toFloat()),
                lineHeight = spx(ReadingPrefs.SCALE[index] * ReadingPrefs.LINE_RATIO),
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(SkinC.S.g12))
        // (٣) الأوضاع الخمسة بأسمائها العربية
        Row(Modifier.fillMaxWidth()) {
            // وضع العرض المحفوظ: الصف ده ما كانش بيعرض أي اختيار أصلًا (لا لون ولا semantics).
            var mode by remember { mutableStateOf(DisplayModes.read()) }
            modes.forEachIndexed { i, m ->
                if (i > 0) Spacer(Modifier.width(SkinC.S.g6))
                val onMode = m == mode
                Box(
                    Modifier.weight(1f).heightIn(SkinC.S.touch).clip(RoundedCornerShape(SkinC.R.chip))
                        .background(p.surface)
                        .border(
                            dpx(DesignTokens.DIVIDER_DP),
                            p.ink.copy(alpha = DesignTokens.DIVIDER_ALPHA),
                            RoundedCornerShape(SkinC.R.chip),
                        )
                        .testTag("read_mode_" + m.id)
                        .semantics { selected = onMode }
                        .zadClickable { fail = SaveNote.prefs(DisplayModes.write(m)); mode = m; onChanged() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(m.label, style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 1)
                }
            }
        }
        SaveNoteLine(fail, "read_save_note")
    }
}

