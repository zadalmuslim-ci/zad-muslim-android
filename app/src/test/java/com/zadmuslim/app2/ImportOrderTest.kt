/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.*
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runners.MethodSorters
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** DIAGNOSTIC class, not a feature test.
 *
 *  Question it answers: when two tests share one JVM, is the AppNotIdle a property of the *test* or of the
 *  *position* (a second activity created in a process where the packs are already open)?
 *  Same two tests as ImportScreenTest / ImportSkipTest, but forced into a fixed order: the import screen first,
 *  the skip test second. If the second one hangs here too, the failure follows the position (app state carried
 *  between tests), not the test body. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ImportOrderTest {
    private val inject = object : ExternalResource() {
        override fun before() { Startup.auto = false; CorpusImport.needed = true; CorpusImport.skipped = false }
        override fun after() { CorpusImport.needed = false; CorpusImport.skipped = false }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: TestRule = RuleChain.outerRule(inject).around(compose)

    private fun awaitData() {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        assertTrue("Data.ready never became true", Data.ready.value)
    }
    private fun awaitPacks() {
        val t0 = System.currentTimeMillis()
        while (!Packs.ready && System.currentTimeMillis() - t0 < 60000) Thread.sleep(50)
        println("ORDER_PACKS ready=${Packs.ready} mode=${Packs.mode}")
    }

    @Test fun a_importScreenWithPacksOpen() {
        awaitData(); awaitPacks()
        compose.waitUntil(20000) { compose.onAllNodesWithTag("import_button").fetchSemanticsNodes().isNotEmpty() }
        println("ORDER_A nodes=" + compose.onAllNodesWithTag("import_button").fetchSemanticsNodes().size)
    }

    @Test fun b_skipAfterTheImportScreenInTheSameJvm() {
        awaitData()
        compose.waitUntil(20000) { compose.onAllNodesWithTag("import_skip").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("import_skip").performClick()
        compose.waitUntil(20000) { compose.onAllNodesWithTag("home_quran").fetchSemanticsNodes().isNotEmpty() }
        println("ORDER_B reached home skipped=${CorpusImport.skipped}")
    }
}
