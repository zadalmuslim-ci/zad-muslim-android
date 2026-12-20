/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-11 (طلب المالك): الفلتر اللي شال الـ٢٣٠ شاشة المكسورة بيقرا `screens_snap.json` **وقت بناء
 * القائمة** (`Snaps.raw` في `MainActivity.kt:183`، القائمة في `:323`). لو أي حد نقل تحميل الـsnap بعد
 * بناء القائمة، الـ٨٣ المولّدة هيختفوا كلهم **بصمت** والقائمة تفضل ٩٥ يدوي بلا أي خطأ.
 *
 * فالتست مش بيقيس «القائمة فيها رقم»: بيفتح شاشة مولّدة فعلًا ويتأكد إنها مسجّلة وبترسم نص، وبيعدّ
 * الشاشات اللي هترسم `SnapReader.FALLBACK` — ولازم تبقى صفر.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class GenScreensRegisteredTest {

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    /** الشاشات المولّدة المسجّلة فعلًا في القائمة اللي التطبيق بناها عند الإقلاع. */
    private fun registeredGenerated(): List<ScreenDef> {
        val genIds = GEN_ENTRIES.map { it.id }.toSet()
        return Registry.all().filter { it.id in genIds }
    }

    @Test
    fun generatedScreensAreRegisteredAfterTheSnapLoads() {
        val gens = registeredGenerated()
        // لو تحميل الـsnap اتنقل بعد بناء القائمة، الرقم ده بيبقى صفر — وده اللي بنمنعه.
        assertTrue("مفيش ولا شاشة مولّدة مسجّلة — تحميل الـsnap سبق بناء القائمة؟", gens.isNotEmpty())
        assertEquals("مفيش شاشة مولّدة مكرّرة", gens.size, gens.map { it.id }.toSet().size)
        // مسجّلة في القائمة العامة بنفس المعرّف، مش في قايمة تانية.
        val all = Registry.all().map { it.id }.toSet()
        assertTrue("الشاشة المولّدة مش في القائمة العامة", all.containsAll(gens.map { it.id }))
    }

    @Test
    fun noRegisteredScreenDrawsTheFallbackLine() {
        // 2026-12-14: المعرّف اللي له **جسم حقيقي** في genDefs (`GEN_REAL_BODY`) مش بيرسم ContentScreen
        // أصلًا — بيرسم شاشته هو (MyGroupScreen · HifzDueToday · FutuhatScreen)، فسؤاله «إيه سطور اللقطة
        // بتاعته» سؤال غلط وبيتحسب FALLBACK على شاشة مش بترسمه. الشرط الأصلي باقي زي ما هو على كل شاشة
        // لقطة، وبيتضاف عليه شرط موجب: الجسم الحقيقي لازم يبقى مسجّل فعلًا في القائمة.
        assertTrue("مفيش ولا شاشة بجسم حقيقي مسجّلة", Registry.all().any { it.id in GEN_REAL_BODY })
        val drawn = Registry.all()
            .filter { it.id !in GEN_REAL_BODY }
            .filter { SnapReader.lines(it.id) == listOf(SnapReader.FALLBACK) }
        assertEquals(
            "شاشات مسجّلة وهترسم «تعذّر تحميل محتوى هذه الشاشة»: " + drawn.joinToString(",") { it.id },
            0, drawn.size,
        )
        assertFalse("FALLBACK نفسه لازم يفضل معرّف", SnapReader.FALLBACK.isBlank())
    }

    @Test
    fun aGeneratedScreenOpensAndShowsTextFromItsSnap() {
        val gen = registeredGenerated().firstOrNull { SnapReader.hasText(it.id) }
        assertTrue("مفيش شاشة مولّدة بنص في snap", gen != null)
        val id = gen!!.id
        // النص اللي الشاشة المفروض ترسمه، مقروء من نفس المصدر اللي الشاشة بتقرا منه.
        val line = SnapReader.lines(id).first { it.isNotBlank() }

        rule.scrollToAndAssert(hasTestTag("home_$id"), scrollCapFor(Registry.all().size))
        rule.onNodeWithTag("home_$id").performClick()
        rule.waitForIdle()

        // الشاشة اتفتحت فعلًا: جذر المحتوى موجود، ومفيش إشعار «لا يوجد نص متاح».
        rule.onNodeWithTag("cs_root").assertExists()
        rule.onNodeWithText(line, substring = true).assertExists()
        rule.onAllNodesWithTag("cs_pending").assertCountEquals(0)
        // ومش بترسم رسالة الفشل.
        assertTrue("الشاشة $id رسمت FALLBACK", !SnapReader.lines(id).contains(SnapReader.FALLBACK))
    }
}
