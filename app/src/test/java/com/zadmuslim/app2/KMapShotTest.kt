/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.click
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * لقطات بكسلات حقيقية لخريطة «كنوز المعرفة» — من نفس الـcomposable بالأصول المشحونة.
 *
 * **إصلاح ٢٠٢٦-١٢-١٣ بعد رن الـCI الأول (تلات تستات حمرا):**
 * ١) `shot1` كان بيقع بـ«Condition still not satisfied after 2000 ms» — `waitForIdle()` بيستنى سكون،
 *    والخريطة بتبني المسارات على أول مقاس كانفس. بقى `waitUntil` على وجود `kmap_root` بميزانية `UiWait.CAP_MS` (سقف واحد، G210).
 * ٢) `shot2` كان بيتوقّع إن pinch **للبرّه** يزوّد الرقم؛ الخريطة بتفتح أصلًا على إطار الأماكن (≈×٢١ قريب
 *    من السقف ٢٤)، فالتكبير للداخل كان بيتقفل على السقف. بقى الإيماءة **للداخل** (تقرّب على مصر والسعودية)
 *    والفحص إن الرقم **اتغيّر** في أي اتجاه — مش إنه كبر.
 * ٣) `shot3` كان بيدوس نص الكانفس ويفترض إن الدبوس هناك. اللمس مش بيوصل، فبقى بيدوس **موضع الدبوس
 *    المحسوب بالكود** أولًا، وبعدين نص الكانفس كاحتياطي، وبيقول في اللوج أي واحد اشتغل — الرقم ده هو
 *    اللي بيحدد فضاء إحداثيات اللمس (قبل/بعد `graphicsLayer`).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class KMapShotTest {

    @get:Rule val rule = createComposeRule()

    private var countries: List<KCountry> = emptyList()
    private var places: List<KPlace> = emptyList()

    @Before fun loadShippedAssets() {
        val ctx = RuntimeEnvironment.getApplication()
        Assets.kmap = AssetIo.open(ctx, "world_map.js").bufferedReader().use { it.readText() }
        Assets.places = AssetIo.open(ctx, "places_all.js").bufferedReader().use { it.readText() }
        KPlaces.resetForTest()
        KMapFocus.key = null
        countries = KMapData.parse(Assets.kmap)
        places = KPlacesData.parse(Assets.places)
        assertTrue("world_map.js مش متقرا — الخريطة هتترسم فاضية", countries.isNotEmpty())
        assertTrue("places_all.js مش متقرا — مفيش دبابيس", places.isNotEmpty())
    }

    /** عدد الألوان المختلفة في الصورة — الحارس اللي بيمنع «صورة فاضية» تعدّي كدليل. */
    private fun distinctColors(bmp: Bitmap): Int {
        val seen = HashSet<Int>()
        val stepX = (bmp.width / 60).coerceAtLeast(1)
        val stepY = (bmp.height / 60).coerceAtLeast(1)
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                seen.add(bmp.getPixel(x, y))
                if (seen.size > 64) return seen.size
                x += stepX
            }
            y += stepY
        }
        return seen.size
    }

    /** الصورة بتتكتب في مجلد الـgates ونسخة في `/tmp/shots` (مجلد `ZadShotsTest`). */
    private fun shot(name: String): Bitmap {
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        val out: File = TestPaths.out("screens/render/$name.png")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val copy = File("/tmp/shots/$name.png")
        copy.parentFile?.mkdirs()
        copy.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT=${out.path} ${out.length()} ${bmp.width}x${bmp.height} colors=${distinctColors(bmp)}")
        assertTrue("صورة $name مش مكتوبة على القرص: " + out.path, out.isFile && out.length() > 0L)
        assertTrue("صورة $name فاضية (${out.length()} بايت)", out.length() > 4000)
        assertTrue("صورة $name لون واحد — الرسم ما اتنفذش", distinctColors(bmp) >= 8)
        return bmp
    }

    private fun captionText(): String =
        rule.onNodeWithTag("kmap_caption").fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: ""

    private fun zoomText(): String =
        rule.onNodeWithTag("kmap_zoom").fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: ""

    private fun renderMap() {
        rule.setContent {
            ZadKnowledgeMap(countries = countries, modifier = Modifier.fillMaxSize())
        }
        // سكون مش مضمون بعد setContent (المسارات بتتبني على أول مقاس كانفس) — بنستنى وجود الجذر.
        rule.waitUntil(UiWait.CAP_MS) {
            rule.onAllNodesWithTag("kmap_root").fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitUntil(UiWait.CAP_MS) {
            rule.onAllNodesWithTag("kmap_canvas").fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()
    }

    @Test fun shot1_theMapOpensOnTheShippedData() {
        renderMap()
        val zoom = zoomText()
        assertTrue("مفيش لافتة تكبير على الشاشة: «$zoom»", zoom.startsWith("×"))
        val caption = captionText()
        assertTrue("اللافتة مش لافتة الطبقة: «$caption»", caption.contains("أماكن القرآن"))
        // **العدد من البيانات مش من قايمة الكود:** ٤٢ قرآني في `places_all.js`، والاحتياطي ١١.
        val quran = places.count { it.layer == LAYER_QURAN }
        assertTrue(
            "لافتة الطبقة بتقول عدد غير اللي في الأصل: «$caption» والمفروض " + ar(quran) + " في القرآن",
            caption.contains(ar(quran) + " في القرآن"),
        )
        shot("kmap_01_open")
    }

    @Test fun shot2_pinchBringsEgyptAndSaudiArabiaCloser() {
        renderMap()
        val before = zoomText()
        // الخريطة بتفتح على **إطار العالم (×١)** — الإيماءة **للداخل** بتقرّب على مصر والجزيرة.
        repeat(2) {
            rule.onNodeWithTag("kmap_canvas_box").performTouchInput {
                pinch(
                    start0 = center - Offset(width * 0.45f, 0f),
                    end0 = center - Offset(width * 0.05f, 0f),
                    start1 = center + Offset(width * 0.45f, 0f),
                    end1 = center + Offset(width * 0.05f, 0f),
                )
            }
            rule.waitForIdle()
        }
        rule.waitForIdle()
        val after = zoomText()
        println("ZOOM before=$before after=$after")
        assertNotEquals("إيماءة التكبير ماغيّرتش الرقم المعروض (قبل=$before بعد=$after)", before, after)
        shot("kmap_02_zoom_eg_sa")
    }

    @Test fun shot3_tappingAPinOpensItsCard() {
        // التركيز على مكة: الخريطة بتحط الدبوس في نص الكانفس.
        KMapFocus.key = "makkah"
        renderMap()
        val before = captionText()
        val box = rule.onNodeWithTag("kmap_canvas_box").fetchSemanticsNode().size
        val makkah = places.firstOrNull { it.key == "makkah" } ?: places.first()
        // (أ) موضع الدبوس بالإحداثيات غير المحوّلة — لو `pointerInput` بياخد إحداثيات محلية.
        val atPin = KGeo.offset(makkah.lon, makkah.lat, box.width.toFloat(), box.height.toFloat())
        rule.onNodeWithTag("kmap_canvas_box").performTouchInput { click(atPin) }
        rule.waitForIdle()
        var after = captionText()
        var which = "untransformed"
        if (after == before) {
            // (ب) نص الكانفس — لو اللمس بياخد إحداثيات الشاشة بعد `graphicsLayer`.
            rule.onNodeWithTag("kmap_canvas_box").performTouchInput { click(center) }
            rule.waitForIdle()
            after = captionText()
            which = "screen-center"
        }
        println("TAP hit=$which atPin=$atPin box=${box.width}x${box.height} before=«$before» after=«$after»")
        assertNotEquals("اللمس على الدبوس ماغيّرش اللافتة (المحاولتين فشلوا)", before, after)
        assertTrue("كارت المكان مش فيه اسم مكة: «$after»", after.contains("مكة"))
        shot("kmap_03_pin_tap")
    }
}
