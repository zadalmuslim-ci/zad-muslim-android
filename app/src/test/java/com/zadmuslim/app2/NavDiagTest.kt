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
import org.robolectric.annotation.Config

/**
 * شجرة التنقل: كانت بتطبع وبس، بقت بتقيس.
 *
 * اللي بيتأكد:
 *  · الرئيسية فيها `home_quran` مرة واحدة بالظبط، وفيها سكرولر واحد (`home_scroller`).
 *  · الشجرة المرسومة فيها تاجات فعلية (≥ ٥) — شاشة ما اترسمتش شجرتها بتطلع صفر.
 *  · الضغط على `home_library` بيسيب الرئيسية (`home_scroller` بيختفي) ويرسم شاشة المكتبة
 *    (تاجات بادئتها `oi_` من `OiLibScreen`، وعددها ≥ ٥).
 *  · وكاناري: تاج مش موجود في التطبيق لازم يطلع صفر عُقد — يعني البحث نفسه بيفرّق.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class NavDiagTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val missingTag = "zzz_tag_that_does_not_exist"

    private fun nodes(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    /** التاجات اللي في الشجرة المرسومة دلوقتي، من الطباعة نفسها. */
    private fun tagsOnScreen(): List<String> =
        Regex("TestTag\\s*=\\s*'([^']+)'").findAll(compose.onRoot().printToString(maxDepth = 14))
            .map { it.groupValues[1] }.toList()

    private fun awaitData() {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        assertTrue("Data.ready ما بقتش true", Data.ready.value)
    }

    @Test fun printLibraryTree() {
        awaitData()
        compose.waitUntil(UiWait.CAP_MS) { compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("home_library مش موجود في الرئيسية", 1, nodes("home_library"))
        compose.scrollToAndAssert(hasTestTag("home_library"), scrollCapFor(Registry.all().size))
        compose.onNodeWithTag("home_library").performClick()
        Thread.sleep(3000)
        println("LIB_DIAG tree_begin\n" + compose.onRoot().printToString(maxDepth = 10) + "\nLIB_DIAG tree_end")
        assertEquals("لسه على الرئيسية بعد الضغط على المكتبة", 0, nodes("home_scroller"))
        val tags = tagsOnScreen()
        assertTrue("شاشة المكتبة فيها ${tags.size} تاج بس — متوقع ≥ ٥", tags.size >= 5)
        assertTrue("شاشة المكتبة ما فيهاش تاجات oi_ (OiLibScreen): ${tags.distinct().take(20)}", tags.any { it.startsWith("oi_") })
        assertEquals("كاناري: تاج مش موجود اترصد في الشجرة", 0, nodes(missingTag))
    }

    @Test fun printHomeTree() {
        awaitData()
        compose.waitUntil(UiWait.CAP_MS) { compose.onAllNodesWithTag("home_quran").fetchSemanticsNodes().isNotEmpty() }
        val scrollables = compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes()
        println("NAV_DIAG scrollables=" + scrollables.size + " tags=" + scrollables.map { it.config.toString().take(80) })
        println("NAV_DIAG home_quran_nodes=" + nodes("home_quran"))
        println("NAV_DIAG tree_begin")
        println(compose.onRoot().printToString(maxDepth = 12))
        println("NAV_DIAG tree_end")
        assertEquals("home_quran لازم يبقى مرة واحدة", 1, nodes("home_quran"))
        assertEquals("سكرولر الرئيسية لازم يبقى واحد", 1, scrollables.size)
        val tags = tagsOnScreen()
        assertTrue("شجرة الرئيسية فيها ${tags.size} تاج بس — متوقع ≥ ٥", tags.size >= 5)
        assertTrue("home_quran مش في الشجرة المطبوعة", tags.contains("home_quran"))
        // مش وجود تاج: بنقيس إن الضغط بغيّر الشجرة فعلًا
        compose.onNodeWithTag("home_quran").performClick()
        Thread.sleep(2000)
        assertEquals("لسه على الرئيسية بعد الضغط على home_quran", 0, nodes("home_scroller"))
        val after = tagsOnScreen()
        assertTrue("الشجرة ما اتغيّرتش بعد الضغط: ${after.size} تاج قبل وبعد", after.toSet() != tags.toSet())
        assertTrue("الشاشة الجديدة فيها ${after.size} تاج بس", after.size >= 5)
        assertEquals("كاناري: تاج مش موجود اترصد في الشجرة", 0, nodes(missingTag))
    }
}
