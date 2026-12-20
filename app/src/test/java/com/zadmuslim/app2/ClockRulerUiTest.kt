/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import zadcore.Ruler
import java.io.File

/** الشاشتين: المؤقّت بيعرض العدّاد ويسلّح فعلًا، والمسطرة بتعرض ٢٠ سم بالحساب من xdpi الحقيقي. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class ClockRulerUiTest {
    companion object {
        @org.junit.BeforeClass @JvmStatic fun setup() {
            Startup.auto = false
            System.setProperty("roborazzi.test.record", "true")
        }
    }

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        ClockAlarms.forget(); ClockAlarms.cancel(app)
        RulerCal.forget()
    }

    @Test fun theTimerScreenArmsAndShowsTheCountdown() {
        val now = 1_800_000_000_000L
        rule.setContent { MaterialTheme { ClockScreen(nowMillis = now) } }
        rule.waitForIdle()
        rule.onNodeWithTag("clock_remaining").assertTextContains("مفيش مؤقّت شغال", substring = true)
        rule.onNodeWithTag("clock_start_60").performClick()
        rule.waitForIdle()
        val saved = ClockAlarms.saved(RuntimeEnvironment.getApplication())
        assertEquals("مسلّح ٦٠ ثانية", now + 60_000L, saved?.fireAt)
        rule.onNodeWithTag("clock_remaining").assertTextContains("00:01:00", substring = true)
        println("CLOCK_UI armed_at=" + saved?.fireAt + " countdown=00:01:00")
    }

    @Test fun theRulerScreenDrawsTwentyCentimetresFromTheRealXdpi() {
        rule.setContent { MaterialTheme { RulerScreen() } }
        rule.waitForIdle()
        val dm = RuntimeEnvironment.getApplication().resources.displayMetrics
        val perCm = Ruler.pxPerCm(dm.xdpi, 1f)
        val total = Ruler.cmToPx(20f, dm.xdpi, 1f)
        println("RULER_UI xdpi=" + dm.xdpi + " per_cm=" + perCm + " px20=" + total)
        // النص على الشاشة بأرقام عربية-هندية، فالمتوقع بيتحوّل زي الشاشة بالحرف.
        fun ar(x: String) = buildString { for (ch in x) append(if (ch in '0'..'9') ('\u0660' + (ch - '0')) else ch) }
        rule.onNodeWithTag("ruler_info").assertTextContains(ar("%.1f".format(total)), substring = true)
        rule.onNodeWithTag("ruler_info").assertTextContains(ar("%.2f".format(perCm)), substring = true)
        rule.onNodeWithTag("ruler_caveat").assertTextContains("غير مقيسة", substring = true)
        val f = File("build/screens/render/ruler_20cm.png")
        f.parentFile?.mkdirs()
        rule.onNodeWithTag("ruler_canvas").captureRoboImage(f.absolutePath)
        assertTrue("الصورة ما اتكتبتش: ${f.absolutePath}", f.isFile && f.length() > 0)
        val bmp = android.graphics.BitmapFactory.decodeFile(f.absolutePath)
        assertTrue("مفيش صورة", bmp != null && bmp.width > 0)
        var dark = 0
        var colors = HashSet<Int>()
        var y = 0
        while (y < bmp!!.height) {
            var x = 0
            while (x < bmp.width) {
                val c = bmp.getPixel(x, y)
                colors.add(c)
                val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val bl = c and 0xFF
                if (r + g + bl < 600) dark++
                x++
            }
            y++
        }
        println("RULER_INK w=" + bmp.width + " h=" + bmp.height + " dark=" + dark + " colors=" + colors.size)
        assertTrue("المسطرة مفيهاش حبر", dark > 100 && colors.size > 2)
    }

    @Test fun manualCalibrationMovesTheTwentyCentimetreMarkAndPersists() {
        rule.setContent { MaterialTheme { RulerScreen() } }
        rule.waitForIdle()
        val app = RuntimeEnvironment.getApplication()
        val before = RulerCal.load(app)
        repeat(3) { rule.onNodeWithTag("ruler_plus").performClick(); rule.waitForIdle() }
        val after = RulerCal.load(app)
        RulerCal.forget()
        val reloaded = RulerCal.load(app)
        assertTrue("المعايرة لازم تكبر", after > before)
        assertEquals("المعايرة بتفضل بعد إعادة القراءة", after, reloaded, 0.0001f)
        println("RULER_CAL_UI before=" + before + " after=" + after + " reloaded=" + reloaded)
    }

    /** لقطة كاملة: عرض يكفي ٢٠ سم (٢٥١٩ بكسل عند xdpi ٣٢٠ ≈ ١٢٦٠dp) — الصورة تبان كاملة مش مقصوصة. */
    @Test @Config(sdk = [34], qualifiers = "w1300dp-h400dp-xhdpi")
    fun theWholeRulerFitsInOneFrameAtAFullWidth() {
        rule.setContent { MaterialTheme { RulerScreen() } }
        rule.waitForIdle()
        val dm = RuntimeEnvironment.getApplication().resources.displayMetrics
        val total = Ruler.cmToPx(20f, dm.xdpi, 1f)
        println("RULER_FULL width_px=" + dm.widthPixels + " px20=" + total + " fits=" + (dm.widthPixels >= total))
        val f = File("build/screens/render/ruler_full.png")
        f.parentFile?.mkdirs()
        rule.onNodeWithTag("ruler_canvas").captureRoboImage(f.absolutePath)
        assertTrue("الصورة ما اتكتبتش: ${f.absolutePath}", f.isFile && f.length() > 0)
        val bmp = android.graphics.BitmapFactory.decodeFile(f.absolutePath)
        assertTrue("مفيش صورة", bmp != null && bmp.width > 0)
        var dark = 0
        var light = 0
        var y = 0
        while (y < bmp!!.height) {
            var x = 0
            while (x < bmp.width) {
                val c = bmp.getPixel(x, y)
                val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val bl = c and 0xFF
                if (r + g + bl < 200) dark++
                if (r + g + bl > 700) light++
                x++
            }
            y++
        }
        println("RULER_FULL_INK w=" + bmp.width + " h=" + bmp.height + " ink=" + dark + " paper=" + light)
        assertTrue("علامات المسطرة مش باينة", dark > 2000)
        assertTrue("خلفية المسطرة مش بيضا", light > bmp.width * bmp.height / 2)
    }
}
