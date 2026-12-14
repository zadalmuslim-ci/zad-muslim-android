/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * تعداد وضغط لكل شاشة على حدة، بنفس نمط شاشة الإعدادات: كام عنصر بيتضغط فعلًا في الشجرة المرسومة،
 * وكام واحد منهم اتغطّى بضغطة اتأكد إنها غيّرت حالة.
 *
 * **المخرجات لكل شاشة** (وكل سطر بيتطبع في `finally`، والعدّاد بيطلع صفر مش بيختفي):
 *   `<NAME>_CLICKABLE total=N tagged=T untagged=U`
 *   `<NAME>_COVERED covered=M`
 *   `<NAME>_DEAD count=…` · `<NAME>_UNREACHABLE count=…` · `<NAME>_ERROR …`
 *
 * **بصمة الحالة مش الشجرة بس:** أي ضغطة بتنقّل بتحطّ `Nav.target` والـhost هو اللي بينقّل، فمن غير
 * `Nav.target` في البصمة كل صف بينقّل كان هيتحسب ميت وهو شغال.
 *
 * **البيانات من الأصول المشحونة** زي `LibraryScreenCountTest`، مش من `/tmp` ولا من نسخة تانية.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class ScreenPressCensusTest {

    companion object {
        @org.junit.BeforeClass
        @JvmStatic
        fun noBackground() { Startup.auto = false }
    }

    @get:Rule val rule = createComposeRule()

    /** الشجرة بلا `Bounds`: التمرير بيغيّر المواضع، ومش تغيير حالة. */
    private fun tree(): String =
        runCatching { rule.onRoot().printToString(maxDepth = 40) }.getOrDefault("")
            .replace(Regex("Bounds: [^,]*, [^\\]]*"), "Bounds: -")

    private fun signature(): String = tree() + "\u0000" + Nav.target + "\u0000" + ZadIdentity.current.id

    /** كل عنصر قابل للضغط، بالتاج بتاعه لو له تاج. اللي بلا تاج بيتعدّ ومابيتضغطش. */
    private fun collect(scroll: Boolean): Pair<List<String>, Int> {
        val tags = LinkedHashSet<String>()
        var untagged = 0
        fun scan() {
            untagged = 0
            for (n in rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
                val t = n.config.getOrNull(SemanticsProperties.TestTag)
                if (t.isNullOrBlank()) untagged++ else tags.add(t)
            }
        }
        if (!scroll) { scan(); return tags.toList() to untagged }
        var idle = 0
        for (i in 0 until 200) {
            val moved = runCatching { rule.onNode(hasScrollAction()).performScrollToIndex(i) }.isSuccess
            rule.waitForIdle()
            val before = tags.size
            scan()
            idle = if (tags.size == before) idle + 1 else 0
            if (!moved || idle >= 12) break
        }
        return tags.toList() to untagged
    }

    /** بيضغط كل تاج ويقيس. كل السطور بتتطبع في `finally` مهما حصل. */
    private fun pressAll(name: String, scroll: Boolean, assertSomething: Boolean) {
        var total = 0
        var untagged = 0
        var covered = 0
        val dead = mutableListOf<String>()
        val unreachable = mutableListOf<String>()
        var error = ""
        try {
            val (tags, untaggedCount) = collect(scroll)
            untagged = untaggedCount
            total = tags.size + untagged
            println(name + "_CLICKABLE total=" + total + " tagged=" + tags.size + " untagged=" + untagged)
            for (tag in tags) {
                Nav.target = null
                rule.waitForIdle()
                val before = signature()
                val clicked = runCatching {
                    rule.onNodeWithTag(tag).performClick()
                    rule.waitForIdle()
                }.isSuccess
                if (!clicked) { unreachable += tag; continue }
                if (signature() != before) covered++ else dead += tag
            }
        } catch (t: Throwable) {
            error = t.javaClass.simpleName + ": " + (t.message ?: "")
        } finally {
            println(name + "_CLICKABLE total=" + total + " tagged=" + (total - untagged) + " untagged=" + untagged)
            println(name + "_COVERED covered=" + covered)
            println(name + "_DEAD count=" + dead.size + " " + dead.joinToString(" · "))
            println(name + "_UNREACHABLE count=" + unreachable.size + " " + unreachable.joinToString(" · "))
            if (error.isNotEmpty()) println(name + "_ERROR " + error)
        }
        assertTrue(name + ": القياس وقع في النص: " + error, error.isEmpty())
        if (assertSomething) assertTrue(name + ": ولا عنصر اتغطّى", covered > 0)
    }

    // ------------------------------------------------------------------ الأذكار

    @Test fun azkarScreenCensus() {
        val asset = File("src/main/assets/adhkar_hisn61.json")
        assertTrue("ملف الأذكار مش موجود: " + asset.absolutePath, asset.isFile)
        val items = AdhkarData.parse(asset.readText(Charsets.UTF_8))
        println("AZKAR_ITEMS " + items.size)
        assertTrue("ملف الأذكار اتفكّر فاضي", items.isNotEmpty())
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                    Box(Modifier.fillMaxSize()) {
                        AdhkarScreen(isSystemInDarkTheme(), rememberSkinCFonts(), "الأذكار", items)
                    }
                }
            }
        }
        rule.waitForIdle()
        pressAll("AZKAR", scroll = true, assertSomething = true)
    }

    // ------------------------------------------------------------------ الرئيسية

    /**
     * الرئيسية (الشكل المزخرف). بتتركّب من غير بارامترات، وجذرها `home_ornate`.
     * الكروت بتوصل بـ`Nav.go`، فالبصمة اللي فيها `Nav.target` هي اللي بتحكم إن الضغطة وصلت.
     */
    @Test fun homeScreenCensus() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                    Box(Modifier.fillMaxSize()) { HomeOrnateScreen() }
                }
            }
        }
        rule.waitForIdle()
        pressAll("HOME", scroll = true, assertSomething = true)
    }

    // ------------------------------------------------------------------ الورد

    /**
     * «ورد القراءة». الشاشة بتبني صفوفها من `Store.resume`، وفاضي في الـJVM يعني صفر صفوف
     * وصفر زراير. فبنزرع ٣ مواضع **قبل** التركيب، ونشيلها بعد القياس: القياس على شاشة فيها محتوى،
     * مش على شاشة فاضية رقمها صفر.
     * الصفوف بتوصل بـ`Nav.go("mushaf", page)`، والبصمة فيها `Nav.target` هي اللي بتحكم.
     */
    @Test fun wirdScreenCensus() {
        Store.resume.clear()
        Store.resume[1] = 1
        Store.resume[2] = 255
        Store.resume[18] = 10
        println("WIRD_SEEDED " + Store.resume.size)
        try {
            rule.setContent {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                        Box(Modifier.fillMaxSize()) { WirdScreen() }
                    }
                }
            }
            rule.waitForIdle()
            pressAll("WIRD", scroll = true, assertSomething = true)
        } finally {
            Store.resume.clear()
        }
    }

    // ------------------------------------------------------------------ المكتبة

    @Test fun libraryScreenCensus() {
        val asset = File("src/main/assets/oi_books.json")
        assertTrue("ملف المكتبة مش موجود: " + asset.absolutePath, asset.isFile)
        val lib = Oi.load(asset.readText(Charsets.UTF_8))
        assertTrue("oi_books.json اتفكّر فاضي", lib != null)
        println("LIBRARY_BOOKS " + lib!!.books.size)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                    Box(Modifier.fillMaxSize()) { OiLibScreen(lib, "", "oi") }
                }
            }
        }
        rule.waitForIdle()
        pressAll("LIBRARY", scroll = true, assertSomething = true)
    }
}
