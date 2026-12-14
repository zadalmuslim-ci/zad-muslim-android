/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * لقطات بكسل حقيقية للميزتين — Robolectric NATIVE، من `decorView` بتاع [MainActivity] نفسه:
 * نفس الشجرة اللي على الجهاز، بنفس الخطوط والألوان والمسافات.
 *
 * اللي بتصوّره:
 *  · الرئيسية وفيها «ورد النهاردة» والشعلة (مقفولة الحرف).
 *  · اللوحة مفتوحة على الرئيسية.
 *  · القارئ (المصحف) مقفول ومفتوح — الحرف موجود فوقه وما بيمنعش قلب الصفحة.
 *  · شاشة تالتة (الإعدادات) مقفولة ومفتوحة.
 *  · الرئيسية قبل السحب لتحت وبعده بعد ما اليوم يتغيّر.
 *
 * كل صورة بتتكتب مرتين: `/tmp/shots/` (خطوة جمع اللقطات في `gates.yml`) و`build/test-results/`
 * (اللي `single-test.yml` بيرفعه كأرتيفاكت، فالوكلاء بيشوفوا الصور بلا توكن).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WardShotsTest {

    companion object {
        @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false }
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        val a: Activity = rule.activity
        val root = a.window.decorView
        if (root.width == 0 || root.height == 0) {
            root.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(822, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(1782, android.view.View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, 822, 1782)
        }
        val w = if (root.width > 0) root.width else 822
        val h = if (root.height > 0) root.height else 1782
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        val out = File("/tmp/shots/$name.png")
        out.parentFile?.mkdirs()
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val copy = File("build/test-results/testDebugUnitTest/shots/$name.png")
        copy.parentFile?.mkdirs()
        copy.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT=$name ${w}x${h} bytes=${out.length()}")
        assertTrue("لقطة فاضية: $name", out.length() > 2000)
    }

    private fun openPanel() {
        EdgePanel.open.value = true
        rule.waitForIdle()
        rule.onNodeWithTag("edge_panel").assertExists()
    }

    private fun closePanel() {
        EdgePanel.open.value = false
        rule.waitForIdle()
    }

    private fun pullDown() {
        rule.onNodeWithTag("home_scroller").performTouchInput {
            down(Offset(centerX, top + 10f))
            moveBy(Offset(0f, 150f))
            moveBy(Offset(0f, 150f))
            moveBy(Offset(0f, 150f))
            moveBy(Offset(0f, 150f))
            up()
        }
        rule.waitForIdle()
    }

    @Test fun captureTheWardAndTheHandle() {
        WardDay.forget()
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        assertTrue("المحتوى ما اتحمّلش: ready=" + Data.ready.value, Data.ready.value)
        CorpusImport.skipped = true
        try { rule.waitUntil(UiWait.CAP_MS) { Packs.ready } } catch (e: Throwable) { }
        rule.waitForIdle()

        // ١) الرئيسية: الشعلة والبطاقة والحرف مقفول.
        rule.onNodeWithTag("edge_handle").assertExists()
        shot("ward_01_home_closed")

        // ٢) اللوحة مفتوحة فوق الرئيسية.
        openPanel()
        shot("ward_02_home_panel")
        closePanel()

        // ٣) «خلصت وردي» — الشعلة بتبقى ١ وبتظهر على أول شاشة.
        rule.onNodeWithTag("ward_done").performClick()
        rule.waitForIdle()
        shot("ward_03_home_streak_one")

        // ٤) القارئ: الحرف فوقه، واللوحة بتفتح فوقه كمان.
        Nav.target = null
        rule.waitForIdle()
        Nav.go("mushaf", 1)
        rule.waitForIdle()
        shot("ward_04_reader_closed")
        openPanel()
        shot("ward_05_reader_panel")
        closePanel()

        // ٥) شاشة تالتة مختلفة (الإعدادات).
        Nav.go("settings", 1)
        rule.waitForIdle()
        shot("ward_06_settings_closed")
        openPanel()
        shot("ward_07_settings_panel")
        closePanel()

        // ٦) الرئيسية قبل السحب لتحت وبعده بعد ما اليوم يتغيّر.
        Nav.target = null
        rule.waitForIdle()
        shot("ward_08_home_before_refresh")
        val before = WardDay.version.intValue
        WardDay.testDay = WardDay.today() + 1
        pullDown()
        rule.waitUntil(UiWait.CAP_MS) { WardDay.version.intValue > before }
        shot("ward_09_home_after_refresh")
        WardDay.forget()
    }
}
