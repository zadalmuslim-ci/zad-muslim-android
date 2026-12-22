/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PracticalScreensRegressionTest {
    @get:Rule val rule = createComposeRule()

    @Test fun calculatorActuallyAddsArabicInput() {
        // 2026-12-11: الحاسبة بقت شاشة موصوفة، فالتست بيرسمها من وصفها زي ما التطبيق بيرسمها بالظبط.
        rule.setContent { MaterialTheme { SpecScreen(SpecRegistry.spec("calc")) } }
        rule.onNodeWithTag("calc_first").performTextInput("٢")
        rule.onNodeWithTag("calc_second").performTextInput("٣")
        rule.onNodeWithTag("calc_run").performClick()
        // 2026-12-22 (مقاس على 218c666): الحاسبة بترسم النتيجة بـ`ar(it)` — `SpecRegistry.kt:103`
        // `PracticalTools.calculate(...)?.let { ar(it) }`، و`ar` بتحوّل 0..9 لـ٠..٩ (QuranScreens.kt:31).
        // ٢+٣ = 5 ⇒ المعروض «٥». التست كان بيطلب «5» وهو رقم لاتينى مش اللى الشاشة بتعرضه.
        // الدليل جوه نفس الملف: تست التسبيح فوقه بيطلب «١» مش «1».
        rule.onNodeWithTag("calc_result").assertTextEquals("٥")
    }
    @Test fun tasbihHasWorkingCountAndReset() {
        rule.setContent { MaterialTheme { TasbihCounterScreen() } }
        rule.onNodeWithTag("tasbih_add").performClick()
        rule.onNodeWithTag("tasbih_count").assertTextEquals("١")
        rule.onNodeWithTag("tasbih_reset").performClick()
        rule.onNodeWithTag("tasbih_count").assertTextEquals("٠")
    }
    @Test fun settingsReallyNavigates() {
        Nav.target = null
        rule.setContent { MaterialTheme { SettingsHub() } }
        rule.onNodeWithTag("settings_muezzin").performClick()
        assertEquals("muezzin", Nav.target)
        Nav.target = null
    }
    @Test fun routesPointAtRegisteredNativeScreens() {
        val source = java.io.File("src/main/java/com/zadmuslim/app2/Screens.kt").readText()
        // 2026-12-11: الشاشة الموصوفة بتتسجّل بـ`SpecRegistry.of("id")`، فالمجموعة بتاخد الشكلين.
        val ids = (Regex("ScreenDef\\(\"([^\"]+)\"").findAll(source).map { it.groupValues[1] } +
                   Regex("SpecRegistry\\.of\\(\"([^\"]+)\"\\)").findAll(source).map { it.groupValues[1] }).toSet()
        assertTrue(LegacyRoutes.destinations.values.all { it in ids })
    }
    @Test fun archivedIndexOpensItsDestination() {
        Nav.target = null
        rule.setContent { MaterialTheme { RoutedLegacyScreen("ilmHome", "library") } }
        rule.onNodeWithTag("route_open_ilmHome").performClick()
        assertEquals("library", Nav.target)
        Nav.target = null
    }
}
