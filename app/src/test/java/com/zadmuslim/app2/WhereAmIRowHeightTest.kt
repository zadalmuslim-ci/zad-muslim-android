/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 2026-12-11 (red team، بند ٥): خلايا خريطة المصحف كان ارتفاعها ٣٤dp ثابت، فمع ٢٠٠٪ حجم خط الرقم
 * بيتقص أو يطلع بره الخلية. الملف ده بيقيس إن الخلية بتكبر لما حجم خط المستخدم يكبر.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class WhereAmIRowHeightTest {

    @get:Rule val rule = createComposeRule()

    @Before fun up() {
        val ctx: Context = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        KeyHolder.init(ctx); CryptoStore.init(ctx); SafeMode.reset()
    }

    @Test fun aPageCellGrowsWithTheUserFontSize() {
        var scale by mutableFloatStateOf(1f)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                WhereAmIScreen()
            }
        }
        rule.waitForIdle()
        val h1 = rule.onNodeWithTag("where_page_1").fetchSemanticsNode().size.height
        rule.runOnIdle { scale = 2f }
        rule.waitForIdle()
        val h2 = rule.onNodeWithTag("where_page_1").fetchSemanticsNode().size.height
        assertTrue("الخلية ثابتة ومش بتكبر مع حجم الخط ($h1 px ثم $h2 px)", h2 > h1)
    }
}
