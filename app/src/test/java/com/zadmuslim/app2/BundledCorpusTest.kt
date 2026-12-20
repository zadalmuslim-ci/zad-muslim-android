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
 *  The shipped state: the corpus is bundled, so the app goes straight to the home screen and never asks for a file.
 *  The state is injected (needed=false) instead of relying on asset loading, which Robolectric does differently
 *  from a device; the bundled-corpus proof itself stays a device check. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class BundledCorpusTest {
    private val inject = object : ExternalResource() {
        override fun before() { Startup.auto = false; CorpusImport.needed = false; CorpusImport.skipped = false }
        override fun after() { CorpusImport.needed = false; CorpusImport.skipped = false }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: TestRule = RuleChain.outerRule(inject).around(compose)

    @Test fun bundledCorpusOpensWithoutTheImportScreen() {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        assertTrue("Data.ready never became true", Data.ready.value)
        // The content is "there" when it can be reached by scrolling: the home list is a LazyColumn and composes only
        // what is on screen, so the reachability proof is a scroll to the tag, the same way the other tests do it.
        compose.waitUntil(UiWait.CAP_MS) { compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.scrollToAndAssert(hasTestTag("home_quran"), scrollCapFor(Registry.all().size))
        compose.onNodeWithTag("home_quran").assertExists()
        val asked = compose.onAllNodesWithTag("import_skip").fetchSemanticsNodes().isNotEmpty()
        println("BUNDLED home=true importScreenShown=$asked needed=${CorpusImport.needed} packsReady=${Packs.ready} corpusReady=${Packs.corpusReady}")
        assertTrue("the import screen must not appear when the corpus is bundled", !asked)
    }
}
