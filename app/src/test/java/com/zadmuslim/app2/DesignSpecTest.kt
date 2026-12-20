/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The design tokens and the 22 themes are data, so they are checked as data: no device, no pixels. */
class DesignSpecTest {
    @Test fun twentyTwoThemesWithTwentyTwoDistinctCombos() {
        assertEquals(22, Themes22.SPEC.size)
        assertEquals("layout+button+card must be unique per theme", 22, Themes22.distinctCombos())
        println("THEMES total=${Themes22.SPEC.size} distinct=${Themes22.distinctCombos()} dark=${Themes22.darkCount()} light=${Themes22.SPEC.size - Themes22.darkCount()}")
    }

    @Test fun everyRadiusIsOnTheScale() {
        val bad = Themes22.SPEC.filter { !DesignTokens.radiusOk(it.cardRadiusDp) }.map { it.name to it.cardRadiusDp }
        assertEquals(emptyList<Pair<String, Int>>(), bad)
        println("RADII used=${Themes22.SPEC.map { it.cardRadiusDp }.toSet().sorted()}")
    }

    @Test fun glassLevelsHavePositiveBlurAndRespectTheLayerCap() {
        assertEquals(3, DesignTokens.GLASS.size)
        assertTrue(DesignTokens.GLASS.all { it.blurDp > 0 })
        assertEquals(listOf(12, 20, 28), DesignTokens.GLASS.map { it.blurDp })
        assertTrue(DesignTokens.MAX_BLUR_LAYERS <= 3)
        println("GLASS " + DesignTokens.GLASS.joinToString { "${it.level}:${it.blurDp}dp" } + " cap=${DesignTokens.MAX_BLUR_LAYERS}")
    }

    @Test fun typeScaleNeverGoesBelowTwelve() {
        val sizes = listOf(DesignTokens.TEXT_CAPTION, DesignTokens.TEXT_LABEL, DesignTokens.TEXT_BODY,
            DesignTokens.TEXT_TITLE, DesignTokens.TEXT_HEADLINE)
        assertTrue(sizes.all { it >= DesignTokens.MIN_TEXT_SP })
        println("TYPE " + sizes + " min=${DesignTokens.MIN_TEXT_SP} lineHeight=${DesignTokens.LINE_HEIGHT}")
    }
}
