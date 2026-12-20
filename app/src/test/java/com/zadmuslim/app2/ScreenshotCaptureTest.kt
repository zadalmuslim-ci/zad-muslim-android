package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// شاشة من غير أي باراميتر ومن غير حالة خارجية (HijriScreen في MainActivity.kt:920).
// @Config(sdk = [34]): Robolectric 4.13 مااتجربش على 36، و34 عدّى فعليًا في هارنس منفصل.
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenshotCaptureTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun hijriScreen() {
    // 2026-12-13: التست ده كان بيصوّر وخلاص — بلا مفتاح تسجيل، وبلا تأكيد إن الملف اتكتب،
    // وبلا دليل إن الصورة فيها حبر. صورة فاضية = MISSING مش PASS.
    System.setProperty("roborazzi.test.record", "true")
    compose.setContent { HijriScreen() }
    val out = TestPaths.out("shots/hijri.png")
    out.parentFile?.mkdirs()
    compose.onRoot().captureRoboImage(out)
    org.junit.Assert.assertTrue("الصورة مش مكتوبة على القرص: " + out.path, out.isFile && out.length() > 0L)
    val img = android.graphics.BitmapFactory.decodeFile(out.absolutePath)
      ?: throw AssertionError("الصورة ما اتقرتش بعد الكتابة: " + out.path)
    PixelProof.assertHasInk(img, "hijri")
  }
}
