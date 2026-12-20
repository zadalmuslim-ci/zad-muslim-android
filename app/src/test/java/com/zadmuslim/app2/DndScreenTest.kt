/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «الكتم التلقائي وقت الصلاة» (`b10dnd`) كانت بتفتح بعنوان + مفتاح وبس — شاشة بيضا.
 * المفتاح محتاج وصول «عدم الإزعاج»، ومن غير الوصول بيرجع مقفول في صمت.
 * التست بيقيس إن الحالتين مكتوبين على الشاشة وإن زرار الإعدادات بيظهر لما الوصول ناقص.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DndScreenTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
        UserData.setFlag("b10dnd", "تشغيل", false)
    }

    @Test fun theScreenSaysWhatTheToggleNeeds() {
        rule.setContent { UserDataScreen(UDSpec("b10dnd", "الكتم التلقائي وقت الصلاة", UDKind.TOGGLES, listOf("تشغيل"))) }
        val access = SystemFlags.dndAccess(RuntimeEnvironment.getApplication())
        rule.onNodeWithTag("ud_dnd_access").assertTextContains(
            if (access) "ممنوح" else "مش ممنوح", substring = true,
        )
        rule.onNodeWithTag("ud_dnd_what").assertTextContains("كتم الإشعارات وقت الصلاة", substring = true)
        if (!access) rule.onNodeWithTag("ud_dnd_open").assertExists()
    }
}
