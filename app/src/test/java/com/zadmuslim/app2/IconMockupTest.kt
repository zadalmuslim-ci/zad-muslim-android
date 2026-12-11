/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Mockup only (test source, not in the build): before/after of a depth icon on real screens with real data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconMockupTest {
    companion object { @org.junit.BeforeClass @JvmStatic fun noBackground() { Startup.auto = false } }
    @get:Rule val rule = createComposeRule()

    @Composable fun Icon3D(label: String, hue: Color) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = CornerRadius(14.dp.toPx())
                // soft contact shadow (depth)
                drawRoundRect(Color.Black.copy(alpha = 0.22f), topLeft = Offset(2.dp.toPx(), 5.dp.toPx()), size = Size(size.width - 4.dp.toPx(), size.height - 6.dp.toPx()), cornerRadius = r)
                // lower body edge (thickness)
                drawRoundRect(hue.copy(red = hue.red * 0.55f, green = hue.green * 0.55f, blue = hue.blue * 0.55f), topLeft = Offset(0f, 3.dp.toPx()), size = Size(size.width, size.height - 3.dp.toPx()), cornerRadius = r)
                // top face with gradient
                drawRoundRect(Brush.verticalGradient(listOf(hue.copy(red = minOf(1f, hue.red * 1.35f + .1f), green = minOf(1f, hue.green * 1.35f + .1f), blue = minOf(1f, hue.blue * 1.35f + .1f)), hue)), size = Size(size.width, size.height - 5.dp.toPx()), cornerRadius = r)
                // glossy highlight
                drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)), topLeft = Offset(4.dp.toPx(), 2.dp.toPx()), size = Size(size.width - 8.dp.toPx(), (size.height - 5.dp.toPx()) / 2f), cornerRadius = CornerRadius(10.dp.toPx()))
            }
            Text(label.take(1), color = Color.White, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 4.dp))
        }
    }
    private val hues = listOf(Color(0xFF1B7F5C), Color(0xFF2F6DB5), Color(0xFFB5762F), Color(0xFF8A4DB0), Color(0xFFB04D5E))

    @Composable fun Screen(title: String, rows: List<Pair<String, String?>>, icons: Boolean) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            MaterialTheme { Surface(Modifier.width(400.dp).height(800.dp)) { Column {
                Text(title, Modifier.padding(16.dp), style = MaterialTheme.typography.headlineSmall)
                LazyColumn { items(rows.size, key = { it }) { i -> val r = rows[i]
                    ListItem(headlineContent = { Text(r.first) }, supportingContent = r.second?.let { { Text(it, maxLines = 1) } },
                        leadingContent = if (icons) { { Icon3D(r.first, hues[i % hues.size]) } } else null) } }
            } } }
        }
    }
    private fun waitData() { Robolectric.buildActivity(MainActivity::class.java).setup(); val t0 = System.currentTimeMillis(); while (!Data.ready.value && !Data.loadFailed.value && System.currentTimeMillis() - t0 < 10000) Thread.sleep(50) }
    private fun shot(name: String, title: String, rows: List<Pair<String, String?>>, icons: Boolean) {
        rule.setContent { Screen(title, rows, icons) }
        rule.waitForIdle()
        val img = rule.onAllNodes(androidx.compose.ui.test.isRoot()).let { n -> n[n.fetchSemanticsNodes().size - 1] }.captureToImage().asAndroidBitmap()
        File(TestPaths.ref("mock").path).mkdirs()
        val out = TestPaths.out("mock/$name.png")
        out.outputStream().use { img.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        org.junit.Assert.assertTrue("mockup $name was not written", out.isFile && out.length() > 0)
        org.junit.Assert.assertTrue("mockup $name has no pixels", img.width > 0 && img.height > 0)
        PixelProof.assertHasInk(img, "mockup $name")
    }
    @Test fun render() {
        waitData()
        val home = Registry.all().take(25).map { it.title to null as String? }.take(9)
        val asma = Data.asma.take(9).mapIndexed { i, x -> x as Map<*, *>; "${i + 1}. ${x["n"]}" to ("" + x["m"]).take(40) as String? }
        val azk = (Data.azkar["order"] as List<*>).take(9).map { (it as String) to null as String? }
        for (ic in listOf(false, true)) {
            val s = if (ic) "after" else "before"
            shot("home_$s", "الرئيسية", home, ic)
        }
    }
}
