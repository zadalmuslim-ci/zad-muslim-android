/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.graphics.asAndroidBitmap
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ShotTest {
    @get:Rule val rule = createComposeRule()

    @Test fun licencesScreenShot() {
        Assets.oi = File("src/main/assets/oi_books.json").readText()
        rule.setContent { LicencesScreen() }
        val img = rule.onRoot().captureToImage().asAndroidBitmap()
        val out = TestPaths.out("screens/licenses.png")
        out.parentFile?.mkdirs()
        out.outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT=${out.path} ${out.length()} ${img.width}x${img.height}")
        org.junit.Assert.assertTrue("screenshot not written", out.isFile)
        org.junit.Assert.assertTrue("screenshot is empty", out.length() > 1000)
        org.junit.Assert.assertTrue("screenshot has no pixels", img.width > 0 && img.height > 0)
        PixelProof.assertHasInk(img, "licenses")
        println("PIXELS colors=${PixelProof.distinctColors(img)} ink=${PixelProof.nonWhite(img)}")
    }
}
