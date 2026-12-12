/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «كنوز المعرفة» — الخريطة بتترسم **من الأصل المشحون**، والتكبير والتحريك بيغيّروا العرض فعلًا.
 *
 * **اللي بيتقاس:**
 * ١) البيانات: `world_map.js` و`places_all.js` بيتقرأوا من الأصول وبيطلّعوا عناصر. **مهم:**
 *    `KPlaces.listed()` بيرجع قائمة مدمجة لو الأصل فاضي — فالتست بيقيس `KPlacesData.parse(Assets.places)`
 *    نفسه، مش `listed()`، عشان الأصل الغايب ما يتداراش بالاحتياطي.
 * ٢) التكبير: إيماءة `pinch` حقيقية على الكانفس، ولافتة `kmap_zoom` اللي الشاشة بترسمها بتتغيّر.
 * ٣) التحريك: `swipeRight` حقيقية، والتكبير **ما بيتغيّرش** والكانفس لسه مرسوم.
 *
 * **اللي مش مقيس:** مسافة الإزاحة نفسها (dx/dy جوّه الـ`graphicsLayer` مش مقروءة من بره) —
 * فالتحريك هنا بيتقاس بأثره على التكبير ووجود الرسم، مش برقم إزاحة. ده مكتوب مش مسكوت عنه.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class KMapZoomPanTest {
    @get:Rule val rule = createComposeRule()

    @Before fun loadShippedAssets() {
        val ctx = RuntimeEnvironment.getApplication()
        KeyHolder.init(ctx); CryptoStore.init(ctx)
        Assets.kmap = ctx.assets.open("world_map.js").bufferedReader().use { it.readText() }
        Assets.places = ctx.assets.open("places_all.js").bufferedReader().use { it.readText() }
        KPlaces.resetForTest()
    }

    private fun zoomText(): String =
        rule.onNodeWithTag("kmap_zoom").fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: ""

    @Test fun theMapIsDrawnFromTheShippedDataAndPinchZoomsAndDragPans() {
        val countries = KMapData.parse(Assets.kmap)
        val places = KPlacesData.parse(Assets.places)
        assertTrue("world_map.js مش متقرا — الخريطة هتترسم فاضية", countries.isNotEmpty())
        assertTrue("places_all.js مش متقرا — مفيش دبابيس", places.isNotEmpty())

        rule.setContent {
            ZadKnowledgeMap(countries = countries, modifier = Modifier.fillMaxWidth().height(360.dp))
        }
        rule.waitForIdle()
        rule.onNodeWithTag("kmap_root").assertExists()
        rule.onNodeWithTag("kmap_canvas").assertExists()

        val before = zoomText()
        assertTrue("مفيش لافتة تكبير على الشاشة: «$before»", before.startsWith("×"))

        // (١) تكبير بإيماءة حقيقية
        rule.onNodeWithTag("kmap_canvas_box").performTouchInput {
            pinch(
                start0 = centerLeft,
                end0 = center - Offset(160f, 0f),
                start1 = centerRight,
                end1 = center + Offset(160f, 0f),
            )
        }
        rule.waitForIdle()
        val zoomed = zoomText()
        assertNotEquals("إيماءة التكبير ماغيّرتش الرقم المعروض", before, zoomed)

        // (٢) تحريك بإيماءة حقيقية — التكبير ما يتغيّرش
        rule.onNodeWithTag("kmap_canvas_box").performTouchInput { swipeRight() }
        rule.waitForIdle()
        assertEquals("التحريك غيّر التكبير", zoomed, zoomText())
        rule.onNodeWithTag("kmap_canvas").assertExists()
    }
}
