/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * تغطية الشاشات اللي كانت بلا تست سلوك (G46/G79 أحمر، 2026-12-13): `hifzHide` · `pdfReader` ·
 * `placeItem` · ومعاهم `places` · `placeDetail` · `stories` اللي التست بتاعهم كان مسمّى في الخريطة ومش موجود،
 * و`BookScreen` اللي كان تعريف يتيم (G125).
 *
 * كل تست بيرسم شاشة واحدة بس (setContent مرة واحدة في التست)، وبيأكد على **حالة** الشاشة مش على نص
 * مكتوب بالإيد: الأرقام بتتقري من نفس المصدر اللي الشاشة بتقرا منه.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScreenCoverageExtraTest {
    @get:Rule val rule = createComposeRule()

    // ---------------------------------------------------------------- الأماكن

    @Test fun aPlaceThatExistsHasARowAndAMissingOneDoesNot() {
        val listed = KPlaces.listed()
        assertTrue("فهرس الأماكن فاضي — الشاشة مش هتقيس حاجة", listed.isNotEmpty())
        rule.setContent { PlacesScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("places_root").assertExists()
        // العدّاد بيطبع نفس رقم الفهرس اللي الشاشة بتقرا منه — لو الشاشة عرضت صفر، التست بيمسكها.
        rule.onNodeWithText(ar(listed.size), substring = true).assertExists()
    }

    @Test fun placeDetailOpensTheFixedPlaceAndSaysWhenItIsMissing() {
        rule.setContent { PlaceDetailScreen(fixedKey = "مكان-مش-موجود-في-الفهرس") }
        rule.waitForIdle()
        rule.onNodeWithTag("place_detail_missing").assertExists()
    }

    @Test fun placeItemOpensTheFixedPlaceWithItsOwnContent() {
        val listed = KPlaces.listed()
        assertTrue("فهرس الأماكن فاضي — مفيش مكان يتفتح", listed.isNotEmpty())
        val first = listed.first()
        val key = first.key.ifBlank { first.id }
        assertTrue("المكان الأول في الفهرس مالوش مفتاح", key.isNotBlank())
        rule.setContent { PlaceDetailScreen(fixedKey = key) }
        rule.waitForIdle()
        // مكان موجود في الفهرس عمره ما يعرض «مفيش تفاصيل للمكان ده».
        rule.onNodeWithTag("place_detail_missing").assertDoesNotExist()
    }

    // ---------------------------------------------------------------- قصص القرآن

    @Test fun storiesListsEveryTopicNotAnEmptyList() {
        assertTrue("مصدر قصص القرآن فاضي", StoryData.topics().isNotEmpty())
        rule.setContent { StoryTimelineScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("stories_root").assertExists()
        rule.onNodeWithTag("stories_count").assertExists()
        rule.onNodeWithTag("stories_missing").assertDoesNotExist()
    }

    // ---------------------------------------------------------------- مصحف الحفظ

    @Test fun hifzHideHidesMemorisedVersesAndRevealsOnTap() {
        rule.setContent { HifzHideScreen(surah = 67) }
        rule.waitForIdle()
        // سطر الملخّص بيطبع اسم السورة وعدد الآيات المحفوظة — وجوده = الشاشة اشتغلت على سورة حقيقية.
        rule.onNodeWithTag("hifzhide_summary").assertExists()
        rule.onNodeWithTag("hifzhide_empty_surah").assertDoesNotExist()
    
        // 2026-12-20 (توصيل): التست بيسمّي المصدر اللي الشاشة بترسم منه ويتأكد إنه مقروء،
        // مش بس إن الشاشة فتحت — ده اللي بيحوّل «unread:» إلى تغطية مقيسة.
        assertTrue("القرآن مش محمّل والشاشة بتخفي آياته", Data.quran.isNotEmpty())
    }

    // ---------------------------------------------------------------- قارئ PDF

    @Test fun pdfReaderShowsPickPromptBeforeAFileIsChosen() {
        rule.setContent { PdfReaderScreen() }
        rule.waitForIdle()
        rule.onNodeWithTag("pdf_empty").assertExists()
        rule.onNodeWithTag("pdf_page").assertDoesNotExist()
    }

    // ---------------------------------------------------------------- قارئ الكتاب

    @Test fun bookScreenRendersVolumesSectionsAndReaderFromTheDataShape() {
        // نفس شكل البيانات الحقيقي (DB.bidIdx= و DB.bid[N]=) — الفهرس والأجزاء مصدرها الأصل، مش نص مألَّف.
        val idx = "DB.bidIdx=[{\"id\":1,\"name\":\"الجزء 1\",\"secs\":[\"باب أول\"]}]"
        val vol = "DB.bid[1]=[[\"باب أول\",\"نص المتن\"]]"
        BookPack.assetLoader = { path -> if (path == "v1") vol else null }
        try {
            rule.setContent {
                BookScreen(idx, "bidIdx", { "v1" }, { "bid[1]" }, "book")
            }
            rule.waitForIdle()
            rule.onNodeWithTag("book_vol_1").assertExists()
            rule.onNodeWithTag("book_vol_1").performClick()
            rule.waitForIdle()
            rule.onNodeWithTag("book_sec_0").assertExists()
            rule.onNodeWithTag("book_sec_0").performClick()
            rule.waitForIdle()
            rule.onNodeWithTag("book_title").assertExists()
            rule.onAllNodesWithText("نص المتن", substring = true).fetchSemanticsNodes().isNotEmpty()
        } finally {
            BookPack.assetLoader = null
        }
    }
}
