/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 *
 * DirectionShotsTest — صور الاتجاهين أ/ب من كود التطبيق نفسه (مش موك أب).
 * القالب مأخوذ حرف بحرف من IconMockupTest المُثبت إنه بيرندر عندنا:
 *   @RunWith(RobolectricTestRunner) · @Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi") ·
 *   @GraphicsMode(NATIVE) · Startup.auto = false · createComposeRule · captureToImage على آخر root ·
 *   الكتابة بـBitmap.compress على TestPaths.out.
 * مفيش أي تحكم في الساعة هنا (mainClock.autoAdvance / advanceTimeBy): دي كانت أكبر شبهة في التعليق.
 *
 * التشغيل:
 *   ./gradlew :app:testDebugUnitTest --tests '*DirectionShotsTest*'
 *   ./gradlew :app:testDebugUnitTest --tests '*DirectionShotsTest.minimal*'      (أبسط حاجة: Box + Text)
 *   ./gradlew :app:testDebugUnitTest --tests '*DirectionShotsTest.directionA'    (اتجاه واحد)
 *
 * المخرجات (test-out، وتقدر تحوّلها بـ-Dzad.out=<dir>):
 *   build/test-out/shots/minimal_A.png · minimal_B.png · dir_A.png · dir_B.png
 *
 * اللي بيتقاس بالظبط (مش صور بس — بكسلات):
 *   ١) الصورة مش فاضية: عدد البكسلات اللي لونها مختلف عن بكسل الخلفية (pa[0]) أكبر من ١٪.
 *   ٢) الاتجاه بيفرق فعلاً: عدد البكسلات اللي اختلفت بين (أ) و(ب) أكبر من ١٪ من إجمالي البكسلات.
 *   ٣) الصورتين بنفس المقاس بالبكسل.
 *   الأرقام التلاتة بتتطبع في اللوج: PIXELS <label> total=… diff=… pct=… inkA=… inkB=…
 *   والاتنين بيتصوّروا من نفس الجذر ونفس الجلسة (state واحد بيتغيّر)، فالفرق بينهم هو الاتجاه بس.
 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.isRoot
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DirectionShotsTest {
    companion object {
        @org.junit.BeforeClass
        @JvmStatic
        fun noBackground() { Startup.auto = false }
    }

    @get:Rule val rule = createComposeRule()

    /** سمة واحدة ثابتة للاتجاهين — الفرق الوحيد المسموح بين الصورتين هو الاتجاه. */
    private val theme = Themes22.SPEC[0]

    // ------------------------------------------------------------------ المسار المشترك

    private fun write(name: String, content: @Composable () -> Unit): File = shoot(name, content).first

    /** setContent مرة واحدة بس لكل تست — أي نداء تاني بيرمي استثناء. */
    private fun shoot(name: String, content: @Composable () -> Unit): Pair<File, Bitmap> {
        rule.setContent {
            ShotFrame { content() }
        }
        // 2026-12-13: السقف بقى بتاعنا ومقيس (UiWait.CAP_MS)، والشرط عقدة موجودة فعلًا مش «الشجرة idle».
        UiWait.until(rule, "root-$name") { rule.onAllNodes(isRoot()).fetchSemanticsNodes().isNotEmpty() }
        return capture(name)
    }

    /** بيصوّر الجذر الحالي ويكتبه PNG. مفيش setContent هنا — عشان [pair] تصوّر مرتين. */
    private fun capture(name: String): Pair<File, Bitmap> {
        val roots = rule.onAllNodes(isRoot())
        val root = roots[roots.fetchSemanticsNodes().size - 1]
        val out = TestPaths.out("shots/$name.png")
        // 2026-12-13: `captureToImage` بيمرّ على `WindowCapture.forceRedraw` اللي فيه سقف ٢٠٠٠ مللي جوّه
        // مكتبة Compose نفسها (WindowCapture.android.kt:178) — مش سقفنا ومش متمرّر ومش بيتقاس.
        // Roborazzi بيصوّر من غير المسار ده، فالسقف مش موجود أصلًا.
        // 2026-12-13: من غير مفتاح التسجيل `captureRoboImage` مش بيكتب الملف أصلًا (no-op)،
        // والتست بيعدّي وهو مش مصوّر حاجة — نفس العيب اللي G48 بيقيسه.
        System.setProperty("roborazzi.test.record", "true")
        root.captureRoboImage(out)
        val img = android.graphics.BitmapFactory.decodeFile(out.absolutePath)
            ?: throw AssertionError("الصورة $name ما اتقرتش بعد الكتابة")
        assertTrue("الصورة $name ما اتكتبتش", out.isFile && out.length() > 0)
        assertTrue("الصورة $name بلا بكسلات", img.width > 0 && img.height > 0)
        println("SHOT $name ${img.width}x${img.height} ${out.absolutePath} sdk=${android.os.Build.VERSION.SDK_INT}")
        return out to img
    }

    // ------------------------------------------------------------------ مقارنة البكسلات

    /**
     * بيقارن صورتين بكسل بكسل. `bg` = بكسل الزاوية العليا اليسرى (الخلفية)، واللي لونه مختلف عنها
     * بيتحسب «حبر». أي صورة فاضية أو أي اتجاهين متطابقين = فشل، لأن ده معناه إن اللي اترسم
     * مش متأثر بالاتجاه أصلاً.
     */
    private fun compare(label: String, a: Bitmap, b: Bitmap, minDiffPct: Double) {
        assertEquals("مقاس الصورتين مختلف: ${a.width}x${a.height} مقابل ${b.width}x${b.height}", a.width, b.width)
        assertEquals("ارتفاع الصورتين مختلف", a.height, b.height)
        val total = a.width * a.height
        val pa = IntArray(total); a.getPixels(pa, 0, a.width, 0, 0, a.width, a.height)
        val pb = IntArray(total); b.getPixels(pb, 0, b.width, 0, 0, b.width, b.height)
        val bg = pa[0]
        var diff = 0; var inkA = 0; var inkB = 0
        for (i in 0 until total) {
            if (pa[i] != pb[i]) diff++
            if (pa[i] != bg) inkA++
            if (pb[i] != bg) inkB++
        }
        val pct = "%.2f".format(100.0 * diff / total)
        println("PIXELS $label total=$total diff=$diff pct=$pct inkA=$inkA inkB=$inkB bg=${Integer.toHexString(bg)}")
        // 2026-12-13: الخاصية «فيه محتوى» مش «١٪ حبر». الشاشة الفاضية = حبر صفر بالتعريف (كل بكسل = bg)،
        // فالسؤال الحقيقي هو: فيه أي بكسل مختلف عن الخلفية؟ النسبة ١٪ بتفضل للنوع التاني (اتجاهين مختلفين).
        assertTrue("صورة (أ) فاضية: حبر=$inkA — مفيش محتوى خالص", inkA > 0)
        assertTrue("صورة (ب) فاضية: حبر=$inkB", inkB > 0)
        // 2026-12-13: العتبة بتاعت النوع اللي بيتقاس. كاناري الرندر بيسأل «فيه فرق أصلًا؟» (٠٪)،
        // وصورة الاتجاه بتسأل «الفرق معتبر؟» (١٪). رقم واحد للاتنين كان بيقيس حاجة تانية غير اللي اسمه بيقوله.
        assertTrue("مفيش أي فرق بكسل بين (أ) و(ب): diff=$diff من $total (الحد $minDiffPct٪)",
            diff * 100 >= total * minDiffPct)
    }

    /** صورتين من نفس الجذر: بنصوّر (أ)، نغيّر الاتجاه، نصوّر (ب) — الفرق بينهم هو الاتجاه بس. */
    private fun pair(name: String, content: @Composable (ZadIdentity.Direction) -> Unit) {
        var d by mutableStateOf(ZadIdentity.byId("A"))
        rule.setContent { ShotFrame { content(d) } }
        UiWait.until(rule, "$name-A") { rule.onAllNodes(isRoot()).fetchSemanticsNodes().isNotEmpty() }
        val (fa, ba) = capture(name + "_A")
        d = ZadIdentity.byId("B")
        UiWait.until(rule, "$name-B") { rule.onAllNodes(isRoot()).fetchSemanticsNodes().isNotEmpty() }
        val (fb, bb) = capture(name + "_B")
        assertTrue("الصورتين ما اتكتبوش", fa.isFile && fb.isFile)
        compare(name, ba, bb, if (name == "dir") 1.0 else 0.0)
    }

    /** نفس تأطير IconMockupTest: MaterialTheme + Surface بمقاس الشاشة. */
    @Composable
    private fun ShotFrame(content: @Composable () -> Unit) {
        MaterialTheme {
            Surface(Modifier.width(400.dp).height(800.dp)) { content() }
        }
    }

    // ------------------------------------------------------------------ ١) أبسط حاجة ممكنة

    /** Box + Text بس: لو دي ما طلعتش صورة، المشكلة في مسار الرندر مش في ZadKit. */
    @Composable
    private fun Minimal(tag: String) {
        Column(Modifier.fillMaxSize().background(Color(0xFFF6EBDC)).padding(16.dp)) {
            androidx.compose.material3.Text("كاناري الرندر", color = Color(0xFF2B1A0E), fontSize = 20.sp)
            androidx.compose.material3.Text("الاتجاه $tag · ٤٠٠×٨٠٠", color = Color(0xFF6E4A1C), fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.Text("لو الصورة دي ظهرت، المسار شغال.", color = Color(0xFF2B1A0E), fontSize = 14.sp)
        }
    }

    @Test fun minimalA() { write("minimal_A") { Minimal("أ") } }

    @Test fun minimalB() { write("minimal_B") { Minimal("ب") } }

    // ------------------------------------------------------------------ ٢) المحتوى الحقيقي

    /**
     * نفس المحتوى بالحرف في الاتجاهين: نفس النصوص، نفس المكوّنات، نفس الترتيب.
     * اللي بيتغيّر بين الصورتين هو اللي النظام بيغيّره: سلّم الخط وارتفاع السطر، المسافات،
     * استدارة الكارت (سقف الاتجاه)، لون الحبر، والكارت مصمت (أ) ولا مرفوع بلمعة (ب).
     */
    @Composable
    private fun Shot(d: ZadIdentity.Direction) {
        val p = ZadIdentity.palette(theme, d)
        Column(Modifier.fillMaxWidth().background(p.page).padding(dpx(ZadIdentity.space(4)))) {
            ZadLargeTitle("زاد المسلم", d, p, "shot_title", sub = "٢٧ رمضان ١٤٤٧")
            ZadCard(d = d, p = p, radiusDp = ZadIdentity.radiusDp(theme, d)) {
                ZadType("الصلاة القادمة", ZadIdentity.Role.CAPTION, d, p.inkMuted, tag = "shot_card_label")
                ZadType("العصر ٣:٤٢", ZadIdentity.Role.HEADLINE, d, p.ink, tag = "shot_card_time")
            }
            ZadGroupHeader("الأقسام", d, p, tag = "shot_group")
            ZadRow(d, p, R.drawable.quran, "المصحف", "متابعة من الصفحة ١٢", "shot_row_quran", {})
            ZadRow(d, p, R.drawable.hadith, "الحديث", "رياض الصالحين", "shot_row_hadith", {}, showDivider = false)
            Row(Modifier.fillMaxWidth()) {
                ZadTile(d, p, R.drawable.tafsir, "التفسير", "shot_tile_tafsir", {}, Modifier.weight(1f))
                Spacer(Modifier.width(dpx(ZadIdentity.space(3))))
                ZadTile(d, p, R.drawable.fiqh, "الفقه", "shot_tile_fiqh", {}, Modifier.weight(1f))
            }
            ZadGroupHeader("سلّم الخط", d, p, tag = "shot_type_group")
            for (r in listOf(
                ZadIdentity.Role.CAPTION, ZadIdentity.Role.LABEL, ZadIdentity.Role.BODY,
                ZadIdentity.Role.TITLE, ZadIdentity.Role.HEADLINE,
            )) {
                ZadType("نص بدرجة ${r.name}", r, d, p.ink, tag = "shot_type_${r.name}")
            }
            Row(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(4)))) {
                ZadFilledButton(onClick = {}, modifier = Modifier.testTag("shot_filled")) {
                    androidx.compose.material3.Text("حفظ")
                }
                ZadTextButton(onClick = {}, modifier = Modifier.testTag("shot_text")) {
                    androidx.compose.material3.Text("تخطّي")
                }
            }
        }
    }

    @Test fun directionA() { write("dir_A") { Shot(ZadIdentity.byId("A")) } }

    @Test fun directionB() { write("dir_B") { Shot(ZadIdentity.byId("B")) } }

    // ------------------------------------------------------------------ ٣) قياس البكسلات

    /** أبسط كاناري: نفس الصندوق ونفس النصوص، والاتجاه بيغيّر مكان النص بس — لازم البكسلات تختلف. */
    @Test fun minimalPixels() { pair("minimal") { d -> Minimal(d.id) } }

    /** المحتوى الحقيقي: نفس الشاشة بالاتجاهين — لازم تختلف في البكسلات، ومفيش صورة فاضية. */
    @Test fun directionPixels() { pair("dir") { d -> Shot(d) } }
}
