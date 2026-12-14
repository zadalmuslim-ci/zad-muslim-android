/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * سلوك شاشة «خريطة العالم» (`worldmap`) — **من السجل نفسه**، مش الـcomposable لوحده.
 *
 * التست بيثبت تلات حاجات على الأصل المشحون:
 * ١) الشاشة **مسجّلة** وبروبها بيقرا الطبقة فعلًا (`طبقة z0-3: ١٦٧ دولة`) — مش نص ثابت.
 * ٢) المحتوى بيرسم `zworld_root` و`zworld_canvas` (الخريطة مش شاشة فاضية).
 * ٣) **تفاعل ونتيجة**: إيماءة تكبير حقيقية بتغيّر لافتة التكبير — «الفتح لوحده مش سلوك».
 *
 * **غير مقيس هنا:** زمن الفريم على ARM والذاكرة — دول على الإيموليتور.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WorldMapScreenTest {

    @get:Rule val rule = createComposeRule()

    @Before fun loadShippedAssets() {
        Assets.worldZ03 = File("src/main/assets/world_z0_3.js").readText()
        Assets.worldZ46 = File("src/main/assets/world_z4_6.js").readText()
        Assets.worldZ79 = File("src/main/assets/world_z7_9.js").readText()
        Assets.places = File("src/main/assets/places_all.js").readText()
        Assets.kmap = File("src/main/assets/world_map.js").readText()
        ZWorld.reset()
        KPlaces.resetForTest()
    }

    private fun zoomText(): String =
        rule.onNodeWithTag("zworld_zoom").fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: ""

    @Test fun worldMapScreenOpensItsShippedLayerAndZoomChangesTheLabel() {
        val def = Registry.byId("worldmap")
        assertTrue("شاشة worldmap مش مسجّلة", def != null)
        assertEquals("معرّف الشاشة اتغيّر", "worldmap", def!!.id)

        // البروب بيقرا الطبقة المشحونة: رقم من البيانات مش ثابت.
        val probe = def.probe()
        val z03 = ZWorld.level(ZWORLD_NAME_Z03)
        assertTrue("الطبقة z0-3 مش مقروءة من الأصل", z03 != null && z03.countries.isNotEmpty())
        assertTrue("البروب مش فيه عدد الدول: «$probe»", probe.contains(ar(z03!!.countries.size)))

        rule.setContent { def.content() }
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("zworld_root").fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(UiWait.CAP_MS) { rule.onAllNodesWithTag("zworld_canvas").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()

        val before = zoomText()
        assertTrue("مفيش لافتة تكبير: «$before»", before.startsWith("×"))

        // تفاعل حقيقي: تكبير بإصبعين.
        rule.onNodeWithTag("zworld_box").performTouchInput {
            pinch(
                start0 = center - Offset(width * 0.45f, 0f),
                end0 = center - Offset(width * 0.05f, 0f),
                start1 = center + Offset(width * 0.45f, 0f),
                end1 = center + Offset(width * 0.05f, 0f),
            )
        }
        rule.waitForIdle()
        val after = zoomText()
        println("ZWORLD_ZOOM before=$before after=$after probe=$probe")
        assertNotEquals("إيماءة التكبير ماغيّرتش اللافتة (قبل=$before بعد=$after)", before, after)
    }
}
