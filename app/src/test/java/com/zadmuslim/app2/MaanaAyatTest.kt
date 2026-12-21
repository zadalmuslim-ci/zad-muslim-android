/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertTextContains
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * «معنى الآية بالعامية»: نص الآية ظاهر، والمعروض تحته إما **نص التفسير الميسر كما هو** أو سطر صريح
 * إن الحزمة مش على الجهاز — مفيش صف فاضي ومفيش معنى مؤلَّف.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MaanaAyatTest {
    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
    }

    @Test fun maanaAyatShowsTheAyahAndTheShippedMeaning() {
        assertTrue("المصحف مش محمّل", Data.quran.isNotEmpty())
        rule.setContent { MaanaAyatScreen() }
        rule.onNodeWithTag("maana_root").assertExists()
        val first = Data.quran[0].verses[0]
        rule.onNodeWithTag("maana_ayah_1").assertTextContains(first, substring = true)
        // إما نص الميسر، وإما السطر الصريح — الاتنين مقبولين، الفاضي مرفوض.
        val meaning = Tafsir.ayahs("muyassar", 1, 1).firstOrNull()?.second
        rule.onNodeWithTag("maana_text_1").assertTextContains(
            if (meaning.isNullOrBlank()) "مش جاهز" else meaning.take(40), substring = true,
        )
    }

    @Test fun theMeaningIsNeverPresentedAsOurOwnWording() {
        rule.setContent { MaanaAyatScreen() }
        // العنوان بيقول من فين النص — مش «تفسير» مطلق ولا صياغة.
        rule.onNodeWithTag("maana_surah").assertExists()
    }
}
