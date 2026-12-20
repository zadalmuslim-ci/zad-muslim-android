/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/**
 * جسر v2 → [ZadIdentity.Palette].
 *
 * ٢٦ ملف في التطبيق بيقروا `ZadIdentity.Palette`، وتغيير نوعه بيكسرهم كلهم. فبدل ما نغيّر النوع،
 * بنبني **نفس النوع** من قيم v2: الشاشة بتتحوّل بسطر واحد (`v2Palette` بدل `zadPalette`) و`ZadIdentity`
 * مبيتلمسش، والـ٢٢ سمة بتفضل شغالة لأن [V2.forTheme] بيحوّل كل سمة على أدوار v2.
 *
 * الاتجاه (أ/ب/ج) كان بيعدّل الحبر الباهت والحدود؛ v2 بيثبّت التباين من الطبقة نفسها:
 * الحبر عند v2 **١٦٫٨١:١** ليل و**١٦٫٠٢:١** نهار على الأرضية، وأعلى حد في الاتجاهات التلاتة هو
 * ١٠٫٠ (ب). فالوسيط `d` فاضل في التوقيع للتوافق، ومش بيغيّر لون — والفرق مسجّل في [DesignV2Test].
 */
@Composable
fun v2Palette(d: ZadIdentity.Direction = ZadIdentity.current): ZadIdentity.Palette {
    val theme = Theme22Material.active()
    return remember(theme.name, d.id) { v2PaletteOf(theme) }
}

/** نفس الحساب بلا Compose — بيتقاس في `DesignV2Test`. */
fun v2PaletteOf(theme: Themes22.Theme22): ZadIdentity.Palette {
    val v = V2.forTheme(theme)
    val ground = v.bg0
    val roles = ZadIdentity.Roles(
        page = v2Hex(v.bg0),
        surface = v2Hex(v.card),
        raised = v2Hex(v.bg2),
        ink = v2Hex(v.ink),
        inkMuted = v2Hex(v.ink2),
        primary = v2Hex(v.gold),
        onPrimary = v2Hex(v.goldInk),
        border = v2Hex(v.cardEdge),
        ground = v2Hex(ground),
        inkContrast = V2.contrast(v.ink, ground),
        mutedContrast = V2.contrast(v.ink2, ground),
        primaryContrast = V2.contrast(v.gold, ground),
        borderContrast = V2.contrast(v.cardEdge, ground),
        mutedAlpha = 1f,
        raiseContrast = V2.contrast(v.ink, v.bg2),
    )
    return ZadIdentity.Palette(roles)
}

/** خلفية الشاشة من الطبقة: نفس تدرّج v2 (bg1 → bg0) بدل تدرّج السمة. */
fun v2Background(theme: Themes22.Theme22): Brush =
    Brush.verticalGradient(*V2.forTheme(theme).backgroundStops().toTypedArray())

/** `#RRGGBB` من [Color] — [V2.hex] بتمشي في الاتجاه التاني (نص ← لون). */
fun v2Hex(c: Color): String {
    fun ch(f: Float): String =
        Math.round(f * 255f).coerceIn(0, 255).toString(16).padStart(2, '0').uppercase()
    return "#" + ch(c.red) + ch(c.green) + ch(c.blue)
}

/**
 * نص بأدوار v2 مع **نفس خط التطبيق**: الحجم وارتفاع السطر والوزن من [V2.textStyle]، والعائلة زي ما
 * هي (family = null). فتحويل نص الشاشة مش بيغيّر التايب فيس، بيغيّر المقاس والوزن بس.
 */
@Composable
fun V2Type(
    text: String,
    role: V2.Role,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    tag: String? = null,
    textAlign: TextAlign? = null,
) {
    Text(
        text = text,
        modifier = if (tag == null) modifier else modifier.testTag(tag),
        style = V2.textStyle(role, color),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
    )
}
