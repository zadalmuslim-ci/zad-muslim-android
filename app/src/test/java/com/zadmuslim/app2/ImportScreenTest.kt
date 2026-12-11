/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.*
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** JVM only (Robolectric), not a device.
 *
 *  The corpus ships inside the APK, so the missing-corpus state never happens on a real build. The state is injected
 *  before the activity is created: no test waits for a condition that cannot occur, and no timeout is stretched.
 *  One test per class on purpose: the build runs one JVM per class (forkEvery = 1) because Compose/AppNotIdle state
 *  leaks between tests that share a JVM - sharing this class made the second test hang after the first one finished. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class ImportScreenTest {
    private val inject = object : ExternalResource() {
        override fun before() {
            Startup.auto = false
            CorpusImport.needed = true
            CorpusImport.skipped = false
        }
        override fun after() {
            CorpusImport.needed = false
            CorpusImport.skipped = false
        }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: TestRule = RuleChain.outerRule(inject).around(compose)

    /** Plain poll on the pack state: while Packs.init extracts the packs the main looper never idles, so an Espresso
     *  wait here reports AppNotIdle instead of the screen. */
    private fun awaitPacks() {
        val t0 = System.currentTimeMillis()
        var lastTick = -1
        while (!Packs.ready && System.currentTimeMillis() - t0 < 60000) {
            val tick = ((System.currentTimeMillis() - t0) / 10000).toInt()
            if (tick != lastTick) { lastTick = tick; println("IMPORT_STEP t=${tick * 10}s step=${Packs.step} ready=${Packs.ready}") }
            Thread.sleep(50)
        }
        println("IMPORT_PACKS ready=${Packs.ready} mode=${Packs.mode} error=${Packs.error} fault=${Faults.last?.msg} apk=${BookPack.reader != null} vol=${BookPack.volReader != null} gap=${BookPack.gapReader != null} new=${BookPack.newReader != null}")
    }

    /** Plain poll on the app state: Espresso idling is not usable while the startup threads are still running. */
    private fun awaitData() {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        assertTrue("Data.ready never became true", Data.ready.value)
    }

    /** Injected missing corpus: the screen must offer the file, its size line and both buttons. */
    @Test fun importScreenShowsFileAndButtonWhenCorpusIsMissing() {
        awaitData(); awaitPacks()
        /* Node existence is read straight from the semantics tree. Espresso's idle wait is unusable here: the same
           screen passes its sibling test, and the failure was AppNotIdle (an idling artifact), not a missing node. */
        compose.waitUntil(20000) {
            compose.onAllNodesWithText(CorpusImport.name, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        val named = compose.onAllNodesWithText(CorpusImport.name, substring = true).fetchSemanticsNodes().size
        val sized = compose.onAllNodesWithText(CorpusImport.sizeLine(), substring = true).fetchSemanticsNodes().size
        val btn = compose.onAllNodesWithTag("import_button").fetchSemanticsNodes().size
        val skip = compose.onAllNodesWithTag("import_skip").fetchSemanticsNodes().size
        println("IMPORT_NODES name=$named size=$sized button=$btn skip=$skip")
        assertTrue("file name node missing", named > 0)
        assertTrue("size line node missing", sized > 0)
        assertTrue("import button missing", btn > 0)
        assertTrue("skip button missing", skip > 0)
        println("IMPORT_ERRLOG " + ErrLog.snapshot().takeLast(12).joinToString(" || "))
        println("IMPORT_SCREEN name=${CorpusImport.name} size=${CorpusImport.sizeLine()} sha=${CorpusImport.EXPECTED_SHA.take(12)}")
    }
}
