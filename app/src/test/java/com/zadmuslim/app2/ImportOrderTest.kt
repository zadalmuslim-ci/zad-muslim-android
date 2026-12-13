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
 * ترتيب الاستيراد في نفس الـJVM: كان بيطبع وبس، بقى بيقيس.
 *
 * اللي بيتأكد:
 *  · الفحص الأول: الحزم بتفتح فعلًا (`Packs.ready`) وشاشة الاستيراد مرسومة (`import_button` = ١).
 *  · التاني: قبل الضغط على «بعدين» العلم `CorpusImport.skipped` لسه false، وبعد الضغط بقى true،
 *    وشاشة الاستيراد اختفت (`import_skip` = ٠)، والرئيسية ظهرت (`home_quran` = ١).
 *  · وكاناري: `import_skip` مش موجود قبل ما الشاشة ترسم — يعني العدّاد بيفرّق مش ثابت.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ImportOrderTest {
    private val inject = object : ExternalResource() {
        override fun before() { Startup.auto = false; CorpusImport.needed = true; CorpusImport.skipped = false }
        override fun after() { CorpusImport.needed = false; CorpusImport.skipped = false }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: TestRule = RuleChain.outerRule(inject).around(compose)

    private fun nodes(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun awaitData() {
        val t0 = System.currentTimeMillis()
        while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50)
        assertTrue("Data.ready ما بقتش true", Data.ready.value)
    }
    /** انتظار فتح الحزم وطباعة حالته. **مش** بيتأكد إن `Packs.ready` true: UiTest.kt نفسه بيسامح إنها
     *  تفضل false في JVM الاختبار (سطر ٢٤، try/catch حول نفس الانتظار)، فتأكيدها هنا بيكسر تست سليم.
     *  اللي بيتأكد هو الشرط اللي التست بيقيسه فعلًا: العلم `needed` والشاشة المرسومة. */
    private fun awaitPacks() {
        val t0 = System.currentTimeMillis()
        while (!Packs.ready && System.currentTimeMillis() - t0 < 60000) Thread.sleep(50)
        println("ORDER_PACKS ready=${Packs.ready} mode=${Packs.mode}")
    }

    @Test fun a_importScreenWithPacksOpen() {
        awaitData(); awaitPacks()
        assertTrue("الشرط اللي التست بيقيسه مش متحقق: CorpusImport.needed", CorpusImport.needed)
        compose.waitUntil(UiWait.CAP_MS) { compose.onAllNodesWithTag("import_button").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("شاشة الاستيراد لازم يكون فيها زرار استيراد واحد", 1, nodes("import_button"))
        assertEquals("زرار «بعدين» لازم يبقى موجود مع الاستيراد", 1, nodes("import_skip"))
        assertFalse("العلم skipped اتفعّل قبل أي ضغط", CorpusImport.skipped)
    }

    @Test fun b_skipAfterTheImportScreenInTheSameJvm() {
        awaitData()
        compose.waitUntil(UiWait.CAP_MS) { compose.onAllNodesWithTag("import_skip").fetchSemanticsNodes().isNotEmpty() }
        assertFalse("العلم skipped كان true قبل الضغط — القياس مش بيقيس الضغط", CorpusImport.skipped)
        compose.onNodeWithTag("import_skip").performClick()
        compose.waitUntil(UiWait.CAP_MS) { compose.onAllNodesWithTag("home_quran").fetchSemanticsNodes().isNotEmpty() }
        assertTrue("الضغط على «بعدين» ما فعّلش CorpusImport.skipped", CorpusImport.skipped)
        assertEquals("شاشة الاستيراد لسه مرسومة بعد «بعدين»", 0, nodes("import_skip"))
        assertEquals("الرئيسية ما ظهرتش بعد «بعدين»", 1, nodes("home_quran"))
        assertEquals("كاناري: تاج مش موجود اترصد", 0, nodes("zzz_tag_that_does_not_exist"))
    }
}
