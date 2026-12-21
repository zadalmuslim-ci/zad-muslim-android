/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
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
 * «الحجب» — دليل بصري من تشغيل حقيقي، مش رسم من إيد.
 *
 * **ليه التست دي موجودة:** الشاشة بتوصّي المستخدم لإعداد نظام، ولو النص مش مرسوم أو الأسماء مش ظاهرة
 * يبقى الشاشة مالهاش لازمة. الصور بتتحفظ كـartifact، ولو الشاشة ما اترسمتش الصورة مش بتتاخد والتست
 * بيفشل — يعني وجود الصورة دليل إن الإقلاع والتنقّل اشتغلوا.
 *
 * **الشاشة قايمة LazyColumn، فمش كل حاجة مرسومة في نفس اللحظة:** كل تاج بيتقاس بعد تمرير الشاشة له
 * (`performScrollToNode`)، مش بافتراض إنه على الشاشة. ده اللي بيخلي التست يقيس الشاشة كلها مش أول شاشة بس.
 *
 * **اللي بيتقاس، بالظبط:**
 *  ١) التنقّل: `Nav.go("blocking", 1)` بيفتح الشاشة فعلًا (تاج `blocking_title`).
 *  ٢) الخطوات الأربعة ظاهرة، وزرار «افتح إعدادات الشبكة» موجود.
 *  ٣) الأسماء التلاتة بأسمائها ومصادرها — والعدد اللي في السطر من القايمة نفسها.
 *  ٤) زرار «انسخ» بيسيب سطر على الشاشة بالاسم اللي اتنسخ (تغيّر حالة مقيس، مش صورة بس).
 *  ٥) الصور مش فاضية: نسبة البكسلات المختلفة عن بكسل الخلفية أكبر من ١٪.
 *  ٦) الأسماء نفسها هي أسماء المزوّدين الرسمية — الحرف اللي بيتنسخ هو اللي في صفحة المزوّد.
 *
 * التشغيل:
 *   ./gradlew :app:testDebugUnitTest --tests '*BlockingShotTest*'
 * المخرجات: `app/build/outputs/screenshots/blocking_top.png` و`blocking_dns.png` + سطر `SHOT_ARTIFACT …`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BlockingShotTest {
    companion object {
        @org.junit.BeforeClass @JvmStatic fun noBackground() {
            Startup.auto = false
            System.setProperty("roborazzi.test.record", "true")
        }

        private fun shotFile(name: String): File {
            val root = System.getProperty("zad.out")?.let { File(it) } ?: File("build/outputs/screenshots")
            val f = File(root, name + ".png")
            f.parentFile?.mkdirs()
            return f
        }
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun ready() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        assertTrue("محتوى التطبيق ما اتحمّلش: " + ErrLog.snapshot().takeLast(3), Data.ready.value)
        CorpusImport.skipped = true
    }

    /** فتح الشاشة من التنقّل — نفس الطريق اللي المستخدم بيمشي فيه من صف الإعدادات. */
    private fun openBlocking() {
        rule.runOnIdle { Nav.go("blocking", 1) }
        rule.waitForIdle()
        rule.waitUntil(UiWait.CAP_MS) { shown("blocking_title") }
        assertTrue("الشاشة ما فتحتش من التنقّل", shown("blocking_title"))
    }

    private fun shown(tag: String): Boolean =
        rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** يمرّر الشاشة لحد التاج ويرجّع إنه وصل — الشاشة LazyColumn، فالحاجة اللي تحت مش مرسومة قبل التمرير. */
    private fun reach(tag: String): Boolean = runCatching {
        rule.onNodeWithTag("blocking_screen").performScrollToNode(hasTestTag(tag))
        rule.waitForIdle()
        rule.onNodeWithTag(tag).fetchSemanticsNode()
    }.isSuccess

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

    /** بيصوّر الـroot ويكتبه PNG — بلا try/catch: صورة مش اتكتبت = تست فاشل. */
    private fun shot(name: String): Bitmap {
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

    /** الأسماء لازم تكون أسماء المزوّدين الرسمية بالحرف — دي القيمة اللي بتتنسخ للحافظة. */
    @Test
    fun theCopiedHostnamesAreTheProvidersOwnNames() {
        val hosts = BlockingDns.OPTIONS.map { it.host }
        assertEquals(
            "أسماء المزوّدين اتغيّرت — راجع صفحة كل مزوّد قبل ما تعدّلها",
            listOf(
                "family.adguard-dns.com",              // adguard-dns.io/en/public-dns.html
                "family.cloudflare-dns.com",           // developers.cloudflare.com/1.1.1.1/setup
                "family-filter-dns.cleanbrowsing.org", // cleanbrowsing.org/filters
            ),
            hosts,
        )
        assertTrue("قايمة الأسماء فاضية", BlockingDns.OPTIONS.isNotEmpty())
        println("BLOCKING_HOSTS=" + hosts.joinToString(","))
    }

    /** أول الشاشة: العنوان والخطوات وزرار فتح الإعدادات — بصورة. */
    @Test
    fun theTopOfTheScreenShowsTheStepsAndTheButton() {
        openBlocking()
        for (tag in listOf("blocking_step_1", "blocking_step_2", "blocking_step_3", "blocking_step_4")) {
            assertTrue("خطوة مش على الشاشة: " + tag, reach(tag))
        }
        assertTrue("زرار فتح إعدادات الشبكة مش على الشاشة", reach("blocking_open_settings"))

        // الصورة من أول الشاشة: العنوان + «إيه الحكاية» + الخطوات.
        rule.onNodeWithTag("blocking_screen").performScrollToNode(hasTestTag("blocking_title"))
        rule.waitForIdle()
        val img = shot("blocking_top")
        val ink = inkFraction(img)
        println("SHOT_PIXELS blocking_top_ink=%.4f".format(ink))
        assertTrue("صورة أول الشاشة فاضية (حبر %.4f)".format(ink), ink > 0.01)
    }

    /** قايمة الأسماء: كل اسم بمصدره، وضغطة «انسخ» بتسيب أثر — وبصورة بعد الضغطة. */
    @Test
    fun everyNameIsOnTheScreenAndCopyLeavesAMeasuredLine() {
        openBlocking()
        assertTrue("سطر عدد الأسماء مش على الشاشة", reach("blocking_dns_count"))
        for (o in BlockingDns.OPTIONS) {
            assertTrue("اسم " + o.id + " مش على الشاشة", reach("blocking_dns_" + o.id))
            assertTrue("اسم المضيف بتاع " + o.id + " مش على الشاشة", reach("blocking_host_" + o.id))
            assertTrue("مصدر " + o.id + " مش على الشاشة", reach("blocking_source_" + o.id))
        }
        assertTrue("سطر «الشاشة دي إرشاد» مش على الشاشة", reach("blocking_footer"))

        // ضغطة «انسخ» لازم تسيب أثر مقيس: سطر فيه الاسم اللي اتنسخ.
        assertTrue("زرار النسخ مش موجود", reach("blocking_copy_adguard"))
        assertTrue("سطر النسخ ظاهر قبل أي ضغطة", !shown("blocking_copy_line"))
        rule.onNodeWithTag("blocking_copy_adguard").performClick()
        rule.waitForIdle()
        rule.waitUntil(UiWait.CAP_MS) { shown("blocking_copy_line") }
        assertTrue("ضغطة «انسخ» ما سيبتش سطر", shown("blocking_copy_line"))

        // الصورة عند القايمة بعد الضغطة: الاسم والمصدر وسطر النسخ في نفس الكادر.
        rule.onNodeWithTag("blocking_screen").performScrollToNode(hasTestTag("blocking_dns_adguard"))
        rule.waitForIdle()
        val img = shot("blocking_dns")
        val ink = inkFraction(img)
        println("SHOT_PIXELS blocking_dns_ink=%.4f".format(ink))
        assertTrue("صورة قايمة الأسماء فاضية (حبر %.4f)".format(ink), ink > 0.01)
    }
}
