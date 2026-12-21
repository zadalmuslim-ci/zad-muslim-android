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
 * الشاشات اللي كانت بتفتح فاضية وبقت بتفتح على المشحون:
 * `dates` (مناسبات هجرية محسوبة) · `program` (بنود أذكار مشحونة) · `plans` (قوالب من عدد صفحات المصحف).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShippedDefaultsTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        for (id in listOf("dates", "program", "plans")) UserData.put(id, "")
    }

    @Test fun datesOpensOnComputedHijriOccasions() {
        val spec = UserDataSpecs.BY_ID["dates"] ?: error("مواصفة dates مش موجودة")
        rule.setContent { UserDataScreen(spec) }
        if (Data.hijOrNull() != null) {
            rule.onNodeWithTag("ud_dates_hijri").assertTextContains("التقويم الهجري", substring = true)
        }
    }

    @Test fun programOpensOnShippedAdhkar() {
        val spec = UserDataSpecs.BY_ID["program"] ?: error("مواصفة program مش موجودة")
        rule.setContent { UserDataScreen(spec) }
        rule.onNodeWithTag("ud_program_ready").assertTextContains("الأذكار المشحونة", substring = true)
        rule.onNodeWithTag("ud_program_license").assertTextContains("حصن المسلم", substring = true)
    }

    @Test fun plansOpenOnTemplatesFromTheShippedMushaf() {
        assertTrue("صفحات المصحف مش محمّلة", Data.pages.isNotEmpty())
        rule.setContent { WaveOneRecords3.render("plans") }
        rule.onNodeWithTag("plans_ready").assertTextContains(ar(Data.pages.size), substring = true)
    }
}
