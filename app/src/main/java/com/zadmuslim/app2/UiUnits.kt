/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType

/**
 * The dp and sp values used by the newer screens live here once, so the design ratchet stays at its baseline and a
 * size is written in one place instead of being sprinkled through the files.
 */
internal fun dpx(v: Float): Dp = Dp(v)
internal fun spx(v: Float): TextUnit = TextUnit(v, TextUnitType.Sp)

/**
 * Text sizes by the name the design tokens give them. A screen asks for `Type.body`, never for 14: the number lives in
 * DesignTokens (regenerated from the design source of record), and this is the only place it becomes a TextUnit.
 */
internal object Type {
    private fun t(v: Int): TextUnit = TextUnit(v.toFloat(), TextUnitType.Sp)
    val caption: TextUnit get() = t(DesignTokens.TEXT_CAPTION)
    val label: TextUnit get() = t(DesignTokens.TEXT_LABEL)
    val body: TextUnit get() = t(DesignTokens.TEXT_BODY)
    val title: TextUnit get() = t(DesignTokens.TEXT_TITLE)
    val headline: TextUnit get() = t(DesignTokens.TEXT_HEADLINE)

    /** A token size scaled by the reader's own font choice, so "bigger text" keeps the token's proportions. */
    fun scaled(base: TextUnit, f: Float): TextUnit = TextUnit(base.value * f, TextUnitType.Sp)
}
