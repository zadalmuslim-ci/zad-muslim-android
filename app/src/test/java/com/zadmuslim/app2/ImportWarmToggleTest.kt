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
 *  Question: is the AppNotIdle caused by CorpusImportScreen itself, or by any second test in the JVM?
 *  Test a runs the normal home (CorpusImport.needed = false) and is the control: the classes that pass with
 *  several tests in one JVM (SecurityTest, DedicationTest, ReferencesScreenTest, FiqhTopicsTest, CalendarsTest)
 *  all render the normal app. Test b puts CorpusImportScreen in the tree in second position.
 *  b hangs => the import screen is the trigger; b passes => the trigger is something else in the import tests. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ImportWarmToggleTest {
    private val mode = object : ExternalResource() {
        override fun before() { Startup.auto = false; CorpusImport.needed = false; CorpusImport.skipped = false }
        override fun after() { CorpusImport.needed = false; CorpusImport.skipped = false }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: TestRule = RuleChain.outerRule(mode).around(compose)

    private fun awaitData() {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        assertTrue("Data.ready never became true", Data.ready.value)
    }

    @Test fun a_homeWithoutTheImportScreen() {
        awaitData()
        compose.waitUntil(20000) { compose.onAllNodesWithTag("home_quran").fetchSemanticsNodes().isNotEmpty() }
        println("TOGGLE_A home=1 needed=${CorpusImport.needed}")
    }

    @Test fun b_importScreenInSecondPosition() {
        CorpusImport.needed = true
        awaitData()
        compose.waitUntil(20000) { compose.onAllNodesWithTag("import_button").fetchSemanticsNodes().isNotEmpty() }
        println("TOGGLE_B import_button=1 needed=${CorpusImport.needed}")
    }
}
