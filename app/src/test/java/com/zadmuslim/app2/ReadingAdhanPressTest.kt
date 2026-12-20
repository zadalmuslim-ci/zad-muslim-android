/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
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
 * قسمَا «القراءة» و«الأذان» في شاشة الإعدادات: كل عنصر تفاعلي بيتضغط، وكل ضغطة لازم تسيب أثر مقيس.
 *
 * **ليه التست دي:** العنصرين دول كانوا **بلا تاج** (`ReadingSection.kt` صفر testTag، و`AdhanSettingsUi.kt`
 * تاج واحد)، يعني هارنس الزراير كان بيعدّهم في `total` ومابيقدرش يضغطهم بالاسم. فالتغطية كانت صفر
 * مش لقلة التستات، لأن مفيش اسم يتداس عليه. التاجات اتضافت في نفس الپاتش، والتست دي هي اللي بتثبتها.
 *
 * **الأثر بيتقاس من المخزن، مش من الشجرة:** الضغط على «مقاس» بيحفظ في `ReadingPrefs`، والوضع في
 * `DisplayModes`، والصامت والتنبيه في `AdhanPrefs`، والصوت في `PrayerSettings`. الشجرة بتتغيّر
 * بعدين، والمخزن هو الحقيقة.
 *
 * **الأعداد من الشجرة وقت العرض:** أنواع النص من `ReadingPrefs.TextKind.values()`، والمقاسات من
 * `ReadingPrefs.steps()`، والأوضاع من `DisplayModes.ALL`، والصلوات من `PrayerTracker.Prayer.values()`،
 * والمدد من `AdhanPrefs.LEADS`، **والأصوات من `AdhanPrefs.VOICES` اللي بتتقري من البيانات** — مفيش رقم ثابت.
 *
 * **المخرجات** (كل سطر في `finally`، والعدّاد بيطلع صفر مش بيختفي):
 *   `READ_CLICKABLE total=N` · `READ_TAGGED tagged=T` · `READ_PRESSED pressed=P dead=… missing=…`
 *   `ADHAN_CLICKABLE total=N` · `ADHAN_TAGGED tagged=T` · `ADHAN_PRESSED pressed=P dead=… missing=…`
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class ReadingAdhanPressTest {

    companion object {
        @org.junit.BeforeClass
        @JvmStatic
        fun noBackground() { Startup.auto = false }
    }

    @get:Rule val rule = createComposeRule()

    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Before fun setUp() {
        App.forget(); App.boot(RuntimeEnvironment.getApplication())
    }

    private fun exists(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun click(tag: String): Boolean = runCatching {
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
    }.isSuccess

    // ------------------------------------------------------------------ القراءة

    @Test fun everyReadingControlPressesAndChangesSomething() {
        val kinds = ReadingPrefs.TextKind.values().toList()
        val steps = ReadingPrefs.steps()
        val modes = DisplayModes.ALL
        val total = kinds.size + steps.size + modes.size
        var tagged = 0
        var pressed = 0
        val dead = mutableListOf<String>()
        val missing = mutableListOf<String>()
        var error = ""

        try {
            rule.setContent {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                        Box(Modifier.fillMaxSize()) {
                            ZadReadingSection(
                                dark = false,
                                fonts = rememberSkinCFonts(),
                                title = "القراءة",
                                sample = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
                                prose = "نص تجريبي للمعاينة",
                                modes = modes,
                            )
                        }
                    }
                }
            }
            rule.waitForIdle()

            for (k in kinds) {
                val tag = "read_kind_" + k.key
                if (!exists(tag)) { missing += tag; continue }
                tagged++
                if (!click(tag)) { dead += tag + " (الضغط وقع)"; continue }
                if (ReadingPrefs.kind() == k) pressed++ else dead += tag + " (النوع فضل " + ReadingPrefs.kind().key + ")"
            }
            for (i in steps.indices) {
                val tag = "read_size_" + i
                if (!exists(tag)) { missing += tag; continue }
                tagged++
                if (!click(tag)) { dead += tag + " (الضغط وقع)"; continue }
                val got = ReadingPrefs.index(ReadingPrefs.kind())
                if (got == i) pressed++ else dead += tag + " (المقاس فضل " + got + ")"
            }
            for (m in modes) {
                val tag = "read_mode_" + m.id
                if (!exists(tag)) { missing += tag; continue }
                tagged++
                if (!click(tag)) { dead += tag + " (الضغط وقع)"; continue }
                if (DisplayModes.read() == m) pressed++ else dead += tag + " (الوضع فضل " + DisplayModes.read().id + ")"
            }
        } catch (t: Throwable) {
            error = t.javaClass.simpleName + ": " + (t.message ?: "")
        } finally {
            println("READ_CLICKABLE total=" + total + " kinds=" + kinds.size + " sizes=" + steps.size + " modes=" + modes.size)
            println("READ_TAGGED tagged=" + tagged)
            println("READ_PRESSED pressed=" + pressed + "/" + total + " dead=" + dead.size + " missing=" + missing.size)
            println("READ_DEAD count=" + dead.size + " " + dead.joinToString(" · "))
            println("READ_MISSING count=" + missing.size + " " + missing.joinToString(" · "))
            if (error.isNotEmpty()) println("READ_ERROR " + error)
        }

        assertTrue("القياس وقع في النص: " + error, error.isEmpty())
        assertTrue("عناصر القراءة بلا تاج: " + missing.joinToString(" · "), missing.isEmpty())
        assertTrue("عناصر القراءة مالهاش أثر: " + dead.joinToString(" · "), dead.isEmpty())
        assertTrue("ولا عنصر قراءة اتغطّى", pressed > 0)
    }

    // ------------------------------------------------------------------ الأذان

    @Test fun everyAdhanControlPressesAndChangesSomething() {
        val prayers = PrayerTracker.Prayer.values().toList()
        val leads = AdhanPrefs.LEADS.toList()
        val voices = AdhanPrefs.VOICES
        val total = prayers.size * (1 + leads.size + voices.size)
        var tagged = 0
        var pressed = 0
        val dead = mutableListOf<String>()
        val missing = mutableListOf<String>()
        var error = ""

        try {
            rule.setContent {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                        Box(Modifier.fillMaxSize()) {
                            ZadAdhanSection(dark = false, fonts = rememberSkinCFonts(), title = "الأذان")
                        }
                    }
                }
            }
            rule.waitForIdle()

            for (pr in prayers) {
                val silentTag = "adhan_silent_" + pr.id
                if (!exists(silentTag)) missing += silentTag else {
                    tagged++
                    val before = AdhanPrefs.silent(pr)
                    if (click(silentTag) && AdhanPrefs.silent(pr) != before) pressed++
                    else dead += silentTag + " (الصامت فضل " + before + ")"
                }
                for (m in leads) {
                    val tag = "adhan_lead_" + pr.id + "_" + m
                    if (!exists(tag)) { missing += tag; continue }
                    tagged++
                    if (click(tag) && AdhanPrefs.lead(pr) == m) pressed++
                    else dead += tag + " (التنبيه فضل " + AdhanPrefs.lead(pr) + ")"
                }
                for (v in voices) {
                    val tag = "adhan_voice_" + pr.id + "_" + v
                    if (!exists(tag)) { missing += tag; continue }
                    tagged++
                    val ok = click(tag) && runCatching {
                        rule.waitUntil(UiWait.CAP_MS) { AdhanSettingsState(app).s.voiceOf(pr.id) == v }
                    }.isSuccess
                    if (ok) pressed++ else dead += tag + " (الصوت فضل " + AdhanSettingsState(app).s.voiceOf(pr.id) + ")"
                }
            }
        } catch (t: Throwable) {
            error = t.javaClass.simpleName + ": " + (t.message ?: "")
        } finally {
            println("ADHAN_CLICKABLE total=" + total + " prayers=" + prayers.size + " leads=" + leads.size + " voices=" + voices.size)
            println("ADHAN_TAGGED tagged=" + tagged)
            println("ADHAN_PRESSED pressed=" + pressed + "/" + total + " dead=" + dead.size + " missing=" + missing.size)
            println("ADHAN_DEAD count=" + dead.size + " " + dead.joinToString(" · "))
            println("ADHAN_MISSING count=" + missing.size + " " + missing.joinToString(" · "))
            if (error.isNotEmpty()) println("ADHAN_ERROR " + error)
        }

        assertTrue("القياس وقع في النص: " + error, error.isEmpty())
        assertTrue("عناصر الأذان بلا تاج: " + missing.joinToString(" · "), missing.isEmpty())
        assertTrue("عناصر الأذان مالهاش أثر: " + dead.joinToString(" · "), dead.isEmpty())
        assertTrue("ولا عنصر أذان اتغطّى", pressed > 0)
    }
}
