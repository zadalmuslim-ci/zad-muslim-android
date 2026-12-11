/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.After
import org.junit.Assert.assertEquals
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
 * الزجاج بتاع v2 — الحاجتين اللي بيتحكموا في سلوكه، مقاستين مش موصوفين:
 * ١. **حارس التعشيش:** تالت سطح متداخل بينزل مصمت (`MAX_NESTED = 2`)، والبروب بيسجّل الرقم.
 * ٢. **توفير الطاقة:** لما البطارية على وضع التوفير، السطح بيترسم مصمت بلا زجاج ولا تمويه —
 *    نفس مسار [zadGlass]، وده اللي كان ناقص قبل ما GlassV2 يبقى سطح صفحات.
 *
 * قبل الملف ده كان GlassV2 بلا أي تست (صفر تغطية) وموصول في شاشة واحدة.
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
    fun powerSaveRendersSolidInsteadOfGlass() {
        setPowerSave(false)
        V2GlassProbe.reset()
        compose.setContent { GlassV2 { Text("زجاج") } }
        compose.waitForIdle()
        assertEquals("مفيش زجاج في وضع الطاقة العادي", 0, V2GlassProbe.solid)
        assertEquals("سطح زجاج واحد", 1, V2GlassProbe.rendered)
    }

    @Test
    fun batterySaverTakesTheSolidPath() {
        setPowerSave(true)
        V2GlassProbe.reset()
        compose.setContent { GlassV2 { Text("مصمت") } }
        compose.waitForIdle()
        assertEquals("وضع التوفير: سطح مصمت", 1, V2GlassProbe.solid)
        assertEquals("ولا سطح زجاج", 0, V2GlassProbe.rendered)
        compose.onNodeWithText("مصمت").assertExists()
    }
}
