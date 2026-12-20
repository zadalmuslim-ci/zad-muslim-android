/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Item 42: صفحة «عن التطبيق» بتعرض الإصدار والإهداء والمصادر وسجل التغييرات، وكل مدخل بيفتح شاشته.
 *  Robolectric: JVM فقط، مش جهاز. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class AboutAppTest {
    @get:Rule val rule = createComposeRule()

    @Test fun pageCarriesVersionDedicationSourcesAndChanges() {
        val opened = ArrayList<String>()
        rule.setContent { AboutAppScreen(onOpen = { opened.add(it) }) }
        rule.onNodeWithTag("aboutapp_head").assertExists()
        rule.onNodeWithTag("aboutapp_version").assertExists()
        rule.onNodeWithTag("aboutapp_dedication").assertExists()
        rule.onNodeWithTag("aboutapp_sources").assertExists()
        rule.onNodeWithTag("aboutapp_changes").assertExists()
        rule.onNodeWithTag("aboutapp_open_changelog").performClick()
        assertEquals("المدخل بيفتح سجل التغييرات", listOf("changelog"), opened)
        println("ABOUTAPP version=" + AboutApp.versionLine + " sources=" + AboutApp.sourcesLine() + " changes=" + AboutApp.changesLine)
    }

    @Test fun probeIsARealValueNotAPlaceholder() {
        assertTrue("البروب لازم يكون نص حقيقي", AboutApp.probe().isNotBlank())
        assertEquals(AboutApp.versionLine, AboutApp.probe())
    }
}
