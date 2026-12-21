/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «تربية الأبناء» لازم تقرا **الأدب المفرد المشحون**، مش تقول «النص مش متاح على الجهاز».
 *
 * التست القديم (`NewToolsTest.tarbiyaReadsTheShippedAdabMufradNotAuthoredText`) كان بيقيس مفاتيح
 * `Tarbiya.book()` بس — المفتاح والاسم والمصدر. يعني الشاشة لو رجعت الحالة الفاضية كان التست بيعدّي:
 * تست بيكذب. ده بيفتح نفس الحاجة اللي الشاشة بتفتحها بنفس النداءات:
 * الكتالوج المشحون فيه مدخل `admuf` · `Oi.volumes` بيرجّع جزء · `Oi.sections` بيرجّع أبواب فيها نص
 * · والشاشة مش بتعرض «النص مش متاح».
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TarbiyaAssetTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
    }

    @Test fun tarbiyaShowsTheShippedTextAndNotTheEmptyState() {
        val cat = assetText("oi_books.json")
        assertTrue("كتالوج المكتبة مش مقروء من الـAPK", cat != null && cat.contains("\"admuf\""))
        val book = Tarbiya.book()
        val vols = Oi.volumes(book, Assets.oiIndexOrStart())
        assertTrue("الأدب المفرد مش في الفهرس المشحون", vols != null && vols.isNotEmpty())
        val secs = Oi.sections(book, vols!!.first().id)
        assertTrue("أبواب الأدب المفرد رجعت فاضية", secs != null && secs.isNotEmpty())
        assertTrue("مفيش نص في الأبواب المشحونة", secs!!.any { it.text.isNotBlank() })
        rule.setContent { TarbiyaScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("tarbiya_title").assertExists()
        rule.onNodeWithTag("tarbiya_source").assertExists()
        rule.onNodeWithText("النص مش متاح على الجهاز").assertDoesNotExist()
    }

    /** نص أصل من الـAPK بأول variant بيفتح — نفس مسار [AssetPaths] اللي المكتبة بتستخدمه. */
    private fun assetText(name: String): String? {
        val am = RuntimeEnvironment.getApplication().assets
        for (v in AssetPaths.variants(name, preferVol = true)) {
            val r = runCatching { am.open(v).use { it.readBytes().toString(Charsets.UTF_8) } }
            if (r.isSuccess) return r.getOrNull()
        }
        return null
    }
}
