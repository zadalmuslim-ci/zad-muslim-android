/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-11 (red team، بند ٤): مصدر صفحات المصحف بيفتح قناة ملف على الباك وما كانش بيتقفل. كل تركيب
 * للشاشة كان بيسيب قناة. الملف ده بيقيس إن القفل بيحصل لما المصدر يخرج من التركيب، وإن كل فتح جديد
 * ليه قفلته.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class MushafSourceCloseTest {

    @get:Rule val rule = createComposeRule()

    private class Fake(val onClose: () -> Unit) : MushafPageSource {
        override val pageCount = 3
        override fun pageBytes(page: Int): ByteArray? = null
        override fun close() { onClose() }
    }

    @Test fun theSourceIsClosedWhenItLeavesComposition() {
        var closed = 0
        var show by mutableStateOf(true)
        rule.setContent { if (show) { rememberMushafSource { Fake { closed++ } } } }
        rule.runOnIdle { assertEquals("اتقفل بدري", 0, closed); show = false } // design: behavior
        rule.runOnIdle { assertEquals("المصدر ما اتقفلش لما الشاشة اتشالت", 1, closed) } // design: behavior
    }

    @Test fun everyNewSourceGetsItsOwnClose() {
        var opened = 0; var closed = 0
        var show by mutableStateOf(true)
        rule.setContent { if (show) { rememberMushafSource { opened++; Fake { closed++ } } } }
        rule.runOnIdle { show = false }
        rule.runOnIdle { show = true }
        rule.runOnIdle { assertEquals(2, opened); assertEquals(1, closed); show = false } // design: behavior
        rule.runOnIdle { assertEquals("الفتحة التانية ما اتقفلتش", 2, closed) } // design: behavior
    }
}
