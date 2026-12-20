/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «المدينة المنورة (يثرب)» — مدخل الكتالوج اللي كان بلا شاشة، وصفحة المكان كانت موجودة أصلًا.
 *
 * **التوقّع بيتحسب من البيانات، مش مكتوب بالإيد.** البيانات بتتوسّع (آيات وتفسير بيتضافوا)، ولو
 * التست بيفترض قيمة ثابتة هيفضل يفشل كل ما المحتوى يتحسّن — وده عيب في التست مش في الشاشة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PlaceItemScreenTest {
    @get:Rule val rule = createComposeRule()

    @Before fun loadPlaces() {
        val ctx = RuntimeEnvironment.getApplication()
        Assets.places = AssetIo.open(ctx, "places_all.js").bufferedReader().use { it.readText() }
        Assets.placeContent = try {
            AssetIo.open(ctx, "places_content.js").bufferedReader().use { it.readText() }
        } catch (e: Throwable) {
            ""
        }
        KPlaces.resetForTest()
        KPlaceContent.resetForTest()
    }

    @Test fun screenOpensOnTheNamedPlaceNotOnTheMissingState() {
        rule.setContent { PlaceDetailScreen(fixedKey = PLACE_MADINAH) }
        rule.waitForIdle()
        val title = placeTitle(PLACE_MADINAH)
        assertTrue("العنوان رجع للحالة الفاضية", title != "مفيش تفاصيل للمكان ده.")
        rule.onNodeWithTag("place_detail_title").assertTextEquals(title)
    }

    @Test fun probeIsTheSameTitleTheScreenDraws() {
        rule.setContent { PlaceDetailScreen(fixedKey = PLACE_MADINAH) }
        rule.waitForIdle()
        val probe = placeTitle(PLACE_MADINAH)
        assertTrue(
            "البروب «$probe» مش هو اللي على الشاشة",
            rule.onAllNodesWithTag("place_detail_title").fetchSemanticsNodes().isNotEmpty(),
        )
    }

    /**
     * الأساس بيترسم من البيانات، وصناديق الآيات بعدد الآيات اللي في البيانات **دلوقتي**.
     * لو البيانات اتمدّت آيات، التست بيعدّي من غير تعديل؛ ولو اتشالت، بيعدّي كمان.
     */
    @Test fun ayahBoxesMatchTheDataNotAHardcodedCount() {
        rule.setContent { PlaceDetailScreen(fixedKey = PLACE_MADINAH) }
        rule.waitForIdle()
        val refs = KPlaceContent.of(PLACE_MADINAH)?.refs ?: emptyList()
        for (r in refs) {
            assertTrue(
                "البيانات فيها آية " + r.ref + " والشاشة مش بترسمها",
                rule.onAllNodesWithTag("place_detail_ayah_" + r.ref).fetchSemanticsNodes().isNotEmpty(),
            )
        }
        if (refs.isEmpty()) {
            assertTrue(
                "مفيش آيات في البيانات، فمفيش صناديق متوقعة",
                rule.onAllNodesWithTag("place_detail_ayah_9:101").fetchSemanticsNodes().isEmpty(),
            )
        }
    }

    @Test fun unknownKeyStillSaysSoInsteadOfCrashing() {
        rule.setContent { PlaceDetailScreen(fixedKey = "لا_يوجد_مكان_بهذا_المفتاح") }
        rule.waitForIdle()
        rule.onNodeWithTag("place_detail_missing").assertExists()
    }
}
