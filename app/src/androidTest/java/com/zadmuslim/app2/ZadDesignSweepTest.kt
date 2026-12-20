/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * نظام التصميم نفسه عند الأربع مقاييس والتلات مقاسات، على محاكى حقيقى — من غير أى اعتماد على بيانات التطبيق.
 *
 * ليه ملف تانى غير [ZadLiveSweepTest]: ده بيغطى **كل** تركيبة (٤ × ٣) لأن المقياس والمقاس بيتحكموا من هنا
 * (LocalDensity + صندوق بمقاس ثابت). أما [ZadLiveSweepTest] فبيفتح الشاشات الحقيقية ببياناتها الحقيقية
 * عند مقياس خط الجهاز، فالتغطية بتتكرر ٤ مرات من إعدادات الجهاز (font_scale) وwm size.
 *
 * المكوّنات المقيسة هى اللى كل شاشة بتمرق عليها: الشريط الزجاجى + الدوك + اللوح + قالب القائمة + الزرار الممتلئ.
 */
@RunWith(AndroidJUnit4::class)
class ZadDesignSweepTest {

    @get:Rule val rule = createComposeRule()

    private val scales = listOf(0.85f, 1.0f, 1.3f, 2.0f)
    private val sizes = listOf(DpSize(320.dp, 480.dp), DpSize(412.dp, 915.dp), DpSize(840.dp, 1366.dp))
    private val rows = (1..40).map { Row("سطر رقم ${ar(it)} في قائمة طويلة للقياس", "وصف قصير", "نص التفصيل") }

    private val scale = mutableStateOf(1.0f)
    private val box = mutableStateOf(DpSize(412.dp, 915.dp))
    private val out = ArrayList<String>()

    private fun walk(n: SemanticsNode, acc: MutableList<SemanticsNode>) {
        acc.add(n); n.children.forEach { walk(it, acc) }
    }

    private fun isText(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true

    private fun measure(tag: String): Triple<Int, Int, Int> {
        val all = ArrayList<SemanticsNode>()
        val root = rule.onRoot().fetchSemanticsNode()
        walk(root, all)
        val d = root.layoutInfo.density.density
        val r = root.boundsInRoot
        var clipped = 0; var outside = 0; var small = 0
        for (n in all) {
            val b = n.boundsInRoot; val u = n.unclippedBounds()
            if (isText(n) && (u.height > b.height + 1f || u.width > b.width + 1f)) clipped++
            if (b.right > r.right + 1f || b.bottom > r.bottom + 1f || b.left < r.left - 1f || b.top < r.top - 1f) outside++
            if (n.config.getOrNull(SemanticsActions.OnClick) != null && (b.width / d < 48f || b.height / d < 48f)) small++
        }
        out.add("$tag,${scale.value},${box.value.width.value}x${box.value.height.value},$clipped,$outside,$small")
        return Triple(clipped, outside, small)
    }

    @Test fun theDesignSystemAtFourFontScalesAndThreeScreenSizes() {
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, scale.value),
                LocalLayoutDirection provides LayoutDirection.Rtl,
            ) {
                MaterialTheme(colorScheme = Theme22Material.scheme(Theme22Material.active())) {
                    Box(Modifier.size(box.value)) {
                        androidx.compose.foundation.layout.Column(Modifier.testTag("page")) {
                            ZadGlassTopBar("quran", "سورة الفاتحة", onBack = {})
                            ZadGlassPage {
                                ListTemplate(rows)
                            }
                            ZadFilledButton({}, Modifier.testTag("cta")) { Text("زر تجربة") }
                            ZadGlassDock("quran", onPick = { })
                        }
                    }
                }
            }
        }
        out.add("case,font_scale,size_dp,clipped_text,outside_root,small_touch")
        var total = 0
        for (s in scales) for (z in sizes) {
            scale.value = s; box.value = z
            rule.waitForIdle()
            val (c, o, m) = measure("design")
            println("ZAD_DESIGN scale=$s size=${z.width.value}x${z.height.value} clipped=$c outside=$o small_touch=$m")
            total += c + o + m
            assertEquals("قص نص عند مقياس $s ومقاس $z: $c", 0, c)
            assertEquals("عقد برّه الجذر عند $s / $z: $o", 0, o)
            assertEquals("هدف لمس أقل من ٤٨dp عند $s / $z: $m", 0, m)
        }
        val f = File("build/reports"); f.mkdirs()
        File(f, "zad-design-sweep.csv").writeText(out.joinToString("\n") + "\n")
        println("ZAD_DESIGN_TOTAL violations=$total")
    }

/** 2026-12-11: الحدود غير المقصوصة = الموضع في الجذر + المقاس الكامل (boundsInRoot مقصوصة على الأب). */
private fun SemanticsNode.unclippedBounds(): Rect = Rect(positionInRoot, size.toSize())

}
