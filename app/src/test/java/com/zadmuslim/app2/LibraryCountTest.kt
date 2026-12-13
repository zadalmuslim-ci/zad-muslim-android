/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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

/** Counts the books the library screen prints, by opening the library from the home screen and scrolling every
 *  category row (JVM/Robolectric, not a device).
 *
 *  Root cause of the earlier "oi_books.json asset did not parse": this test rendered the screen without the app's
 *  asset loader, so `Assets.oi` was "" and Oi.load("") returned null. The asset is now loaded here through the
 *  Robolectric application context, the same bytes the APK carries.
 *
 *  A screen count only passes when every category row was read: the assertion is n = rendered of total. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class LibraryCountTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun texts(tag: String): List<String> {
        val out = ArrayList<String>()
        fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.forEach { out.add(it.text) }
            for (c in n.children) walk(c)
        }
        for (n in compose.onAllNodesWithTag(tag).fetchSemanticsNodes()) walk(n)
        return out
    }

    @Test fun libraryScreenShowsItsBookCount() {

        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        assertTrue("Data.ready never became true", Data.ready.value)
        /* Set after the app's own loader ran: loadAll() overwrites Assets.oi, so setting it earlier is lost. */
        val ctx = RuntimeEnvironment.getApplication()
        Assets.oi = AssetIo.open(ctx, "oi_books.json").use { String(it.readBytes(), Charsets.UTF_8) }
        val lib = Oi.load(Assets.oi)
        assertTrue("oi_books.json did not parse", lib != null)
        val total = lib!!.books.size
        println("LIBRARY_ASSET books=$total aliases=${lib.aliases.size} cats=${lib.catOrder.size}")

        // The home list is a LazyColumn: an item below the fold is not composed at all, so waiting for its tag can
        // never succeed. Wait for the scrollable, then scroll the item into view before clicking it.
        compose.waitUntil(UiWait.CAP_MS) { compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.scrollToAndAssert(hasTestTag("home_library"), scrollCapFor(Registry.all().size))
        compose.onNodeWithTag("home_library").performClick()
        compose.waitUntil(UiWait.CAP_MS) {
            compose.onAllNodesWithTag("oi_cat_0").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithTag("oi_bad").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue("the library screen could not read its index (oi_bad)",
            compose.onAllNodesWithTag("oi_bad").fetchSemanticsNodes().isEmpty())

        var sum = 0
        var read = 0
        for (i in 0 until lib.catOrder.size) {
            compose.onNode(hasScrollAction()).performScrollToIndex(i)
            compose.waitForIdle()
            val t = texts("oi_cat_$i")
            val c = t.mapNotNull { it.trim().toIntOrNull() }.firstOrNull() ?: -1
            println("LIBRARY_ROW cat$i title=${t.firstOrNull()} count=$c")
            if (c >= 0) { read++; sum += c }
        }
        compose.onNode(hasScrollAction()).performScrollToIndex(lib.catOrder.size)
        compose.waitForIdle()
        var legacy = 0
        for (i in 0 until 200) {
            if (compose.onAllNodesWithTag("oi_legacy_$i").fetchSemanticsNodes().isEmpty()) break
            legacy++
        }
        val screen = sum + legacy
        println("LIBRARY_SCREEN n=$read of ${lib.catOrder.size} categories | sum_of_counts=$sum | legacy_rows=$legacy | total=$screen | asset_books=$total")
        assertEquals("every category row must be read", lib.catOrder.size, read)
        assertEquals("the screen must print the same number the asset holds", total, screen)
    }
}
