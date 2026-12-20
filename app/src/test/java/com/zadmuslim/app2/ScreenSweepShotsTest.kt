/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * مسح بصري لكل شاشة مسجّلة: صورة لكل واحدة، وحكم بالبكسل — **فاضية ولا فيها حاجة**.
 *
 * ليه: «متوصّلة» مش معناها الكود موجود. المقياس الوحيد اللي بيقول إن المستخدم بيفتح شاشة
 * ويلاقي فيها حاجة هو صورة الشاشة نفسها. التست ده بيرسم كل `Registry.all()` واحدة واحدة،
 * بيسيب PNG لكل شاشة، وبيطبع سطر `SWEEP <id> <ok|fail> <w>x<h> <bytes> <ink> <path>`
 * عشان الـCI يرفعهم ويبان بالأرقام مين فاضي.
 *
 * **مش بيفشل الشجرة** لو شاشة معيّنة رمت: الرمي بيتسجّل `fail` بالاسم، والمسح بيكمّل —
 * وإلا أول شاشة محتاجة `Nav.arg` كانت هتوقف الـ١٩٤. الفشل الوحيد المعلن: إن المسح نفسه
 * يرسم أقل من حد أدنى (٥٠ شاشة)، لأن ساعتها الرقم مش مقياس.
 */
@RunWith(RobolectricTestRunner::class)
// 2026-12-21: شارد رجّع صفر صورة؛ captureToImage محتاج رسم أصلي (NATIVE) مش legacy.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xhdpi")
class ScreenSweepShotsTest {
    @get:Rule val rule = createComposeRule()

    private fun log(line: String) {
        val f = TestPaths.out("screens/sweep.txt"); f.parentFile?.mkdirs(); f.appendText(line + "\n")
    }

    @Before fun ready() {
        val ctx = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(ctx)
    }

    @Test fun everyRegisteredScreenIsPhotographedAndMeasured() {
        // 2026-12-21 (shots/tmp): الـ194 شاشة في تست واحد عدّت سقف الـ45 دقيقة (رن 50680358989:
        // "Timeout has been exceeded" بعد 47m51s، وصفر صورة). التقسيم على شاردات بيفصل الرسم
        // على رنات متوازية: كل شارد بياخد الشاشات اللي (index % shards == shard).
        val shards = (System.getenv("SWEEP_SHARDS") ?: "1").trim().toInt().coerceAtLeast(1)
        val shard = (System.getenv("SWEEP_SHARD") ?: "0").trim().toInt().coerceIn(0, shards - 1)
        val all = Registry.all()
        val defs = all.filterIndexed { i, _ -> i % shards == shard }
        println("SWEEP_SHARD shard=$shard shards=$shards of=${all.size} mine=${defs.size}")
        var current by mutableStateOf<ScreenDef?>(null)
        rule.setContent { current?.content?.invoke() }
        var ok = 0
        var failed = 0
        // 2026-12-21: stdout بيتبلع في اللوج، فسبب فشل أول شاشات بيتحط في نص الـassert نفسه (بيوصل FAIL_MSG).
        val firstFails = ArrayList<String>()
        val empty = ArrayList<String>()
        for (d in defs) {
            current = d
            val shot = TestPaths.out("screens/sweep_" + d.id + ".png")
            try {
                rule.waitForIdle()
                val img = rule.onRoot().captureToImage().asAndroidBitmap()
                shot.parentFile?.mkdirs()
                shot.outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
                // الملف نفسه جزء من الحكم: صورة مش مكتوبة = الشاشة دي مش مقيسة، مش «ناجحة».
                assertTrue("صورة ${d.id} ما اتكتبتش: ${shot.absolutePath}", shot.isFile && shot.length() > 1000)
                // دليل البكسل: لون بكسل الخلفية من الصورة نفسها + نسبة الحبر المحسوبة منه.
                val bg = img.getPixel(0, 0)
                val ink = PixelProof.nonWhite(img)
                ok++
                if (ink < 50 || bg == 0) empty.add(d.id)
                println("SWEEP ${d.id} ok ${img.width}x${img.height} ${shot.length()} $ink ${shot.absolutePath}")
                log("SWEEP ${d.id} ok ${img.width}x${img.height} ${shot.length()} $ink ${shot.absolutePath}")
                // «إيه اللي ظاهر» بالنص: شجرة الـsemantics نفسها. لو فشلت لوحدها، الصورة والحبر لسه مقيسين.
                try {
                    val dump = rule.onRoot().printToString(maxDepth = 4).replace("\n", " ⏎ ").take(400)
                    println("SWEEP_TEXT ${d.id} $dump")
                } catch (e: Throwable) {
                    println("SWEEP_TEXT ${d.id} (تعذّر: ${e.javaClass.simpleName})")
                }
            } catch (e: Throwable) {
                failed++
                if (firstFails.size < 5) firstFails.add("${d.id}: ${e.javaClass.simpleName}: ${(e.message ?: "").take(160)}")
                println("SWEEP ${d.id} fail — ${e.javaClass.simpleName}: ${(e.message ?: "").take(120)}")
                log("SWEEP ${d.id} fail — ${e.javaClass.name}: ${(e.message ?: "").take(300)}")
            }
        }
        println("SWEEP_TOTAL ok=$ok fail=$failed empty=$empty")
        log("SWEEP_TOTAL shard=$shard shards=$shards ok=$ok fail=$failed empty=$empty")
        assertTrue("المسح رسم $ok شاشة بس — الرقم مش مقياس · أول الفشل: $firstFails", ok >= minOf(50, defs.size))
    }
}
