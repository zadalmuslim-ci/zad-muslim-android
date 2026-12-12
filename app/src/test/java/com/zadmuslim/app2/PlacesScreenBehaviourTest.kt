/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «أماكن القرآن والسيرة» — الصف A4 ليها `read` (مفيش فعل بطل)، فالتست بيحرس **الربط** مش الشكل:
 * القايمة بتتحمّل من الأصل المشحون، والعدّاد بيحسب من البيانات، والبحث اللي مبيوصلش لحاجة بيقول
 * السبب بدل قايمة فاضية.
 *
 * **مفيش رقم مكتوب بالإيد:** العدّاد المتوقّع بيتحسب من `KPlaces.listed()` نفسها.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PlacesScreenBehaviourTest {
    @get:Rule val rule = createComposeRule()

    private val rowTag = SemanticsMatcher("tag starts with place_") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("place_") == true
    }

    @Before fun loadPlaces() {
        val ctx = RuntimeEnvironment.getApplication()
        Assets.places = ctx.assets.open("places_all.js").bufferedReader().use { it.readText() }
        KPlaces.resetForTest()
    }

    @Test fun theListIsLoadedFromTheShippedAssetAndTheCountComesFromTheData() {
        val all = KPlaces.listed()
        assertTrue("الأصل المشحون فاضي — التست مالوش معنى", all.isNotEmpty())
        rule.setContent { PlacesScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("places_root").assertExists()
        rule.onNodeWithTag("places_count")
            .assertTextEquals("أماكن القرآن والسيرة — " + ar(all.size) + " من " + ar(all.size))
        assertTrue("مفيش ولا صف مكان مرسوم", rule.onAllNodes(rowTag).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun aSearchThatMatchesNothingSaysWhyInsteadOfAnEmptyList() {
        rule.setContent { PlacesScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("places_q").performTextInput("ززززززز")
        rule.waitForIdle()
        rule.onNodeWithTag("places_empty").assertExists()
        rule.onNodeWithTag("places_count")
            .assertTextEquals("أماكن القرآن والسيرة — ٠ من " + ar(KPlaces.listed().size))
    }

    @Test fun searchFindsThePlaceByItsOwnName() {
        val all = KPlaces.listed()
        val target = all.first()
        assertTrue("مكان أول بلا اسم — البيانات مش سليمة", target.id.isNotBlank())
        val hits = searchPlaces(target.id, all)
        assertTrue("البحث باسم المكان نفسه مالقاهوش", hits.any { it.id == target.id })
        assertEquals("بحث بلا نتيجة رجّع صفوف", 0, searchPlaces("ززززززز", all).size)
    }
}
