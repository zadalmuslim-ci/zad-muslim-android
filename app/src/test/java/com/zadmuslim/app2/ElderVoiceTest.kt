/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * النطق لكبار السن (2026-12-13): المفتاح `b12Elder` بقى مقروء، والنطق بيمرّ من مسار واحد.
 *
 * العيب اللي الملف ده بيقفله: المفتاح كان بيتخزن وما حد بيقراه. التستات بتقيس إن قلبه بيسجّل
 * القيمة **وبينطق**، وإن القفل بيسكّت، وإن الشاشات ما بتنطقش والمفتاح مقفول.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ElderVoiceTest {
    private val app: Context get() = ApplicationProvider.getApplicationContext()
    private val spoken = mutableListOf<String>()

    @Before fun setUp() {
        App.forget(); App.boot(app)
        UserData.put("b12Elder", "")
        spoken.clear()
        ElderVoice.seam = { spoken.add(it) }
    }

    @After fun tearDown() { ElderVoice.seam = null }

    @Test fun turningItOnStoresTheFlagAndSpeaks() {
        assertNull(ElderVoice.set(app, true))
        assertTrue(ElderVoice.enabled(app))
        assertEquals(1, spoken.size)
        assertTrue(spoken.first().isNotBlank())
    }

    @Test fun turningItOffSilencesAndClearsTheFlag() {
        ElderVoice.set(app, true)
        spoken.clear()
        assertNull(ElderVoice.set(app, false))
        assertFalse(ElderVoice.enabled(app))
        assertFalse(ElderVoice.speakIfEnabled(app, "أي كلام"))
        assertTrue("المفتاح مقفول يعني صفر نطق", spoken.isEmpty())
    }

    @Test fun aClosedSwitchNeverSpeaks() {
        assertFalse(ElderVoice.enabled(app))
        assertFalse(ElderVoice.speakIfEnabled(app, "سورة الكهف"))
        assertTrue(spoken.isEmpty())
    }

    @Test fun theScreenPathReachesTheVoiceWithTheRealText() {
        ElderVoice.set(app, true)
        spoken.clear()
        assertTrue(ElderVoice.speakIfEnabled(app, "النطق لوضع كبار السن"))
        assertEquals(listOf("النطق لوضع كبار السن"), spoken)
    }

    @Test fun blankTextIsNotSpoken() {
        ElderVoice.set(app, true)
        spoken.clear()
        assertFalse(ElderVoice.speak(app, "  "))
        assertTrue(spoken.isEmpty())
    }
}
