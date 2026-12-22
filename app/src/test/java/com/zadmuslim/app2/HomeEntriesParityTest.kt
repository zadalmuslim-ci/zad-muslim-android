/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * حارس «تناغم المداخل» — لكل سمة من الـ٣٧.
 *
 * المشكلة اللي الحارس ده بيمنعها: التصميم الزخرفي كان بيترسم **بدل** شجرة الرئيسية ومن غير `defs`،
 * فالسمة اللي بتستخدمه («مصحف الليل») كانت بتفقد كل بلاطات الشاشات وكل المداخل الثابتة. المستخدم
 * على السمة دي مكانش قادر يوصل لأي شاشة من الرئيسية — فقد تنقّل كامل، وكل البوابات كانت خضرا.
 *
 * القياس من **الشجرة المبنية** مش من ملف التخطيط: الرئيسية بتعلن عدد مداخلها على عقدة الجذر
 * كخاصية semantics ([HomeEntryCount])، والتست بيبدّل السمة على نشاط حقيقي ويقرا الرقم اللي
 * الشجرة رسمته فعلاً. سمة بتنقص مدخل = أحمر بالاسم.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeEntriesParityTest {

    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @org.junit.Before fun dataReady() {
        rule.waitUntil(UiWait.CAP_MS) { Data.ready.value || Data.loadFailed.value }   // G210: سقف واحد
        CorpusImport.skipped = true
    }

    /** عدد المداخل اللي الشجرة الحالية بترسمها — من العقدة نفسها، مش من الحساب. */
    private fun entriesOnScreen(): Int {
        val nodes = rule.onAllNodes(
            SemanticsMatcher("عقدة عدّ المداخل") { it.config.getOrNull(HomeEntryCount) != null }
        ).fetchSemanticsNodes()
        assertEquals("عُقد عدّ المداخل على الرئيسية", 1, nodes.size)
        return nodes[0].config[HomeEntryCount]
    }

    /**
     * 2026-12-22 (أمر main): الدليل لازم يكون **الشجرة المرسومة**، مش الرقم المعلن.
     * `HomeEntries.count(defs)` = `defs.size + 3` — رقم بيتحسب من `defs` ويتعلن على العقدة،
     * يعني رئيسية بترسم صفر بلاطة تفضل تعدّي البوابة دي. الدالة دي بتقرا التاجات اللي
     * موجودة فعلًا في الشجرة دلوقتي وترجّع الـids المرسومة (اللي تاجها `home_<id>` و`id` في `defs`).
     * مش بتسكرّل: اللي برّه نافذة الرسم مش مرسوم، وده شغل [theRealTreeDrawsATileForEveryScreen].
     */
    private fun renderedTileIds(defs: List<ScreenDef>): Set<String> {
        val ids = defs.map { it.id }.toSet()
        val out = LinkedHashSet<String>()
        for (n in rule.onAllNodes(
            SemanticsMatcher("عقدة ليها تاج") { it.config.getOrNull(SemanticsProperties.TestTag) != null }
        ).fetchSemanticsNodes()) {
            val tag = n.config.getOrNull(SemanticsProperties.TestTag) ?: continue
            if (!tag.startsWith("home_")) continue
            val id = tag.removePrefix("home_")
            if (id in ids) out.add(id)
        }
        return out
    }

    /**
     * كاناري العدد المعلن: لو الشجرة بترسم صفر بلاطة، الرقم المعلن يفضل صح — والتست ده هو اللي
     * بيمسكها. بيمشي على القايمة كلها مرة واحدة (دفعة كل ١٢ شاشة) ويجمع التاجات اللي شافها،
     * وبعدين يقارن المجموع بالـ`defs` كاملة. صفر بلاطة ⇒ رسوب بالرقمين (`0` من `N`).
     */
    @Test fun theRealTreeDrawsATileForEveryScreen() {
        val defs = Registry.homeEntries(Registry.all())
        val ids = defs.map { it.id }.toSet()
        val seen = LinkedHashSet<String>()
        fun harvest() { seen.addAll(renderedTileIds(defs)) }
        harvest()
        var i = 0
        while (i < defs.size) {
            try {
                // سقف ٢٠ محاولة مش ٣٠٧: إحنا بنخطو ١٢ شاشة كل مرة، والصفحة الواحدة ≈ شاشة واحدة،
                // فـ٢٠ سكرول زيادة عن اللزوم. لو البلاطة غايبة فعلاً، الرسوب يجي بعد ٢٠ سكرول مش ٣٠٧
                // (وإلا التست يستهلك الرن كله في السكرول ويضرب السقف بدل ما يقول السبب).
                rule.scrollToAndAssert(hasTestTag("home_" + defs[i].id), 20)
            } catch (e: Throwable) {
                // مش بنسكت: الغياب بيتحسب في `seen` وفي المقارنة اللي تحت بالاسم.
            }
            harvest()
            i += 12
        }
        val missing = ids - seen
        println("HOME_TILES_RENDERED " + seen.size + "/" + ids.size + " · ناقص=" + missing.take(20))
        assertEquals(
            "بلاطات الرئيسية المرسومة: " + seen.size + " من " + ids.size +
                " — ناقص بالاسم: " + missing.take(20),
            emptySet<String>(),
            missing,
        )
    }

    @Test fun everyThemeDrawsTheSameNumberOfHomeEntries() {
        val defs = Registry.homeEntries(Registry.all())
        val expected = HomeEntries.count(defs)
        val got = LinkedHashMap<String, Int>()
        for (t in Themes41.all()) {
            Themes22.Chosen.name = t.name
            rule.waitForIdle()
            got[t.name] = entriesOnScreen()
        }
        val wrong = got.filterValues { it != expected }
        assertEquals("سمات عدد مداخلها مش " + expected + " -> " + wrong, emptyMap<String, Int>(), wrong)
        // 2026-12-22 (أمر main): الرقم المعلن لوحده مش دليل — كل سمة لازم يكون فيها بلاطة مرسومة
        // فعلًا في الشجرة، مش بس عدّاد معلن. صفر بلاطة ⇒ رسوب باسم السمة.
        val empty = got.keys.filter { name ->
            Themes22.Chosen.name = name
            rule.waitForIdle()
            renderedTileIds(defs).isEmpty()
        }
        assertEquals("سمات بترسم صفر بلاطة في الشجرة", emptyList<String>(), empty)
        // العدد من الكتالوج نفسه (`Themes41.all` = SPEC + EXTRA + NEW4)، مش رقم مكتوب هنا.
        assertEquals("عدد السمات المقيسة", Themes41.all().size, got.size)
        println("HOME_ENTRIES_PARITY OK: " + got.size + " سمة · كل واحدة " + expected + " مدخل")
    }

    @Test fun theThreeFixedEntriesAreOnEveryTheme() {
        val missing = ArrayList<String>()
        for (t in Themes41.all()) {
            Themes22.Chosen.name = t.name
            rule.waitForIdle()
            for (tag in listOf("home_daily_hadith", "home_prayer_track", "home_muhasaba")) {
                try {
                    rule.scrollToAndAssert(hasTestTag(tag))
                    if (rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) missing.add(t.name + ":" + tag + ":غايب")
                } catch (e: Throwable) {
                    missing.add(t.name + ":" + tag + ":" + (e.message ?: e.javaClass.simpleName).take(70))
                }
            }
        }
        assertEquals("مداخل غايبة", emptyList<String>(), missing)
        println("FIXED_ENTRIES_OK: " + Themes41.all().size + " سمة × 3 مداخل")
    }

    /** قياس مش تقرير: فين محاسبة النفس في كل سمة لو مفيش المدخل الثابت (المجموعة رقم كام). */
    @Test fun reportWhereMuhasabaSitsWithoutTheFixedEntry() {
        val defs = Registry.homeEntries(Registry.all())
        val idx = defs.indexOfFirst { it.id == "muhasaba" }
        val rows = LinkedHashMap<String, String>()
        for (t in Themes41.all()) {
            val layout = HomeLayout.of(t.layout)
            val group = idx / layout.pageSize + 1
            val groups = (defs.size + layout.pageSize - 1) / layout.pageSize
            rows[t.name] = layout.name + " · مجموعة " + group + " من " + groups
        }
        val groups = rows.values.map { it.substringAfter("مجموعة ").substringBefore(" من").toInt() }
        println("MUHASABA_TILE_POSITION: أضعف سمة = مجموعة " + groups.maxOrNull() + " · أقواها = مجموعة " + groups.minOrNull())
        for ((k, v) in rows) println("  " + k + " -> " + v)
        assertEquals("محاسبة النفس مسجّلة", true, idx >= 0)
    }
}
