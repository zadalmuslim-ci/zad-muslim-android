/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.zadmuslim.app2.deeds.Deed
import com.zadmuslim.app2.deeds.HonorBoard
import com.zadmuslim.app2.deeds.HonorRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * سلوك «اللوحة الشرفية» (بند honor — كانت بلا صف A4 وبلا أيقونة وبلا تغطية).
 *
 * **اللي بيتقاس:** مين بيتصدّر اللوحة لما السجل فاضي، ولما فيه أرقام — والشاشة بتوصل السبب
 * بالتاج `honor_empty` بدل قايمة فاضية.
 * **اللي مش مقيس:** الترتيب الكامل بأربع سلاسل حقيقية من `DeedsStore` — محتاج سجل أعمال مبني،
 * ومكانه تست على `HonorBoard.rows` نفسها.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class HonorBehaviourTest {

    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Before fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
    }

    private fun row(deed: Deed, current: Int = 0, best: Int = 0, total: Int = 0, month: Int = 0) =
        HonorRow(deed = deed, current = current, best = best, totalDays = total, thisMonth = month)

    @Test fun anEmptyLogHasNoLeader() {
        val rows = Deed.ALL.map { row(it) }
        assertNull("سجل فاضي مالهوش متصدّر — اللوحة مش بتخترع رقم", HonorBoard.leader(rows))
    }

    @Test fun theFirstRowWithAnyNumberIsTheLeader() {
        val rows = listOf(row(Deed.ALL[0]), row(Deed.ALL[1], current = 3), row(Deed.ALL[2], best = 9))
        assertEquals("المتصدّر هو أول صف فيه رقم", Deed.ALL[1], HonorBoard.leader(rows)?.deed)
    }

    @Test fun theScreenShowsTheReasonWhenNothingIsRecorded() {
        rule.setContent { MaterialTheme { HonorBoardScreen() } }
        rule.waitForIdle()
        rule.onNodeWithTag("honor_title").assertIsDisplayed()
        // تطبيق نضيف = مفيش أعمال مسجّلة ⇒ السبب ظاهر، مش قايمة فاضية
        rule.onNodeWithTag("honor_empty").assertIsDisplayed()
    }
}
