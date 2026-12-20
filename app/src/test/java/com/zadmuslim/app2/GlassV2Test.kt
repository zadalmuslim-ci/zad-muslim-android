/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager

/**
 * الزجاج: الحاجتين اللي بيتحكموا في سلوكه، مقاستين مش موصوفين.
 *
 * ١. **حارس التعشيش في v2:** تالت سطح متداخل بينزل مصمت (`MAX_NESTED = 2`)، والبروب بيسجّل الرقم.
 * ٢. **توفير الطاقة:** على وضع توفير البطارية الزجاج بيرسم مصمت بلا تمويه. العقد ده بيتقاس على
 *    [Glass.powerSave] — نفس الدالة اللي [zadGlass] بيقرا منها، يعني المسار اللي المستخدم بيشوفه فعلًا.
 *
 * **حد مكتوب مش مخفي:** GlassV2 نفسه (ملف app2/GlassV2.kt) لسه مفيهوش فرع لتوفير الطاقة،
 * و`V2GlassProbe` مفيهوش عدّاد `solid`. الملف ده كان متوقف في `tools/pending/` لأن حالاته كانت
 * بتدوّر على العدّاد ده؛ رجع هنا بيسأل السؤال اللي الكود بيرد عليه النهاردة، والفرق مسجّل في
 * تقرير المسحة. لما مالك طبقة v2 يوصّل الفرع، الحالتين دول يتحوّلوا لـGlassV2 في سطرين.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class GlassV2Test {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun up() {
        val app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app)
        CryptoStore.init(app)
        V2GlassProbe.reset()
        ShadowPowerManager.reset()
    }

    @After
    fun down() {
        V2GlassProbe.reset()
        ShadowPowerManager.reset()
    }

    private fun setPowerSave(on: Boolean) {
        shadowOf(RuntimeEnvironment.getApplication().getSystemService(android.os.PowerManager::class.java))
            .setIsPowerSaveMode(on)
    }

    @Test
    fun theThirdNestedSurfaceFlattensAndTheProbeSaysSo() {
        compose.setContent {
            GlassV2 {
                GlassV2 {
                    GlassV2 {
                        Text("تالت سطح")
                    }
                }
            }
        }
        compose.waitForIdle()
        assertEquals("سطحين زجاج بس", 2, V2GlassProbe.rendered)
        assertEquals("التالت نزل مصمت", 1, V2GlassProbe.flattened)
        assertEquals("أقصى عمق", 2, V2GlassProbe.maxDepthSeen)
        compose.onNodeWithText("تالت سطح").assertExists()
    }

    @Test
    fun normalBatteryKeepsTheGlassOn() {
        setPowerSave(false)
        assertFalse("الزجاج شغال في الوضع العادي", Glass.powerSave(RuntimeEnvironment.getApplication()))
    }

    @Test
    fun batterySaverTurnsTheGlassSolid() {
        setPowerSave(true)
        assertTrue("وضع التوفير: الزجاج مصمت", Glass.powerSave(RuntimeEnvironment.getApplication()))
    }
}
