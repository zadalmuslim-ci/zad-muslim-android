/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Item 13, the visible half: four calendars on one screen and the official holidays from data/events.js.
 *  Robolectric: JVM only, not a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class CalendarsTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @org.junit.Before fun ready() { rule.waitUntil(10000) { Data.ready.value || Data.loadFailed.value }; assertTrue("content load failed: " + ErrLog.snapshot().takeLast(3), Data.ready.value) }

    @Test fun officialHolidaysAreReadFromTheirOwnFile() {
        val js = Assets.events
        println("DEBUG events_len=${js.length} report_checked=${DataStore.report.checked} bad=${DataStore.report.unrecoverable} isolated=${DataStore.report.isolated} dirfile=" + java.io.File(DataStore.dir, "events.js").let { it.isFile.toString() + ":" + it.length() })
        assertTrue("events.js not loaded", js.isNotBlank())
        val all = Calendars.fixed(zadcore.Jx.map(zadcore.DataJs.parse(Calendars.stripComments(js), "events"))?.get("g"))
        assertEquals("official holidays", 8, all.size)
        val up = Calendars.upcoming(js, LocalDate.of(2026, 12, 5), 5)
        assertEquals("upcoming", 5, up.size)
        assertEquals("first", "رأس السنة الميلادية", up[0].name)
        assertEquals("first date", LocalDate.of(2027, 1, 1), up[0].date)
        // قرار 2026-12-06: قبل الإصلاح الدالة كانت بتقرا "g" بس، فالتست ده كان بيقفل الترتيب القديم
        // (ميلادي فقط). بعد ما الهجري دخل، الإسراء والمعراج (٢٧ رجب ١٤٤٨ = ٥ يناير ٢٠٢٧) بقى التانى.
        assertEquals("second", "الإسراء والمعراج", up[1].name)
        assertEquals("second date", LocalDate.of(2027, 1, 5), up[1].date)
        assertEquals("second source", "hijri", up[1].source)
        assertEquals("third", "عيد الميلاد المجيد (القبطي)", up[2].name)
        assertTrue("كل مصدر لازم يظهر", up.map { it.source }.toSet().containsAll(listOf("pres", "hijri")))
        assertTrue("days must be ahead", up.all { it.days > 0 })
        println("HOLIDAYS_OFFICIAL=${all.size} UPCOMING=" + up.joinToString(" | ") { "${it.name}@${it.date}" })
    }

    @Test fun screenIsRegisteredWithADataProbe() {
        val d = Registry.all().firstOrNull { it.id == "calendars" }
        org.junit.Assert.assertNotNull("screen not registered", d)
        val p = d!!.probe()
        val today = LocalDate.now()
        val cop = zadcore.Coptic.fromGregorian(today)
        assertEquals("probe must be the Coptic month name", zadcore.Coptic.monthName(cop[1]), p)
        println("CAL_SCREEN_REGISTERED probe=$p coptic=" + cop.toList())
    }
}
