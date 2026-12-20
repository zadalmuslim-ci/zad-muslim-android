/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * تعداد شاشة الإعدادات **من الشجرة المرسومة**: كام عنصر بيتضغط فعلًا، وكام واحد منهم اتغطّى
 * بضغطة اتأكد إنها غيّرت حالة.
 *
 * **ليه مش قايمة مكتوبة:** الرقم اللي كان بيتقال (٣٦) كان عدّ زراير المركز بس، وفات إن الشاشة فيها
 * قسمين مدمجين (القراءة والأذان) فيهم أنواع نص ومقاسات وأنماط عرض وصلوات ومدد إقامة وأصوات مؤذن.
 * والعداد الحقيقي مايتقريش من الكود: `AdhanPrefs.VOICES` بيتقري من البيانات، فأي رقم ثابت يبقى تخمين.
 *
 * **الطريقة:** بيلف على القائمة كلها (LazyColumn) ويجمع تاج كل عنصر عنده `hasClickAction`،
 * وبعدين يضغط كل واحد ويقارن «بصمة الحالة» قبل وبعد.
 *
 * **بصمة الحالة مش الشجرة بس:** التنقّل مش بيعيد رسم شاشة الإعدادات (`Nav.go` بيحطّ هدف والـhost هو
 * اللي بينقّل)، والاتجاه والوضع الكبير بيتخزّنوا بره الشجرة. فالبصمة = الشجرة + `Nav.target` +
 * `ZadIdentity.current.id` + `BigClearPrefs.isOn()` + آخر سطر تعزيز + آخر سطر إصلاح.
 * من غير ده، الصفوف اللي بتنقّل كانت هتتحسب «ميتة» وهي شغالة.
 *
 * **المخرجات:**
 *   `SETTINGS_CLICKABLE total=N`   عدد العناصر القابلة للضغط في الشجرة المرسومة
 *   `SETTINGS_COVERED covered=M`   عدد اللي اتضغط واتأكد إن حالته اتغيرت
 *   `SETTINGS_PRESS pressed=M/N`   النسبة، واللي ماغيّرش حاجة بالأسماء
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class SettingsCoverageCensusTest {

    companion object {
        @org.junit.BeforeClass
        @JvmStatic
        fun noBackground() { Startup.auto = false }
    }

    @get:Rule val rule = createComposeRule()

    @Before fun setUp() {
        val app: Context = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        BigClearPrefs.set(false)
        Nav.target = null
    }

    private fun mount() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                    Box(Modifier.fillMaxSize()) { ZadSettingsScreen(ZadIdentity.A) }
                }
            }
        }
        rule.waitForIdle()
    }

    /** الشجرة بلا «Bounds»: التمرير بيغيّر المواضع، ومش تغيير حالة. */
    private fun tree(): String =
        runCatching { rule.onNodeWithTag("settings_hub").printToString(maxDepth = 40) }
            .getOrElse { rule.onRoot().printToString(maxDepth = 40) }
            .replace(Regex("Bounds: [^,]*, [^\\]]*"), "Bounds: -")

    /** كل حاجة بتتغيّر لما عنصر يشتغل: الشجرة + الحالة اللي برّاها. */
    private fun signature(): String = tree() + "\u0000" + Nav.target + "\u0000" + ZadIdentity.current.id +
        "\u0000" + BigClearPrefs.isOn() + "\u0000" + (ZadBoost.last?.line() ?: "") + "\u0000" + (RepairPass.lastLine() ?: "")

    /** تاجات كل عنصر قابل للضغط، بلفّ القائمة من أولها لآخرها. */
    private fun clickableTags(): List<String> {
        val out = LinkedHashSet<String>()
        val hub = rule.onNodeWithTag("settings_hub")
        var idle = 0
        for (i in 0 until 200) {
            val scrolled = runCatching { hub.performScrollToIndex(i) }.isSuccess
            rule.waitForIdle()
            val before = out.size
            for (n in rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
                n.config.getOrNull(SemanticsProperties.TestTag)?.let { out.add(it) }
            }
            idle = if (out.size == before) idle + 1 else 0
            if (!scrolled || idle >= 12) break
        }
        return out.toList()
    }

    @Test fun countEveryClickableAndPressIt() {
        mount()
        var total = 0
        val dead = mutableListOf<String>()
        val unreachable = mutableListOf<String>()
        var covered = 0
        var error = ""

        // السطور بتتطبع في finally، فسطر غايب من الـXML معناه «ماحصلش قياس»، مش «مفيش ميت».
        try {
            val tags = clickableTags()
            total = tags.size
            println("SETTINGS_CLICKABLE total=" + total)
            for (tag in tags) {
                // كل عنصر بيتقاس من حالة نظيفة، وإلا ضغطة قبلها تخلي الضغطة دي تبان «ماغيّرتش حاجة».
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
            println("SETTINGS_CLICKABLE total=" + total)
            println("SETTINGS_COVERED covered=" + covered)
            println("SETTINGS_PRESS pressed=" + covered + "/" + total + " dead=" + dead.size + " unreachable=" + unreachable.size)
            println("SETTINGS_DEAD count=" + dead.size + " " + dead.joinToString(" · "))
            println("SETTINGS_UNREACHABLE count=" + unreachable.size + " " + unreachable.joinToString(" · "))
            if (error.isNotEmpty()) println("SETTINGS_CENSUS_ERROR " + error)
        }

        assertTrue("القياس وقع في النص: " + error, error.isEmpty())
        assertTrue("مفيش ولا عنصر قابل للضغط اتلقى في الشجرة", total > 0)
        assertTrue("ولا عنصر اتغطّى", covered > 0)
    }
}
