/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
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
        CryptoStore.writeNow("adhan_voice_fajr", AdhanPrefs.DEFAULT_VOICE.toByteArray())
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

    @Test fun voiceOnlyFromTheAllowedList() {
        assertEquals(AdhanPrefs.DEFAULT_VOICE, AdhanPrefs.voice(fajr))
        // 2026-12-11: القايمة بقت من `res/raw` نفسها، فالصوت المقبول لازم يكون مفتاح مؤذن له ملف
        // (`azan_16dce64a.ogg`). «egypt» مكانت في القايمة المكتوبة بالإيد ومفيش لها ملف — بقت مرفوضة.
        AdhanPrefs.setVoice(fajr, "16dce64a")
        assertEquals("16dce64a", AdhanPrefs.voice(fajr))
        AdhanPrefs.setVoice(fajr, "صوت مش موجود")
        assertEquals("صوت برّه القايمة مالهوش أثر", "16dce64a", AdhanPrefs.voice(fajr))
        AdhanPrefs.setVoice(fajr, "egypt")
        assertEquals("مفتاح بلا ملف صوت مرفوض", "16dce64a", AdhanPrefs.voice(fajr))
        CryptoStore.writeNow("adhan_voice_fajr", "hacked".toByteArray())
        assertEquals("صوت تالف في المخزن يرجع للافتراضي", AdhanPrefs.DEFAULT_VOICE, AdhanPrefs.voice(fajr))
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
