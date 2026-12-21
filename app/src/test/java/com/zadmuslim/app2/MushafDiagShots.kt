/* © زاد المسلم · 2026 — ملفات تشخيصية مؤقتة (فرع قياس، مش للدمج). */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextStyle
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

* يرسم **صفحة مصحف حقيقية** فيها بسملة + ٤ آيات من أول البقرة، ويكتب الصورة على القرص.
 * الغرض: العين تشوف السيلان (الآيات ورا بعضها) بعد سطر البسملة — مش رقم في تست.
 * مش بيتحقق من أي حاجة — بيطلّع صورة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MushafPageShotTest {

    companion object {
        @org.junit.BeforeClass @JvmStatic fun setup() {
            Startup.auto = false
            System.setProperty("roborazzi.test.record", "true")
        }
    }

    @get:Rule val rule = createComposeRule()

    @Test fun shot() {
        val ctx = RuntimeEnvironment.getApplication()
        if (Data.quran.isEmpty()) {
            Data.quran = zadcore.Quran.parse(AssetIo.open(ctx, "quran.js").bufferedReader().use { it.readText() })
        }
        if (Basmala.text.isEmpty()) {
            Basmala.text = AssetIo.open(ctx, "basmala.txt").bufferedReader().use { it.readText() }.trim()
        }
        val surah = Data.quran[1]
        val verses = (1..4).map { PageAyah(2, it, surah.verses[it - 1].trim()) }
        rule.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    MushafPageText(
                        verses = verses,
                        style = TextStyle(color = Color.Black),
                        ink = Color.Black,
                        markColor = Color(0xFFC9A227),
                        paper = Color.White,
                        page = 2,
                    )
                }
            }
        }
        rule.waitForIdle()
        val f = File("build/test-out/mushaf_page_2.png")
        f.parentFile?.mkdirs()
        if (f.exists() && !f.delete()) println("could not delete the stale capture at $f")
        rule.onRoot().captureRoboImage(f.absolutePath)
        assertTrue("the capture wrote no file at ${f.absolutePath}", f.isFile)
        println("SHOT mushaf_page_2 " + f.absolutePath + " bytes=" + f.length())
    }
}

* 2026-12-21: تشخيص عيب مقيس في `MushafSourceCloseTest` (قفلة قبل الخروج من التركيب، وقفلتين لفتحتين).
 * ده ملف **مش بيتحقق من حاجة** — بيطبع ترتيب الأحداث بالظبط (open/close/idle) عشان السبب يتقاس
 * بدل ما يتخمّن: هل القفلة الزيادة من `rememberMushafSource` نفسها ولا من هارنس الـCompose test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class MushafSourceDiagTest {

    @get:Rule val rule = createComposeRule()

    private class Fake(val onClose: () -> Unit) : MushafPageSource {
        override val pageCount = 3
        override fun pageBytes(page: Int): ByteArray? = null
        override fun close() { onClose() }
    }

    @Test fun lifecycleOrder() {
        val log = ArrayList<String>()
        var show by mutableStateOf(true)
        rule.setContent {
            if (show) {
                rememberMushafSource {
                    log.add("open")
                    Fake { log.add("close") }
                }
            }
        }
        rule.runOnIdle { log.add("idle-1") }
        rule.runOnIdle { log.add("idle-2") }
        rule.runOnIdle { show = false; log.add("show=false") }
        rule.runOnIdle { log.add("idle-3") }
        rule.runOnIdle { show = true; log.add("show=true") }
        rule.runOnIdle { log.add("idle-4") }
        rule.runOnIdle { show = false; log.add("show=false-2") }
        rule.runOnIdle { log.add("idle-5") }
        println("MUSH_DIAG " + log.joinToString("|"))
        println("MUSH_DIAG_COUNTS open=" + log.count { it == "open" } + " close=" + log.count { it == "close" })
    }
}
