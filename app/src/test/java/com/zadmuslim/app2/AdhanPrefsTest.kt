/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** سلوك [AdhanPrefs] على مخزن حقيقي (CryptoStore)، لكل صلاة لوحدها. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdhanPrefsTest {
    private lateinit var app: Context
    private val fajr = PrayerTracker.Prayer.FAJR
    private val dhuhr = PrayerTracker.Prayer.DHUHR

    @Before fun setUp() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        CryptoStore.writeNow("adhan_lead_fajr", "0".toByteArray())
        CryptoStore.writeNow("adhan_lead_dhuhr", "0".toByteArray())
        CryptoStore.writeNow("adhan_silent_fajr", "0".toByteArray())
    }

    @Test fun leadAcceptsOnlyTheDeclaredStepsAndIsPerPrayer() {
        assertEquals("الافتراضي مقفول", 0, AdhanPrefs.lead(fajr))
        AdhanPrefs.setLead(fajr, 10)
        assertEquals(10, AdhanPrefs.lead(fajr))
        AdhanPrefs.setLead(fajr, 7) // مش من السلّم ⇒ مرفوض
        assertEquals("قيمة مش في السلّم مالهاش أثر", 10, AdhanPrefs.lead(fajr))
        assertEquals("صلاة تانية ما اتغيّرتش", 0, AdhanPrefs.lead(dhuhr))
    }

    @Test fun corruptStoredLeadFallsBackToZero() {
        CryptoStore.writeNow("adhan_lead_fajr", "7".toByteArray())
        assertEquals("قيمة تالفة في المخزن لازم ترجع ٠", 0, AdhanPrefs.lead(fajr))
        CryptoStore.writeNow("adhan_lead_fajr", "غير رقم".toByteArray())
        assertEquals("نص مش رقم لازم يرجع ٠", 0, AdhanPrefs.lead(fajr))
    }

    @Test fun silentZeroesTheVolumeButKeepsTheAlert() {
        assertEquals(1f, AdhanPrefs.volumeFor(fajr), 0f)
        AdhanPrefs.setSilent(fajr, true)
        assertTrue(AdhanPrefs.silent(fajr))
        assertEquals("الصامت = مستوى صوت صفر", 0f, AdhanPrefs.volumeFor(fajr), 0f)
        AdhanPrefs.setSilent(fajr, false)
        assertFalse(AdhanPrefs.silent(fajr))
        assertEquals(1f, AdhanPrefs.volumeFor(fajr), 0f)
    }

    /**
     * 2026-12-12 (عيب مقيس): الصوت لكل صلاة كان في نسختين — `AdhanPrefs.voice` (اللي الشاشة بتكتب فيه)
     * و`PrayerSettings.voiceOf` (اللي FridayScheduler و PrayerAlarms بيقراوا منه). يعني المستخدم يختار
     * صوت من الإعدادات والمنبّه يمشي على صوت تاني. التست ده بيثبت إن الاختيار بقى في **مصدر المنبّه** وحده،
     * وإنه لكل صلاة لوحدها.
     */
    @Test fun voiceIsPerPrayerAndSavedInTheSourceTheAlarmReads() {
        PrayerSettings.forget()
        val st = AdhanSettingsState(app)
        assertEquals(PrayerSettings.DEFAULT_VOICE, st.s.voiceOf("fajr"))
        val key = AdhanPrefs.VOICES.firstOrNull() ?: PrayerSettings.DEFAULT_VOICE
        st.setVoice("fajr", key)
        assertEquals(
            "الاختيار لازم يتحفظ في نفس المصدر اللي المنبّه بيقرا منه",
            key, PrayerSettings.load(app).voiceOf("fajr"),
        )
        assertEquals(
            "صلاة تانية ما اتغيّرتش",
            PrayerSettings.DEFAULT_VOICE, PrayerSettings.load(app).voiceOf("dhuhr"),
        )
    }

    @Test fun preAdhanAtOffsetsByTheLeadOrIsNull() {
        val adhan = 1_700_000_000_000L
        assertNull("مقفول ⇒ مفيش تنبيه", AdhanPrefs.preAdhanAt(adhan, fajr))
        AdhanPrefs.setLead(fajr, 15)
        assertEquals(adhan - 15 * 60_000L, AdhanPrefs.preAdhanAt(adhan, fajr))
        AdhanPrefs.setLead(fajr, 5)
        assertEquals(adhan - 5 * 60_000L, AdhanPrefs.preAdhanAt(adhan, fajr))
    }
}
