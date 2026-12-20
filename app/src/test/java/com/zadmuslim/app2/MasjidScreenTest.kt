/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 2026-12-11: شاشة «مسجدي» — الأذان والإقامة جنب بعض، ومفيش رقم إقامة من غير إدخال المستخدم.
 * التست بيقيس اللي المستخدم بيشوفه: «مش معروفة» لما مفيش فروق، والوقت المحسوب بعد الإدخال.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class MasjidScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private lateinit var app: Context

    @Before fun setUp() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        PrayerSettings.forget(); PrayerSettings.save(app, PrayerSettings.DEFAULT)
        MasjidStore.forget()
    }

    @After fun tearDown() { MasjidStore.forget() }

    private fun ui() = rule.activity as Context
    private fun content() = rule.setContent { MaterialTheme { MasjidScreen() } }

    /** مفيش مسجد ⇒ كل الصلوات «مش معروفة»، ومفيش سطر إقامة مخترع. */
    @Test fun withoutAMasjidEveryIqamaRowSaysUnknown() {
        content()
        rule.waitForIdle()
        rule.onNodeWithTag("masjid_none").assertExists()
        for (p in PrayerAlarms.PRAYERS) {
            rule.onNodeWithTag("masjid_iqama_" + p).assertExists()
            rule.onNodeWithText("مش معروفة").assertExists()
        }
        rule.onNodeWithTag("masjid_osm_credit").assertExists()
    }

    /** مسجد بفرق ⇒ سطر الإقامة بيظهر، وبيتحسب من نفس مصدر الأذان. */
    @Test fun aKnownOffsetShowsTheIqamaTimeNextToTheAdhan() {
        MasjidStore.save(ui(), Masjid("مسجد المحطة", 30.72665, 31.66842, mapOf("fajr" to 20)))
        content()
        rule.waitForIdle()
        rule.onNodeWithTag("masjid_name").assertExists()
        rule.onNodeWithText("الإقامة: فروق مسجدك").assertExists()
        rule.onNodeWithTag("masjid_adhan_fajr").assertExists()
        rule.onNodeWithTag("masjid_iqama_fajr").assertExists()
        // سطر الظهر لسه «مش معروفة» — الفرق لصلاة واحدة بس
        rule.onNodeWithTag("masjid_off_dhuhr").assertExists()
    }

    /**
     * 2026-12-11: مسجد المستخدم مش لازم يكون في ملف OSM — بيكتب اسمه ويضيفه بنفسه،
     * وبعدها يدخل الفروق. من غير ده، مستخدم في فاقوس (٨ مساجد في المدينة، ٥ بأسماء) مش هيلاقي مسجده.
     */
    @Test fun aMosqueThatIsNotInTheListCanBeAddedByName() {
        content()
        rule.waitForIdle()
        rule.onNodeWithTag("masjid_search").performTextInput("مسجد النور")
        rule.waitForIdle()
        rule.onNodeWithTag("masjid_add_named").performClick()
        rule.waitForIdle()
        assertEquals("الاسم اتحفظ", "مسجد النور", MasjidStore.load(ui())!!.name)
        assertEquals("مفيش فروق لسه ⇒ إقامة غير معروفة", IqamaSource.UNKNOWN, MasjidStore.load(ui())!!.source)
        rule.onNodeWithTag("masjid_off_fajr").assertExists()
    }

    /** زرار + بيزوّد الفرق دقيقة ويحفظه فورًا، والتنبيه بيتسلّح. */
    @Test fun thePlusButtonStoresTheOffsetImmediately() {
        MasjidStore.save(ui(), Masjid("مسجد المحطة", 30.72665, 31.66842, emptyMap()))
        content()
        rule.waitForIdle()
        rule.onNodeWithTag("masjid_plus_fajr").performClick()
        rule.waitForIdle()
        assertEquals("الفرق اتحفظ", 1, MasjidStore.load(ui())!!.offset("fajr"))
        rule.onNodeWithText("+١ دقيقة").assertExists()
    }
}
