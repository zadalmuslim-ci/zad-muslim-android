/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

/**
 * التبديل الدافئ: كان بيطبع وبس، بقى بيقيس.
 *
 *  · (أ) الضابط: `CorpusImport.needed = false` ⇒ الرئيسية مرسومة (`home_quran` = ١)
 *    وشاشة الاستيراد مش في الشجرة (`import_button` = ٠).
 *  · (ب) الشاشة في المركز التاني: `needed = true` ⇒ شاشة الاستيراد هي المرسومة (`import_button` = ١)
 *    والرئيسية مش في الشجرة (`home_quran` = ٠) — لأن MainActivity.kt:248 بيفصل بينهم.
 *  · وكاناري: العدّاد بيرجّع صفر لتاج مش موجود، فالفرق بين (أ) و(ب) مش صدفة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ImportWarmToggleTest {
    private val mode = object : ExternalResource() {
        override fun before() { Startup.auto = false; CorpusImport.needed = false; CorpusImport.skipped = false }
        override fun after() { CorpusImport.needed = false; CorpusImport.skipped = false }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: TestRule = RuleChain.outerRule(mode).around(compose)

    private fun nodes(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun awaitData() {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        assertTrue("Data.ready ما بقتش true", Data.ready.value)
    }

    @Test fun a_homeWithoutTheImportScreen() {
        awaitData()
        compose.waitUntil(UiWait.CAP_MS) { compose.onAllNodesWithTag("home_quran").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("الرئيسية مش مرسومة مع needed=false", 1, nodes("home_quran"))
        assertEquals("شاشة الاستيراد ظهرت مع needed=false", 0, nodes("import_button"))
        assertFalse("العلم needed اتفعّل من غير سبب", CorpusImport.needed)
        assertEquals("كاناري: تاج مش موجود اترصد", 0, nodes("zzz_tag_that_does_not_exist"))
    }

    @Test fun b_importScreenInSecondPosition() {
        CorpusImport.needed = true
        awaitData()
        compose.waitUntil(UiWait.CAP_MS) { compose.onAllNodesWithTag("import_button").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("شاشة الاستيراد مش مرسومة مع needed=true", 1, nodes("import_button"))
        assertEquals("الرئيسية لسه مرسومة مع شاشة الاستيراد", 0, nodes("home_quran"))
        assertTrue("العلم needed مش متفعل", CorpusImport.needed)
        assertFalse("العلم skipped اتفعّل من غير ضغط", CorpusImport.skipped)
    }
}
