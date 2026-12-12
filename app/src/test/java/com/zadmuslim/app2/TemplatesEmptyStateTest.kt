/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2026-12-13 (قرار main): **صفر شاشة تفتح بيضا** + **مفتاح القايمة مش عنوان**.
 *
 * القوالب ([ListTemplate] · [CategoryTemplate]) كانت بترسم `items(count)` بلا فرع فراغ، فبيانات
 * فاضية = شاشة فاضية بلا كلمة واحدة. و`items(key = { rows[i].title })` كان بيخلي أي عنوان مكرر
 * يوقع الشاشة عند الرسم. التست ده بيثبت الاتنين: القالبين بيرسموا رسالة على قائمة فاضية،
 * ومفيش مفتاح مربوط بعنوان في `Templates.kt`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class TemplatesEmptyStateTest {

    companion object {
        @org.junit.BeforeClass
        @JvmStatic
        fun noBackground() { Startup.auto = false }
    }

    @get:Rule val rule = createComposeRule()

    private fun render(what: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                    Box(Modifier.fillMaxSize()) { what() }
                }
            }
        }
        rule.waitForIdle()
    }

    /** قالب القايمة المسطّحة على صفر صفوف: لازم يقول «مفيش محتوى». */
    @Test fun listTemplateWithNoRowsShowsAMessage() {
        render { ListTemplate(emptyList()) }
        rule.onNodeWithText("مفيش محتوى", substring = true).assertExists()
    }

    /** قالب الأقسام على صفر أقسام: لازم يقول «مفيش أقسام». */
    @Test fun categoryTemplateWithNoCatsShowsAMessage() {
        render { CategoryTemplate(emptyList(), itemsOf = { emptyList() }) }
        rule.onNodeWithText("مفيش أقسام", substring = true).assertExists()
    }

    /** نفس القالب بعنوان مكرر: مفتاح الصف مش العنوان، فالرسم ما بيوقعش. */
    @Test fun repeatedTitlesDoNotBreakTheList() {
        val rows = listOf(Row("نفس العنوان"), Row("نفس العنوان"), Row("نفس العنوان"))
        render { ListTemplate(rows) }
        rule.onNodeWithText("نفس العنوان", substring = true).assertExists()
    }

    /** قسم بمتن فاضي ما يتعرضش في قايمة الأقسام (يتشال من العرض ويفضل في الملف). */
    @Test fun blankBodySectionsAreNotListed() {
        val blank = BookSection("الباب الأول", "   ")
        val titled = BookSection("", "")
        val real = BookSection("باب", "نص حقيقي")
        val notesOnly = BookSection("عنوان", "", notes = 3)
        val shown = Books.visibleSections(listOf(blank, titled, real, notesOnly))
        assertTrue("قسم بمتن حقيقي اتشال من العرض", shown.contains(real))
        assertTrue("قسم بحواشي محققة اتشال من العرض", shown.contains(notesOnly))
        assertFalse("قسم بمتن فاضي فضل في العرض", shown.contains(blank))
        assertFalse("قسم بعنوان ومتن فاضيين فضل في العرض", shown.contains(titled))
    }

    /** حارس المصدر: أي `key =` في `Templates.kt` مربوط بعنوان = عيب رجع. */
    @Test fun noTemplateKeysRowsByTitle() {
        val f = File("src/main/java/com/zadmuslim/app2/Templates.kt")
        assertTrue("Templates.kt مش موجود: " + f.absolutePath, f.isFile)
        val bad = f.readLines().filter { line ->
            val t = line.trim()
            !t.startsWith("//") && !t.startsWith("*") &&
                Regex("key\\s*=\\s*\\{[^}]*\\.title").containsMatchIn(line)
        }
        assertFalse("مفتاح قايمة مربوط بعنوان — عنوان مكرر بيوقع الشاشة: " + bad.joinToString(" | "),
            bad.isNotEmpty())
    }
}
