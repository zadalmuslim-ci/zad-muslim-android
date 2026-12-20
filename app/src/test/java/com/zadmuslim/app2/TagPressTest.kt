/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * ٢٠٢٦-١٢-١٢: **التاج اللي مش مضغوط مش تغطية.**
 *
 * `CategoryTemplate` بيعمل تاجات الصفوف تلقائيًا (`<tag>_cat_$i` · `<tag>_item_$i`) لما الـ`tag` مش فاضي،
 * و١٣ شاشة بقت بتبعت `tag` من ١٢/١٢. الملف ده بيثبت إن التاجات دي **بتتضغط فعلًا** وبترجّع:
 *
 *   ١) الشاشة تفتح من الرئيسية (`home_<id>`) ⇒ قايمة التصنيفات ظاهرة
 *   ٢) ضغط `<tag>_cat_0` ⇒ التصنيف بيفتح (`<tag>_back` ظهر)
 *   ٣) ضغط `<tag>_item_0` لو موجود ⇒ التفاصيل (`<tag>_back_item` ظهر) ثم رجوع
 *   ٤) ضغط `<tag>_back` ⇒ القايمة الأولى رجعت
 *
 * وكل فشل بيتقال **باسم الشاشة والتاج اللي اتّدوّر عليه**، مش «test failed». الشاشة اللي صفّها مش موجود
 * (زي `sirpop139` اللي بيعرض تحذير بدل القالب لما البيانات ناقصة) بتتسمّى بالاسم مش بتتخطى بصمت.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TagPressTest {

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    /** الشاشات اللي بتبعت `tag` للقالب — كل واحدة صفوفها بتتاج من نفس الـtag. */
    private val screens = listOf(
        "hisn", "wd117", "wiki118", "wikt120",
        "duaJami", "riyad", "seerah", "ulum", "healthy", "occasions",
        "dalil", "sirpop139", "tafsirList",
    )

    private fun exists(tag: String): Boolean =
        rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun openHome(id: String) {
        rule.scrollToAndAssert(hasTestTag("home_$id"), scrollCapFor(Registry.all().size))
        rule.onNodeWithTag("home_$id").performClick()
        rule.waitForIdle()
    }

    @Test fun everyCuratedRowOpensAndComesBack() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }
        CorpusImport.skipped = true
        try { rule.waitUntil(UiWait.CAP_MS) { Packs.ready } } catch (e: Throwable) { }

        val done = ArrayList<String>()
        val failed = ArrayList<String>()
        for (id in screens) {
            val cat = id + "_cats"
            try {
                openHome(id)
                val row = cat + "_cat_0"
                if (!exists(row)) {
                    failed.add(id + ": مفيش صف تصنيف — دوّرت على " + row)
                    continue
                }
                rule.onNodeWithTag(row).performClick()
                rule.waitForIdle()
                val back = cat + "_back"
                if (!exists(back)) {
                    failed.add(id + ": ضغط " + row + " ما فتحش تصنيف — " + back + " مش موجود")
                    continue
                }
                // الصف التاني نوع تاني: entry جوّه التصنيف. مش كل تصنيف فيه entries.
                val item = cat + "_item_0"
                if (exists(item)) {
                    rule.onNodeWithTag(item).performClick()
                    rule.waitForIdle()
                    val backItem = cat + "_back_item"
                    if (!exists(backItem)) {
                        failed.add(id + ": ضغط " + item + " ما فتحش تفاصيل — " + backItem + " مش موجود")
                        continue
                    }
                    rule.onNodeWithTag(backItem).performClick()
                    rule.waitForIdle()
                }
                rule.onNodeWithTag(back).performClick()
                rule.waitForIdle()
                if (!exists(row)) {
                    failed.add(id + ": " + back + " ما رجّعش القايمة الأولى (" + row + " غايب)")
                    continue
                }
                done.add(id)
            } catch (e: Throwable) {
                failed.add(id + ": " + (e.message ?: e.javaClass.simpleName).take(120))
            }
        }
        println("TAG_PRESS ok=" + done.size + "/" + screens.size + " done=" + done + " failed=" + failed)
        assertTrue(
            "TAG_PRESS فشل " + failed.size + " من " + screens.size + ": " + failed,
            failed.isEmpty(),
        )
    }
}
