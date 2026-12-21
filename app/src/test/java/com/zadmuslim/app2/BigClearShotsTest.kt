/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asAndroidBitmap
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * «كبير وواضح» — **دليل بصري من تشغيل حقيقي**، مش رسم من إيد.
 *
 * ليه التست ده غير [BigClearLaunchTest]: ذاك بيقول إن الشاشة **موجودة**؛ ده بيقول إنها **باينة**،
 * ويسيب الصورتين كـartifact على الرانر. ولو الشاشة مش اترسمت، الصورة مش بتتاخد والتست بيفشل —
 * يعني وجود الصورة نفسه دليل إن الإقلاع اشتغل.
 *
 * **الاتنين في نفس الميثود، ونفس الجلسة:** المفتاح مطفي ⇒ إقلاع ⇒ صورة · المفتاح شغّال ⇒ إقلاع ⇒
 * صورة. الفرق بين الصورتين هو الوضع الكبير بس (نفس التطبيق، نفس الجهاز، نفس المقاس).
 *
 * اللي بيتقاس على البكسلات (مش على وجود الصورة):
 *  ١) الصورة مش فاضية: نسبة البكسلات اللي لونها مختلف عن بكسل الخلفية (الزاوية) أكبر من ١٪.
 *  ٢) الصورتين بنفس المقاس بالبكسل.
 *  ٣) الصورتين **مختلفين** فعلًا: نسبة البكسلات المختلفة أكبر من ٥٪ — لو الشاشة الكبيرة ما اترسمتش،
 *     الصورتين هيبقوا متطابقين والاختبار بيفشل.
 *  ٤) الوضع الكبير بيحبر أكتر (خط أكبر ⇒ بكسلات أكتر): نسبة الحبر في (شغّال) أكبر من (مطفي).
 *
 * **مكان الحفظ:** `app/build/outputs/screenshots/` (نسبة لمجلد الموديول وقت التشغيل)، وبيتطبع
 * `SHOT_ARTIFACT <مسار مطلق>` لكل صورة عشان الـCI يرفعهم كـartifacts. لو `-Dzad.out=<dir>` اتحدد،
 * الحفظ بيروح هناك.
 *
 * التشغيل:
 *   ./gradlew :app:testDebugUnitTest --tests '*BigClearShotsTest*'
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BigClearShotsTest {
    companion object {
        @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false }

        /** مجلد الـartifacts: `app/build/outputs/screenshots` (أو `-Dzad.out`). */
        private fun shotFile(name: String): File {
            val root = System.getProperty("zad.out")?.let { File(it) } ?: File("build/outputs/screenshots")
            val f = File(root, name + ".png")
            f.parentFile?.mkdirs()
            return f
        }
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun ready() {
        // 2026-12-22 (G48): `captureRoboImage` بيكتب الصورة على القرص في وضع التسجيل بس.
        // من غيره بيدوّر على golden ويقارن، والملف مش بيتكتب — والتست كان بيعدّي على صورة مش موجودة.
        System.setProperty("roborazzi.test.record", "true")
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        assertTrue("محتوى التطبيق ما اتحمّلش: " + ErrLog.snapshot().takeLast(3), Data.ready.value)
        CorpusImport.skipped = true
    }

    private fun shown(tag: String): Boolean =
        rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun relaunch() {
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
    }

    /** بيصوّر الـroot ويكتبه PNG — **بلا try/catch**: صورة مش اتكتبت = تست فاشل، مش سطر في اللوج. */
    private fun shot(name: String): Bitmap {
        // 2026-12-13 (G210): `captureToImage` سقف مكتبة غير مسجّل — `captureRoboImage` هو المسار
        // المسجّل وبياخد الصورة من نفس الراسم، والصورة بتتقرا تاني للتحليل على البكسلات.
        val out = shotFile(name)
        rule.onRoot().captureRoboImage(out.absolutePath)
        assertTrue("الصورة $name ما اتكتبتش على القرص: ${out.absolutePath}", out.isFile)
        assertTrue("الصورة $name مكتوبة وصفر بايت: ${out.absolutePath}", out.length() > 0)
        val img = BitmapFactory.decodeFile(out.absolutePath)
            ?: error("الصورة $name ما اتحلّتش من القرص: ${out.absolutePath}")
        assertTrue("الصورة $name بلا بكسلات", img.width > 0 && img.height > 0)
        println("SHOT_ARTIFACT $name ${img.width}x${img.height} bytes=${out.length()} ${out.absolutePath}")
        return img
    }

    /** نسبة البكسلات اللي لونها مختلف عن لون الخلفية (بكسل الزاوية العليا). */
    private fun inkFraction(img: Bitmap): Double {
        val bg = img.getPixel(0, 0)
        var ink = 0L
        for (y in 0 until img.height) {
            for (x in 0 until img.width) {
                if (img.getPixel(x, y) != bg) ink++
            }
        }
        return ink.toDouble() / (img.width.toDouble() * img.height.toDouble())
    }

    /** نسبة البكسلات المختلفة بين صورتين بنفس المقاس. */
    private fun diffFraction(a: Bitmap, b: Bitmap): Double {
        assertEquals("مقاس الصورتين مختلف: ${a.width}x${a.height} مقابل ${b.width}x${b.height}", a.width, b.width)
        assertEquals("ارتفاع الصورتين مختلف", a.height, b.height)
        var diff = 0L
        for (y in 0 until a.height) {
            for (x in 0 until a.width) {
                if (a.getPixel(x, y) != b.getPixel(x, y)) diff++
            }
        }
        return diff.toDouble() / (a.width.toDouble() * a.height.toDouble())
    }

    @Test fun theBigModeIsVisiblyDifferentFromTheHomeScreen() {
        // (١) المفتاح مطفي ⇒ إقلاع ⇒ الرئيسية العادية، وبصورة.
        BigClearPrefs.set(false)
        relaunch()
        rule.waitUntil(UiWait.CAP_MS) { shown("home_scroller") }
        assertTrue("المفتاح مطفي والتطبيق ما فتحش على الرئيسية العادية", shown("home_scroller"))
        assertFalse("الوضع الكبير فتح والمفتاح مطفي", shown("bigclear_next"))
        val off = shot("bigclear_off")

        // (٢) المفتاح شغّال ⇒ إقلاع ⇒ الوضع الكبير، وبصورة.
        BigClearPrefs.set(true)
        relaunch()
        rule.waitUntil(UiWait.CAP_MS) { shown("bigclear_next") }
        assertTrue("المفتاح شغّال والتطبيق ما فتحش على الوضع الكبير", shown("bigclear_next"))
        assertTrue("زر «المصحف» مش على شاشة الوضع الكبير", shown("bigclear_mushaf"))
        assertTrue("زر «الأذكار» مش على شاشة الوضع الكبير", shown("bigclear_azkar"))
        assertFalse("الرئيسية العادية لسه مرسومة تحت الوضع الكبير", shown("home_scroller"))
        val on = shot("bigclear_on")

        // (٣) الصورتين مش فاضيتين، ومختلفين، والكبير بيحبر أكتر.
        val inkOff = inkFraction(off)
        val inkOn = inkFraction(on)
        val diff = diffFraction(off, on)
        println("SHOT_PIXELS off_ink=%.4f on_ink=%.4f diff=%.4f".format(inkOff, inkOn, diff))
        assertTrue("صورة الرئيسية فاضية (حبر %.4f)".format(inkOff), inkOff > 0.01)
        assertTrue("صورة الوضع الكبير فاضية (حبر %.4f)".format(inkOn), inkOn > 0.01)
        assertTrue("الصورتين شبه متطابقين (فرق %.4f) — الشاشة الكبيرة ما اترسمتش".format(diff), diff > 0.05)
        assertTrue("الوضع الكبير مش بيحبر أكتر من العادي (%.4f مقابل %.4f)".format(inkOn, inkOff), inkOn > inkOff)

        // تنظيف: المفتاح يرجع مطفي عشان ما يسيبش حالة للي بعده.
        BigClearPrefs.set(false)
    }

    /**
     * كاناري: الفحص نفسه لازم يحمرّ. صورتين متطابقتين ⇒ فرق ٠ ⇒ شرط «مختلفين» بيفشل.
     * لو الفحص بيعدّي صور متطابقة، التست اللي فوق مش بيثبت حاجة.
     */
    @Test fun theShotCheckReddensOnIdenticalImages() {
        val a = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        a.eraseColor(android.graphics.Color.WHITE)
        val b = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        b.eraseColor(android.graphics.Color.WHITE)
        assertEquals("فرق صورتين متطابقتين لازم يكون صفر", 0.0, diffFraction(a, b), 0.0001)
        assertFalse("صورتين متطابقتين عدّوا شرط «مختلفين» — الفحص أعمى", diffFraction(a, b) > 0.05)
        assertEquals("صورة بيضاء كلها مالهاش حبر", 0.0, inkFraction(a), 0.0001)
    }
}
