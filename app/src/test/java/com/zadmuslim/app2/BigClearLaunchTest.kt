/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «كبير وواضح» — **الإثبات إن التطبيق بيفتح عليه**، مش إن الشاشة بتفتح لما تتداس.
 *
 * الطريقة: التطبيق الحقيقي (`MainActivity`) بيتفتح، وبعدين `scenario.recreate()` = **إقلاع جديد**
 * بنفس المفتاح اللي على القرص. فاللي بيتقاس هو قرار الإقلاع كاملًا
 * (`MainActivity` → `BigClearPrefs.isOn()` → فتح `bigclear`)، مش دالة مساعدة ولا نسخة من المنطق.
 *
 * **الاتجاهين في نفس التست:**
 * ١) المفتاح مطفي ⇒ إقلاع ⇒ الرئيسية العادية، والوضع الكبير **مش موجود**.
 * ٢) المفتاح شغّال ⇒ إقلاع ⇒ الوضع الكبير بزراره التلاتة، والرئيسية **مش مرسومة تحته**.
 *
 * التاجات اللي بتتقاس هي اللي الشاشات بترسمها فعلًا: `home_scroller` · `bigclear_next` ·
 * `bigclear_mushaf` · `bigclear_azkar`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BigClearLaunchTest {
    companion object {
        @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false }
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun ready() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        assertTrue("محتوى التطبيق ما اتحمّلش: " + ErrLog.snapshot().takeLast(3), Data.ready.value)
        CorpusImport.skipped = true
    }

    private fun shown(tag: String): Boolean =
        rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** إقلاع جديد: نفس اللي بيحصل لما التطبيق يتقفل ويتفتح، والمفتاح زي ما هو على القرص. */
    private fun relaunch() {
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
    }

    @Test fun theAppOpensOnTheBigScreenWhenTheFlagIsOnAndOnTheNormalHomeWhenItIsOff() {
        // (١) كاناري: المفتاح مطفي ⇒ إقلاع ⇒ الرئيسية العادية
        BigClearPrefs.set(false)
        relaunch()
        rule.waitUntil(UiWait.CAP_MS) { shown("home_scroller") }
        assertTrue("المفتاح مطفي والتطبيق ما فتحش على الرئيسية العادية", shown("home_scroller"))
        assertFalse("الوضع الكبير فتح والمفتاح مطفي", shown("bigclear_next"))

        // (٢) المفتاح شغّال ⇒ إقلاع ⇒ الوضع الكبير
        BigClearPrefs.set(true)
        relaunch()
        rule.waitUntil(UiWait.CAP_MS) { shown("bigclear_next") }
        assertTrue("المفتاح شغّال والتطبيق ما فتحش على الوضع الكبير", shown("bigclear_next"))
        assertTrue("زر «المصحف» مش على شاشة الوضع الكبير", shown("bigclear_mushaf"))
        assertTrue("زر «الأذكار» مش على شاشة الوضع الكبير", shown("bigclear_azkar"))
        assertFalse("الرئيسية العادية لسه مرسومة تحت الوضع الكبير", shown("home_scroller"))
    }
}
