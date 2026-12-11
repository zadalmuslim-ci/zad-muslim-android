/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Diagnostic only: prints the home screen's semantics tree so the failing scroll can be traced to a real node.
 *  Nothing here is an assertion; it exists to answer "what is actually composed". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class NavDiagTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun printLibraryTree() {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        compose.waitUntil(30000) { compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasScrollAction()).performScrollToNode(hasTestTag("home_library"))
        compose.onNodeWithTag("home_library").performClick()
        Thread.sleep(3000)
        println("LIB_DIAG tree_begin\n" + compose.onRoot().printToString(maxDepth = 10) + "\nLIB_DIAG tree_end")
    }

    @Test fun printHomeTree() {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        compose.waitUntil(20000) { compose.onAllNodesWithTag("home_quran").fetchSemanticsNodes().isNotEmpty() }
        val scrollables = compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes()
        println("NAV_DIAG scrollables=" + scrollables.size + " tags=" + scrollables.map { it.config.toString().take(80) })
        println("NAV_DIAG home_quran_nodes=" + compose.onAllNodesWithTag("home_quran").fetchSemanticsNodes().size)
        println("NAV_DIAG tree_begin")
        println(compose.onRoot().printToString(maxDepth = 12))
        println("NAV_DIAG tree_end")
    }
}
