/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * كل شاشة مسجّلة، مرسومة من شجرة Compose بتاعة التطبيق نفسه، ومكتوبة PNG للمقارنة.
 *
 * ليه الملف ده: G82 (البوابة البصرية) بتقارن المرجع المحفوظ بالرسم. المرجع مينفعش يتحفظ
 * من غير راسم بيعدّي على كل شاشة مسجّلة، وده الراسم. قبل كده كان فيه راسم لشاشة واحدة
 * (ScreenRenderTest)، فأي شاشة تانية كانت بتتغيّر بصريًا ومحدش شايف.
 *
 * المخرجات: app/build/test-out/screens/render/<id>.png — وده نفس المسار اللي G82 بتقرا منه.
 *
 * تسجيل مرجع جديد (مرة واحدة، وبمراجعة بشرية للصورة قبل الحفظ):
 *     ./gradlew :app:testDebugUnitTest --tests '*GoldenScreensTest*' -Dgolden.record=1
 * شاشة واحدة بس:  -Dgolden.ids=tasbih
 *
 * الرسم نفسه مش «إثبات» — الإثبات إن G82 بتقارن البكسل، وإن صورة بيضاء بتفشل هنا
 * (PixelProof.assertHasInk) قبل ما توصل للمقارنة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GoldenScreensTest {
    companion object {
        @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false }
    }

    @get:Rule val rule = createComposeRule()

    /**
     * 2026-12-12: المحتوى بيحمّل من `MainActivity` بس (مفيش Application class)، والقاعدة هنا
     * `createComposeRule` — يعني مفيش activity، فـ`Data.ready` ما كانتش هتتحوّل true أبدًا:
     * التست كان بيقعد ٢٠ ثانية على شرط مستحيل ويفشل بـComposeTimeoutException في كل بناء.
     * الحل: نقوم الـactivity مرة في `@Before` (نفس اللي ZadShotsTest بتعمله بقاعدتها)، وبعدها
     * نستنى الشرط الحقيقي بميزانية أوسع على runner بارد.
     */
    @org.junit.Before fun bootForContent() {
        if (!Data.ready.value && !Data.loadFailed.value) {
            org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
        }
    }

    @Test fun everyRegisteredScreenRendersToAPng() {
        rule.waitUntil(180_000) { Data.ready.value || Data.loadFailed.value }
        assertTrue(
            "content load failed: ready=" + Data.ready.value + " loadFailed=" + Data.loadFailed.value +
                " failedFiles=" + Data.failedFiles.value + " errors=" + ErrLog.snapshot().takeLast(3),
            Data.ready.value)
        CorpusImport.skipped = true

        val record = System.getProperty("golden.record") == "1"
        val only = System.getProperty("golden.ids")?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
        val all = Registry.all()
        val screens = if (only == null) all else all.filter { it.id in only }
        assertTrue("no registered screen to render (registry=" + all.size + ")", screens.isNotEmpty())

        // createComposeRule بيسمح بـsetContent مرة واحدة، فالتبديل بين الشاشات بحالة، مش بنداء جديد
        val current = mutableStateOf(screens.first())
        rule.setContent {
            MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                current.value.content()
            }
        }
        val goldenDir = File("src/test/resources/golden")
        val rendered = ArrayList<String>()
        val inkless = ArrayList<String>()
        for (def in screens) {
            current.value = def
            rule.waitForIdle()
            val img = rule.onRoot().captureToImage().asAndroidBitmap()
            val out = TestPaths.out("screens/render/" + def.id + ".png")
            out.outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue("الصورة ما اتكتبتش على القرص: " + out.absolutePath, out.isFile)
            rendered.add(def.id)
            // شاشة بيضاء بتعدّي كل فحص مقاس — لازم تفشل هنا
            try {
                PixelProof.assertHasInk(img, def.id)
            } catch (e: AssertionError) {
                inkless.add(def.id + ": " + (e.message ?: ""))
                continue
            }
            if (record) {
                val g = File(goldenDir, def.id + ".png")
                g.parentFile?.mkdirs()
                out.copyTo(g, overwrite = true)
            }
        }
        println("GOLDEN_SCREENS=" + rendered.size + " record=" + record + " inkless=" + inkless.size)
        if (inkless.isNotEmpty()) println("GOLDEN_INKLESS=" + inkless.joinToString(" | "))
        assertTrue("شاشات رسمت فاضية (مفيش حبر): " + inkless, inkless.isEmpty())
        assertTrue("مفيش شاشة اترسمت", rendered.isNotEmpty())
    }
}
