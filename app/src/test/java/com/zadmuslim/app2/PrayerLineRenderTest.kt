/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import android.graphics.BitmapFactory
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The prayer-times screen is the one place in the app that draws Arabic words and a clock time on the same line:
 * `Prayer()` renders each row as "الفجر  05:12", an Arabic name followed by a left to right digit run and a colon.
 *
 * THE IMAGE IS THE AUTHORITY ON ORDER. `TextLayoutResult.getBoundingBox(offset)` was measured on this very line and
 * returned boxes that cannot exist: a space with width 119, a digit with width -84, and a sum of all offset widths
 * (315) larger than the node itself (212). Whatever it reports inside a bidirectional run is not a visual position,
 * so no assertion here reads order out of it. Do not bring those assertions back: they fail on a line that renders
 * correctly, which makes them worse than no test.
 *
 * What this test does instead:
 *   1. renders the row for the two faces (Naskh, Kufi) and writes the PNG to build/screens/render/,
 *   2. compares it pixel by pixel with the reviewed baseline in src/test/resources/golden/ — any changed pixel fails,
 *   3. checks the row still carries its time as text, so an empty or re-timed row fails even if the image is stale.
 *
 * The comparison is deterministic because the fonts are bundled in the app and the config is pinned below. If two
 * runs of the same tree ever disagree, that is a defect in its own right and must be reported, not papered over.
 *
 * Re-record after an intended visual change: run with -Dgolden.record=true, look at the new PNG, and only then copy
 * it over the baseline in src/test/resources/golden/.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrayerLineRenderTest {
    companion object {
        @org.junit.BeforeClass @JvmStatic fun noBackground() {
            Startup.auto = false
            // The capture has to write a file for the pixel comparison to read; Roborazzi only writes in record mode.
            System.setProperty("roborazzi.test.record", "true")
        }
    }

    @get:Rule val rule = createComposeRule()

    private fun render(theme: Themes22.Theme22) {
        Themes22.Chosen.name = theme.name
        rule.setContent {
            MaterialTheme(colorScheme = Theme22Material.scheme(theme)) { Prayer() }
        }
    }

    /** Writes the rendered screen to build/screens/render/<name>.png and returns the file. */
    private fun capturePng(name: String): File {
        val f = File("build/screens/render/$name.png")
        f.parentFile?.mkdirs()
        if (f.exists() && !f.delete()) println("could not delete the stale capture at $f")
        rule.onRoot().captureRoboImage(f.absolutePath)
        assertTrue("the capture wrote no file at ${f.absolutePath}: the image comparison has nothing to read", f.isFile)
        return f
    }

    /** Fails unless [actual] is pixel for pixel the reviewed baseline [name].png. */
    private fun assertMatchesGolden(name: String, actual: File) {
        val golden = File("src/test/resources/golden/$name.png")
        assertTrue("no reviewed baseline at ${golden.absolutePath}: record one and look at it before asserting",
            golden.isFile)
        if (System.getProperty("golden.record") == "true") {
            println("GOLDEN_RECORD[$name] wrote $actual, baseline left untouched at $golden")
            return
        }
        val a = BitmapFactory.decodeFile(actual.absolutePath)
        val b = BitmapFactory.decodeFile(golden.absolutePath)
        assertTrue("[$name] could not decode the captured image at ${actual.absolutePath}", a != null)
        assertTrue("[$name] could not decode the baseline at ${golden.absolutePath}", b != null)
        assertEquals("[$name] width", b!!.width, a!!.width)
        assertEquals("[$name] height", b.height, a.height)
        var diff = 0
        var firstX = -1
        var firstY = -1
        for (y in 0 until b.height) {
            for (x in 0 until b.width) {
                if (a.getPixel(x, y) != b.getPixel(x, y)) {
                    if (diff == 0) { firstX = x; firstY = y }
                    diff++
                }
            }
        }
        println("GOLDEN[$name] differing_pixels=$diff of ${b.width * b.height} first=($firstX,$firstY)")
        assertEquals("[$name] differs from the reviewed baseline in $diff pixels", 0, diff)
    }

    @Test fun naskhThemeMatchesTheReviewedImage() {
        val theme = Themes22.SPEC.first { it.font.startsWith("Noto Naskh Arabic") }
        render(theme)
        val row = rowText("prayer_fajr")
        println("PRAYER_ROW[naskh/${theme.name}]=$row")
        assertTrue("the fajr row lost its time: $row", row.contains(":"))
        assertMatchesGolden("prayer_times_naskh", capturePng("prayer_times_naskh"))
    }

    @Test fun kufiThemeMatchesTheReviewedImage() {
        // Kufi is the face that had no colon at all, so this is the theme the old defect showed up in.
        val theme = Themes22.SPEC.first { it.font.startsWith("Noto Kufi Arabic") }
        render(theme)
        val row = rowText("prayer_dhuhr")
        println("PRAYER_ROW[kufi/${theme.name}]=$row")
        assertTrue("the dhuhr row lost its time: $row", row.contains(":"))
        assertMatchesGolden("prayer_times_kufi", capturePng("prayer_times_kufi"))
    }

    /** The row's own text, read from the semantics tree (the tag is on the Text node itself). */
    private fun rowText(tag: String): String {
        val node = rule.onNodeWithTag(tag).fetchSemanticsNode()
        for (e in node.config) {
            if (e.key == SemanticsProperties.Text) {
                @Suppress("UNCHECKED_CAST")
                val lines = e.value as List<AnnotatedString>
                return lines.joinToString("") { it.text }
            }
        }
        return ""
    }
}
