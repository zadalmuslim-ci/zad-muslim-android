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
import java.time.LocalDate

/** سلوك [PrayerTracker]: خمس بتات لليوم، الضغطة بتقلب بتة واحدة، والتصدير/الاستيراد بيرجّع نفس الحالة. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrayerTrackerTest {
    private lateinit var app: Context
    private val day = "2026-12-11"

    @Before fun setUp() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        CryptoStore.writeNow("ptrack_" + day, "00000".toByteArray())
    }

    @Test fun toggleFlipsOnlyThatPrayerAndSurvivesReread() {
        assertFalse(PrayerTracker.isDone(day, PrayerTracker.Prayer.FAJR))
        assertTrue("الضغطة الأولى تسجّل", PrayerTracker.toggle(day, PrayerTracker.Prayer.FAJR))
        assertTrue(PrayerTracker.isDone(day, PrayerTracker.Prayer.FAJR))
        assertFalse("صلاة تانية ما اتغيّرتش", PrayerTracker.isDone(day, PrayerTracker.Prayer.DHUHR))
        assertFalse("الضغطة التانية تلغي", PrayerTracker.toggle(day, PrayerTracker.Prayer.FAJR))
        assertFalse(PrayerTracker.isDone(day, PrayerTracker.Prayer.FAJR))
    }

    @Test fun setWritesTheExplicitStateInTheRightSlot() {
        PrayerTracker.set(day, PrayerTracker.Prayer.ISHA, true)
        val mask = PrayerTracker.read(day)
        assertEquals("العشاء هي البتة الخامسة", intArrayOf(0, 0, 0, 0, 1).toList(), mask.toList())
        PrayerTracker.set(day, PrayerTracker.Prayer.ISHA, false)
        assertEquals(intArrayOf(0, 0, 0, 0, 0).toList(), PrayerTracker.read(day).toList())
    }

    @Test fun missingOrCorruptDayReadsAsAllZeros() {
        assertEquals(5, PrayerTracker.read("1999-01-01").size)
        assertTrue(PrayerTracker.read("1999-01-01").all { it == 0 })
        CryptoStore.writeNow("ptrack_" + day, "1x1".toByteArray())
        assertEquals("أي خانة مش '1' تبقى صفر", intArrayOf(1, 0, 1, 0, 0).toList(), PrayerTracker.read(day).toList())
    }

    @Test fun exportThenImportRoundTripsTheState() {
        PrayerTracker.set(day, PrayerTracker.Prayer.FAJR, true)
        PrayerTracker.set(day, PrayerTracker.Prayer.MAGHRIB, true)
        val text = PrayerTracker.export(listOf(day))
        assertEquals("$day:10010", text)
        CryptoStore.writeNow("ptrack_" + day, "00000".toByteArray())
        assertEquals("يوم واحد اتقرأ", 1, PrayerTracker.import(text))
        assertEquals(intArrayOf(1, 0, 0, 1, 0).toList(), PrayerTracker.read(day).toList())
    }

    @Test fun byIdMapsKnownIdsAndReturnsNullForUnknown() {
        assertEquals(PrayerTracker.Prayer.FAJR, PrayerTracker.byId("fajr"))
        assertEquals(PrayerTracker.Prayer.ISHA, PrayerTracker.byId("isha"))
        assertNull(PrayerTracker.byId("fajr2"))
        assertNull(PrayerTracker.byId(""))
        assertEquals(day, PrayerTracker.dayKey(LocalDate.parse(day)))
    }
}
