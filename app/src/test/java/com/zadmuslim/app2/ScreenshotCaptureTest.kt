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
    compose.setContent { HijriScreen() }
    compose.onRoot().captureRoboImage("build/shots/hijri.png")
  }
}
