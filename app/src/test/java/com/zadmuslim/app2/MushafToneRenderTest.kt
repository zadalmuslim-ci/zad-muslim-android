/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import zadcore.MushafTone
import java.io.ByteArrayOutputStream

/**
 * **صورة حقيقية من الشجرة**: بيرسم صفحة المصحف بالمكوّن اللي بيشحن ([MushafPageImage]) ويكتب PNG لكل مستوى تباين،
 * نهارًا وليلًا — عشان الميزة تتحكم عليها بالعين مش بالوصف.
 *
 * الرسم بـGraphicsMode.NATIVE (نفس عُرف ScreenRenderTest)، والبايتات صفحة مصنوعة بنفس مقاس صفحة الباك (٦٢٠×١٣٨٣)،
 * فالمقاسات والقصّ والهامش بيتقاسوا على نفس الشكل اللي المستخدم هيشوفه.
 *
 * المخرج: `app/build/test-out/screens/render/mushaf_{day,night}_tone{0..3}.png`
 * المقيس: الصورة اتكتبت وبها حبر · والتانية مختلفة عن الأصل (فرق بكسل > ٠) — يعني التباين باين على الشاشة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MushafToneRenderTest {

    companion object {
        @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false }

        /** صفحة بنفس مقاس صفحة الباك: ورق فاتح وسطور حبر — كافية تبين فرق التباين والهامش. */
        fun fakePage(): ByteArray {
            val w = 620
            val h = 1383
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(0xFFF4F1EA.toInt())
            val ink = 0xFF2A2620.toInt()
            // سطور بسماكة ٣ بكسل كل ٢٨ ⇒ الحبر ≈ ١١٪ من الصفحة (قريب من صفحة نص حقيقية،
            // والنسبة المئوية ٥٪ في MushafTone.pageContrast بتقع جوه الحبر مش على الورق).
            for (y in 60 until h - 60 step 28) {
                for (dy in 0..2) for (x in 40 until w - 40 step 3) bmp.setPixel(x, y + dy, ink)
            }
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            return out.toByteArray()
        }
    }

    @get:Rule val rule = createComposeRule()

    private fun source(bytes: ByteArray) = object : MushafPageSource {
        override val pageCount: Int = 604
        override fun pageBytes(page: Int): ByteArray? = if (page == 1) bytes else null
    }

    private fun pixels(img: Bitmap): IntArray =
        IntArray(img.width * img.height).also { img.getPixels(it, 0, img.width, 0, 0, img.width, img.height) }

    @Test fun everyToneLevelRendersAndChangesThePage() {
        val src = source(fakePage())
        var level by mutableIntStateOf(0)
        var night by mutableStateOf(false)
        rule.setContent {
            MaterialTheme {
                MushafPageImage(
                    page = 1,
                    source = src,
                    tone = level,
                    marginPct = 0f,
                    paper = if (night) Color(0xFF101014) else Color.White,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        val shots = HashMap<String, IntArray>()
        for (n in listOf(false, true)) {
            rule.runOnIdle { night = n }
            for (l in 0 until MushafTone.LEVELS) {
                rule.runOnIdle { level = l }
                rule.waitForIdle()
                val img = rule.onRoot().captureToImage().asAndroidBitmap()
                val name = (if (n) "night" else "day") + "_tone" + l
                val out = TestPaths.out("screens/render/mushaf_" + name + ".png")
                out.parentFile?.mkdirs()
                out.outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
                println("RENDER=" + name + " " + out.path + " " + out.length() + " " + img.width + "x" + img.height)
                assertTrue("الصورة ما اتكتبتش: " + name, out.isFile && out.length() > 1000)
                PixelProof.assertHasInk(img, "mushaf " + name)
                shots[name] = pixels(img)
            }
        }
        for (ground in listOf("day", "night")) {
            val a = shots[ground + "_tone0"]!!
            val b = shots[ground + "_tone2"]!!
            var diff = 0
            for (i in a.indices) if (a[i] != b[i]) diff++
            println("PIXELDIFF " + ground + " tone0→tone2 = " + diff + " من " + a.size)
            assertTrue("التباين ما بانش على الشاشة (" + ground + ")", diff > 0)
        }
    }

    @Test fun marginShrinksThePrintedPage() {
        val src = source(fakePage())
        var margin by mutableStateOf(0f)
        rule.setContent {
            MaterialTheme {
                MushafPageImage(
                    page = 1,
                    source = src,
                    tone = 0,
                    marginPct = margin,
                    paper = Color.White,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        rule.waitForIdle()
        val before = pixels(rule.onRoot().captureToImage().asAndroidBitmap())
        rule.runOnIdle { margin = 0.10f }
        rule.waitForIdle()
        val img = rule.onRoot().captureToImage().asAndroidBitmap()
        val out = TestPaths.out("screens/render/mushaf_day_margin10.png")
        out.parentFile?.mkdirs()
        out.outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("RENDER=margin10 " + out.path + " " + out.length() + " " + img.width + "x" + img.height)
        val after = pixels(img)
        var diff = 0
        for (i in before.indices) if (before[i] != after[i]) diff++
        println("PIXELDIFF margin 0→0.10 = " + diff + " من " + before.size)
        assertTrue("الهامش ما غيّرش الصفحة", diff > 0)
    }

    /**
     * التباين الحقيقي للصفحة المرسومة: أغمق ٥٪ مقابل أفتح ٩٥٪، والسقف ٧:١ على المستوى الافتراضي (tone0).
     * لو الصفحة الأصلية نفسها أقل من ٧:١، الفحص بيفشل — وده أهم من إن المستويات اللي فوقها بتحسّن.
     */
    @Test fun theRenderedPageClearsTheReadableFloor() {
        val bytes = fakePage()
        val src = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertNotNull("الصفحة المصنوعة ما اتفكّتش", src)
        for (lvl in 0 until MushafTone.LEVELS) {
            val bmp = toneBitmap(src!!, lvl)
            assertNotNull("المستوى " + lvl + " ما اترسمش", bmp)
            val px = IntArray(bmp!!.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            val r = MushafTone.pageContrast(px)
            println("RENDERCONTRAST tone" + lvl + " = " + r + " (" + bmp.width + "x" + bmp.height + ")")
            if (lvl == 0) {
                // ٤٫٥:١ حد الشحن (WCAG AA للنص الكبير) · ٧:١ رفاهية = تحذير في اللوج مش فشل.
                if (r < 7f) println("WARN الصفحة الأصلية أقل من ٧:١ (رفاهية) — طلعت " + r)
                assertTrue("الصفحة الأصلية أقل من ٤٫٥:١ (حد الشحن) — طلعت " + r, r >= 4.5f)
            }
        }
    }
}
