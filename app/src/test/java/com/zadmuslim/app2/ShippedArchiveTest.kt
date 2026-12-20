/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * المشحون بيتقرأ من الـAPK، مش مكتوب بإيد:
 *  - `fontarch` يعرض الخطوط المشحونة (اسم + حجم) من `assets/fonts` قبل أي إدخال من المستخدم.
 *  - `imgindex144` يعرض فهرس الصور المشحونة (drawable + مشاهد المصحف) قبل أي إدخال.
 *
 * التست بيقيس الظاهر على الشاشة نفسها (نص العقدة)، مش قيمة داخلية.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ShippedArchiveTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        UserData.put("fontarch", "")
        UserData.put("imgindex144", "")
    }

    @Test fun fontsComeFromTheApk() {
        val ctx = RuntimeEnvironment.getApplication()
        val fonts = ShippedArchive.fonts(ctx)
        assertTrue("مفيش خطوط مشحونة مقروءة من assets/fonts", fonts.size >= 3)
        assertTrue("خط بحجم صفر: " + fonts, fonts.all { it.second > 0L })
        rule.setContent { WaveOneRecords5.render("fontarch") }
        rule.onNodeWithTag("fontarch_shipped").assertTextContains("مشحون مع التطبيق", substring = true)
        rule.onNodeWithTag("fontarch_shipped").assertTextContains(fonts.first().first, substring = true)
    }

    @Test fun imageIndexComesFromTheApk() {
        val ctx = RuntimeEnvironment.getApplication()
        val imgs = ShippedArchive.images(ctx)
        assertTrue("فهرس الصور المشحونة فاضي", imgs.size >= 20)
        assertTrue("مشاهد المصحف مش داخلة الفهرس", imgs.any { it.startsWith("mushaf_frames/") })
        rule.setContent { WaveOneRecords5.render("imgindex144") }
        rule.onNodeWithTag("imgindex144_shipped").assertTextContains(ar(imgs.size), substring = true)
    }
}
