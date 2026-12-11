/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/** A reader that fails must reach the reader of the app as its own line, carrying the message the fix plan names.
 *  Logging is not proof: every case here drives a real reader with a broken input, then asserts the line the app
 *  shows. Nine cases cover the nine distinct messages the nineteen catch sites carry. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class FaultLineTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun everyReaderFailureReachesTheReader() {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        assertTrue("Data.ready never became true", Data.ready.value)
        compose.waitUntil(20000) { compose.onAllNodesWithTag("home_quran").fetchSemanticsNodes().isNotEmpty() }
        val ctx = RuntimeEnvironment.getApplication()
        val savedLoader = BookPack.assetLoader
        val cases = listOf<Pair<String, () -> Unit>>(
            Faults.MSG_BOOK_BAD to { Books.sections("", "x") },
            Faults.MSG_LIB to { Oi.load("{") },
            Faults.MSG_FATAWA to { Fatawa.meta("", "x") },
            Faults.MSG_HADITH to { Hadiths.parse("window.HAD_X={", "HAD_X") },
            Faults.MSG_BOOK to {
                BookPack.assetLoader = { "window.X={" }
                Direct.volumes(OiBook("k", "c", "n", "", "", "", 1, null, shape = "had", glob = "X", files = listOf("f")))
            },
            Faults.MSG_CAL to { Calendars.upcoming("", LocalDate.of(2026, 12, 5), 3) },
            Faults.MSG_SEARCH to { orNull<Int> { throw RuntimeException("boom") } },
            Faults.MSG_ALARM to {
                AlarmScheduler.exactCheckForTest = { throw IllegalStateException("denied") }
                AlarmScheduler.canExactNow(ctx)
            },
            Faults.MSG_CONTENT to { assetText(ctx, "no_such_asset_xyz.js") },
        )
        val seen = ArrayList<String>()
        for ((msg, act) in cases) {
            compose.runOnUiThread { Faults.clear(); act() }
            compose.waitForIdle()
            assertEquals("the reader did not report this failure: $msg", msg, Faults.last?.msg)
            compose.onNodeWithTag("fault_line").assertExists()
            compose.onNodeWithTag("fault_line").assertTextEquals(msg)
            compose.runOnUiThread { Faults.clear() }
            compose.waitForIdle()
            compose.onNodeWithTag("fault_line").assertDoesNotExist()
            seen.add(msg)
        }
        BookPack.assetLoader = savedLoader
        AlarmScheduler.exactCheckForTest = null
        println("FAULT_LINE_CASES " + seen.size + " :: " + seen.joinToString(" | "))
    }
}
