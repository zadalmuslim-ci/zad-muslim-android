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
 *  Its own class on purpose: the build runs one JVM per class (forkEvery = 1) because Compose/AppNotIdle state leaks
 *  between tests that share a JVM - sharing this class with the node test made the second test hang after the first
 *  one finished (AppNotIdle 2,445,175 attempts / 60 s). Alone, both tests pass. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class ImportSkipTest {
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

    private fun awaitPacks() {
        val t0 = System.currentTimeMillis()
        while (!Packs.ready && System.currentTimeMillis() - t0 < 60000) Thread.sleep(50)
        println("IMPORT_PACKS ready=${Packs.ready} mode=${Packs.mode} error=${Packs.error}")
    }
    private fun awaitData() {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        assertTrue("Data.ready never became true", Data.ready.value)
    }

    /** Skipping the import must land on the home screen, not on a dead end. */
    @Test fun skippingTheImportLandsOnHome() {
        awaitData(); awaitPacks()
        compose.waitUntil(UiWait.CAP_MS) { compose.onAllNodesWithTag("import_skip").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("import_skip").performClick()
        // 2026-12-14 (عائلة ب): الانتظار كان `waitUntil { home_quran موجود }` بلا سكرول. الرئيسية
        // `LazyColumn`، فالبلاطة اللي تحت الشاشة **مش مركّبة** — والتست كان بيستنى ٦٠ ثانية على
        // عنصر مش مركّب أصلًا، مش على شاشة مش موجودة. القياس بقى بالسكرول (نفس الـhelper المعتمد)
        // وبعده الفشل بيقول السبب الحقيقي في سطر بدل مهلة.
        compose.waitForIdle()
        println("IMPORT_SKIP_STATE skipped=" + CorpusImport.skipped + " needed=" + CorpusImport.needed +
            " dataReady=" + Data.ready.value)
        compose.scrollToAndAssert(hasTestTag("home_quran"), scrollCapFor(Registry.all().size))
        assertTrue(compose.onAllNodesWithTag("home_quran").fetchSemanticsNodes().isNotEmpty())
        println("IMPORT_SKIP skipped=${CorpusImport.skipped} needed=${CorpusImport.needed}")
    }
}
