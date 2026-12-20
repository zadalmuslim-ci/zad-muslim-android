/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * One real screen, rendered from the app's own Compose tree on the JVM and written to a PNG.
 *
 * Why this file: the mockup renderer that produced the screens so far was a parallel Python drawing of the same
 * screen, so any defect it fixed was fixed in the mockup and not in the app. This test renders what ships.
 *
 * The PNG is written by the test itself (not by a record-mode capture tool) and then proven: the file exists,
 * has bytes, and its pixels are not a blank sheet. A white frame would pass every size check and prove nothing.
 *
 * Output: app/build/test-out/screens/render/themes22.png
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenRenderTest {
    companion object {
        @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false }
    }

    @get:Rule val rule = createComposeRule()

    @Test fun themes22Screen() {
        val t = Theme22Material.active()
        rule.setContent {
            MaterialTheme(colorScheme = Theme22Material.scheme(t)) { Themes22Screen() }
        }
        val img = rule.onRoot().captureToImage().asAndroidBitmap()
        val out = TestPaths.out("screens/render/themes22.png")
        out.parentFile?.mkdirs()
        out.outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("RENDER=${out.path} ${out.length()} ${img.width}x${img.height}")
        org.junit.Assert.assertTrue("render not written", out.isFile)
        org.junit.Assert.assertTrue("render is empty", out.length() > 1000)
        PixelProof.assertHasInk(img, "themes22")
        println("PIXELS colors=${PixelProof.distinctColors(img)} ink=${PixelProof.nonWhite(img)}")
    }
}
