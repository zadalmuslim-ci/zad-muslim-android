/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-11 (أمر المالك): الاختيار العام للمؤذن كان بيتقرأ في النسخ الاحتياطي بس، والمنبّه بيمشي على
 * الافتراضي — يعني المستخدم يختار مؤذن والشاشة تعرضه والمنبّه يسمّعه القطامي. القاعدة الجديدة:
 * صوت الصلاة المخصص لو موجود ⇒ الاختيار العام ⇒ الافتراضي.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class MuezzinFallbackTest {

    @Test
    fun `الاختيار العام بيوصل للمنبّه لو مفيش صوت مخصص`() {
        CryptoStore.writeNow("muezzin", "41de7c36".toByteArray())
        assertEquals("41de7c36", PrayerSettings.DEFAULT.voiceOf("fajr"))
    }

    @Test
    fun `الصوت المخصص بيغلب الاختيار العام`() {
        CryptoStore.writeNow("muezzin", "41de7c36".toByteArray())
        val s = PrayerSettings.DEFAULT.withVoice("fajr", "ba388fa6")
        assertEquals("ba388fa6", s.voiceOf("fajr"))
        assertEquals("41de7c36", s.voiceOf("dhuhr"))
    }

    @Test
    fun `اختيار عام تالف بيرجع للافتراضي`() {
        CryptoStore.writeNow("muezzin", "not_a_real_key".toByteArray())
        assertEquals(PrayerSettings.DEFAULT_VOICE, PrayerSettings.DEFAULT.voiceOf("fajr"))
    }
}
