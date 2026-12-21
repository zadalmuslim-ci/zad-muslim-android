/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «بطاقات الحفظ الجاهزة» (`hcards`): البطاقة بتتولّد من المصحف المشحون (`Data.quran`)،
 * والمستخدم بيختار السورة بس — مفيش عدد آيات مكتوب بإيد ولا قايمة أعداد في الكود.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HifzCardsReadyTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        UserData.put("hcards", "")
    }

    @Test fun theShippedMushafSuppliesEverySurah() {
        val q = Data.quran
        assertTrue("المصحف المشحون فاضي", q.isNotEmpty())
        assertEquals("السور المشحونة مش ١١٤", 114, q.size)
        assertEquals("مجموع الآيات مش ٦٢٣٦", 6236, q.sumOf { it.total })
        assertTrue("سورة بلا اسم أو بلا آيات", q.all { it.name.isNotBlank() && it.total > 0 })
    }

    @Test fun theReadyListIsOnScreenFromTheFirstOpen() {
        rule.setContent { WaveOneRecords4.render("hcards") }
        rule.onNodeWithTag("hcards_ready").assertTextContains(ar(Data.quran.size), substring = true)
        rule.onNodeWithTag("hcards_ready").assertTextContains("جاهز من المصحف", substring = true)
    }
}
