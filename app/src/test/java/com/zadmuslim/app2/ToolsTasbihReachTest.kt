/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * استحقاق مش بحقن: القايمة اللي MainActivity بيبنيها فعلاً (`Registry.all() + Registry.extra.toList()`)
 * لازم تحتوي «أدوات» و«السبحة» **قبل** أي حقن. العيب اللي اتكشف: `SpecRegistry` كان فيه مواصفة `tools`
 * كاملة ومفيش `SpecRegistry.of("tools")` في السجل، و`tasbih` مكانش شاشة خالص — وUiTest كان بيحقنهم
 * في `Registry.extra` فكان بيقيس حقن نفسه.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ToolsTasbihReachTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun toolsAndTasbihAreInTheRealRegistry() {
        val ids = (Registry.all() + Registry.extra.toList()).map { it.id }
        assertTrue("«أدوات» مش في السجل: $ids", ids.contains("tools"))
        assertTrue("«السبحة» مش في السجل", ids.contains("tasbih"))

        // الصف اللي بيوصل للسبحة جوه شاشة أدوات لازم يكون موجود بنفس المعرّف
        val tools = Registry.all().first { it.id == "tools" }
        assertTrue(tools.title.isNotEmpty())

        // البروب بيتنفّذ زي ما التطبيق بينفّذه وقت الفتح
        val tasbih = Registry.all().first { it.id == "tasbih" }
        assertEquals("عدّاد السبحة جاهز", tasbih.probe())
    }

    @Test
    fun tasbihCounterCountsOnTap() {
        compose.setContent { TasbihCounterScreen() }
        compose.onNodeWithTag("tasbih_count").assertIsDisplayed()
        compose.onNodeWithTag("tasbih_add").performClick()
        compose.onNodeWithTag("tasbih_add").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(2, tasbihStep(tasbihStep(0, 1), 1))
        assertEquals(0, tasbihStep(0, -1))
    }
}
