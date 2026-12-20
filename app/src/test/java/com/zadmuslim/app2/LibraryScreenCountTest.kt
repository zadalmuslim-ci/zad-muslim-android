/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Counts the books the library screen itself prints (JVM/Robolectric, not a device).
 *  The screen is rendered directly with the shipped asset, so the numbers come from the same composable the app shows. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class LibraryScreenCountTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val compose = createComposeRule()

    private fun texts(tag: String): List<String> {
        val out = ArrayList<String>()
        fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.forEach { out.add(it.text) }
            for (c in n.children) walk(c)
        }
        for (n in compose.onAllNodesWithTag(tag).fetchSemanticsNodes()) walk(n)
        return out
    }

    @Test fun libraryScreenPrintsItsBookCount() {
        val asset = java.io.File("src/main/assets/oi_books.json")
        assertTrue("asset file missing: " + asset.absolutePath, asset.isFile)
        val lib = Oi.load(asset.readText(Charsets.UTF_8))
        assertTrue("oi_books.json asset did not parse", lib != null)
        println("LIBRARY_ASSET_BOOKS=${lib!!.books.size} ALIASES=${lib.aliases.size} CATS=${lib.catOrder.size}")
        compose.setContent { OiLibScreen(lib, "", "oi") }
        compose.waitForIdle()
        var sum = 0
        var cats = 0
        for (i in 0 until 40) {
            try { compose.onNode(hasScrollAction()).performScrollToIndex(i) } catch (e: Exception) { }
            compose.waitForIdle()
            if (compose.onAllNodesWithTag("oi_cat_$i").fetchSemanticsNodes().isEmpty()) break
            cats++
            val t = texts("oi_cat_$i")
            val c = t.mapNotNull { it.trim().toIntOrNull() }.firstOrNull() ?: -1
            val title = t.firstOrNull { it.trim().isNotEmpty() && it.trim().toIntOrNull() == null } ?: ""
            println("LIBRARY_ROW cat$i title=[$title] count=$c")
            org.junit.Assert.assertTrue("category $i has no visible title", title.isNotBlank())
            if (c > 0) sum += c
        }
        var legacy = 0
        // 2026-12-12: كان catch فاضي — فشل التمرير كان بيخلّي legacy=0 وهو رقم بيُطبع ومش بيتأكد.
        try { compose.onNode(hasScrollAction()).performScrollToIndex(cats) }
        catch (e: Exception) { org.junit.Assert.fail("scroll to the legacy rows failed: " + e.message) }
        compose.waitForIdle()
        for (i in 0 until 200) {
            if (compose.onAllNodesWithTag("oi_legacy_$i").fetchSemanticsNodes().isEmpty()) break
            legacy++
        }
        println("LIBRARY_SCREEN n=$cats of ${lib.catOrder.size} categories | sum_of_category_counts=$sum | legacy_rows=$legacy | total=${sum + legacy}")
        org.junit.Assert.assertEquals("every category row must be read", lib.catOrder.size, cats)
        // القاعدة اللي كانت ناقصة: لو الكتاب أكتر من مجموع عدّادات الأقسام، يبقى فيه صفوف بلا قسم ولازم تكون اترسمت.
        if (lib.books.size > sum) {
            org.junit.Assert.assertTrue("legacy rows exist (" + (lib.books.size - sum) + ") but none rendered", legacy > 0)
        }
        assertTrue("no category rows rendered", cats > 0)
    }
}
