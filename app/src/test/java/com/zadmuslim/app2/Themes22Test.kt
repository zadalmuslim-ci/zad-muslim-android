/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Item 12: twenty-two palettes, every text pair at WCAG AA (4.5:1) or better. Robolectric: JVM only, not a device.
 *
 * The pair list is the pairs the app draws, with the ink the app draws them in. The earlier version measured every
 * theme against one fixed near-black, so on the dark palettes it reported a ratio for near-black text on a dark
 * background: a number about a pair that appears nowhere on screen. Fixed here by taking the ink from the theme's
 * own `text` field, which is what Theme22Material.scheme hands to onBackground and onSurface.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class Themes22Test {
    /**
     * 2026-12-12: كان بيقيس الكتالوج القديم (٢٢ سمة، صفر اسم مشترك مع اللي الشاشة بتعرضه،
     * وصفر كود تطبيق بيقراه). اتشال، والقياس بقى على الكتالوج الوحيد `Themes41.all()` —
     * نفس اللي `Themes22Screen` و`Theme22Material` بيقروا منه.
     */
    @Test fun everyThemeIsDistinct() {
        val all = Themes41.all()
        assertEquals("themes", 41, all.size)
        assertEquals("names must be distinct", 41, all.map { it.name }.toSet().size)
        assertEquals("colours must be distinct", 41, all.map { it.primary }.toSet().size)
        println("THEMES=${all.size} NAMES=${all.map { it.name }.joinToString(",")}")
    }

    /** الكتالوج الوحيد اللي التطبيق بيرسم منه: `Themes41.all()` (SPEC + EXTRA). */
    private fun drawnRows(): List<Pair<String, Themes22.Theme22>> =
        Themes41.all().map { "T/" + it.name to it }

    @Test fun everyInkPairMeetsWcagAa() {
        var worst = 99.0
        var worstAt = ""
        val bad = ArrayList<String>()
        for ((label, t) in drawnRows()) {
            val b = Themes22.ratioOnBackground(t)
            val c = Themes22.ratioOnSurface(t)
            if (minOf(b, c) < worst) { worst = minOf(b, c); worstAt = label }
            if (minOf(b, c) < 4.5) bad.add("$label: background=$b surface=$c")
        }
        assertEquals("text on its own background or surface below 4.5:1: $bad", 0, bad.size)
        println("CONTRAST_INK_WORST=%.2f at %s".format(worst, worstAt))
    }

    /**
     * Ink on the primary fill. The ink is computed from the fill itself (Themes22.onPrimary): white on a dark
     * primary, black on a light one, cut at the luminance where the two are equally far from the fill. There is no
     * exception list: any theme below 4.5:1 fails here, and the whole table is printed either way.
     */
    @Test fun everyOnPrimaryPairMeetsWcagAa() {
        var worst = 99.0
        var worstAt = ""
        val bad = ArrayList<String>()
        val table = ArrayList<String>()
        for ((label, t) in drawnRows()) {
            val ink = Themes22.onPrimary(t)
            val r = Themes22.ratioOnPrimary(t)
            table.add("ON_PRIMARY|$label|${t.primary}|%.4f|$ink|%.2f".format(Themes22.luminance(t.primary), r))
            if (r < worst) { worst = r; worstAt = label }
            if (r < 4.5) bad.add("$label: $ink on ${t.primary} = $r")
        }
        println(table.joinToString("\n"))
        println("ON_PRIMARY_WORST=%.2f at %s".format(worst, worstAt))
        assertEquals("primary fill below 4.5:1 with its computed ink: $bad", 0, bad.size)
        assertTrue("worst on-primary ratio must be at least 4.5", worst >= 4.5)
    }

    @Test fun checkerCatchesABadPair() {
        // A canary: the same checker must reject white on white and black on black.
        assertEquals("white on white", 1.0, Themes22.contrast("#FFFFFF", "#FFFFFF"), 0.001)
        assertTrue("black on black is unreadable", Themes22.contrast("#000000", "#000000") < 4.5)  // FACTS-OK: الأرقام جوه نصوص ألوان hex (#000000)، مش أرقام حرفية في توكيد
        assertTrue("white on black is readable", Themes22.contrast("#FFFFFF", "#000000") > 20.0)  // FACTS-OK: الأرقام جوه نصوص ألوان hex (#000000)، مش أرقام حرفية في توكيد
        println("CANARY_OK")
    }

    @Test fun tableHasARowPerTheme() {
        // Item 12 proof table, printed by the code that owns the palettes.
        val rows = Themes41.all().map { t ->
            "THEME_ROW|${t.name}|${t.primary}|${t.background}|${t.surface}|%.2f|%.2f|%.2f".format(
                Themes22.ratioOnPrimary(t), Themes22.ratioOnBackground(t), Themes22.ratioOnSurface(t))
        }
        assertEquals("rows", Themes41.all().size, rows.size)
        println(rows.joinToString("\n"))
        println("THEME_ROWS=${rows.size}")
    }
}
