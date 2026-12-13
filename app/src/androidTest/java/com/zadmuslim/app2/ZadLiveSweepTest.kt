/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * القياس المرئى على جهاز/محاكى حقيقى — الحاجات اللى مفيش رقم ليها من المصدر.
 *
 * بيفتح كل شاشة مسجّلة من الرئيسية نفسها (مش بيبنى محتوى بالإيد)، وبعد ما الشاشة تستقر بيقيس:
 *  1. القص: عقدة نص حجمها غير المقصوص أكبر من حجمها المرسوم (unclippedBounds > bounds) عند مقياس الخط الحالى.
 *  2. التراكب/الخروج: أى عقدة حدودها برّه جذر الشاشة.
 *  3. اللمس: كل عقدة عليها OnClick وأصغر بُعد ليها أقل من ٤٨dp.
 *  4. RTL: اتجاه التخطيط للجذر لازم Rtl، وزرار «الرئيسية» لازم يكون فى النص اليمين.
 *  5. عطل: وجود تاج screen_body_fallback معناه الشاشة رمت استثناء.
 *
 * مقياس الخط بيتغيّر من إعدادات الجهاز (٤ تشغيلات: ٨٥٪ · ١٠٠٪ · ١٣٠٪ · ٢٠٠٪)، ومقاس الشاشة من
 * `adb shell wm size`. الاختبار بيكتب CSV فى build/reports/zad-live-sweep.csv عشان الـCI يقارن الأرقام.
 *
 * محتاج فى app/build.gradle.kts (مش متعدّل هنا): testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
 * وandroidTestImplementation("androidx.compose.ui:ui-test-junit4") وandroidx.test.ext:junit.
 */
@RunWith(AndroidJUnit4::class)
class ZadLiveSweepTest {

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val rows = ArrayList<String>()
    private var density = 1f
    private var fontScale = 1f
    private var rootW = 0f
    private var rootH = 0f
    private var rootCx = 0f

    private fun walk(n: SemanticsNode, out: MutableList<SemanticsNode>) {
        out.add(n)
        n.children.forEach { walk(it, out) }
    }

    private fun isText(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true

    /** يقيس الشاشة المفتوحة حالياً ويرجّع (قص, خروج, لمس, اتجاه) */
    private fun measure(screen: String) {
        val all = ArrayList<SemanticsNode>()
        walk(rule.onRoot().fetchSemanticsNode(), all)
        var clipped = 0; var out = 0; var small = 0; var clickables = 0
        for (n in all) {
            val b = n.boundsInRoot; val u = n.unclippedBounds()
            if (isText(n) && (u.height > b.height + 1f || u.width > b.width + 1f)) clipped++
            if (b.right > rootW + 1f || b.bottom > rootH + 1f || b.left < -1f || b.top < -1f) out++
            if (n.config.getOrNull(SemanticsActions.OnClick) != null) {
                clickables++
                val w = b.width / density; val h = b.height / density
                if (w < 48f || h < 48f) small++
            }
        }
        val back = rule.onNodeWithTag("back_home").fetchSemanticsNode().boundsInRoot
        val backOnRight = back.left >= rootCx
        val threw = rule.onAllNodesWithTag("screen_body_fallback").fetchSemanticsNodes().isNotEmpty()
        rows.add("$screen,$fontScale,$density,$clipped,$out,$small,$clickables,${if (backOnRight) 1 else 0},${if (threw) 1 else 0}")
    }

    /**
     * 2026-12-11 (طلب محمد: «سكرين شوت لكل شاشة، ولو مش بتفتح تكون صورة الخطأ نفسها»):
     * بترسم الـdecorView الحالية لـPNG في مجلد التطبيق الخارجي، والـworkflow بيسحبها بـadb pull.
     * أي فشل في الرسم بيتكتب SHOT_FAIL في اللوج وما بيسقّطش التست — القياس مش متوقّف على الصورة.
     */
    private fun shot(id: String) {
        try {
            rule.runOnUiThread {
                val v = rule.activity.window.decorView
                if (v.width <= 0 || v.height <= 0) { println("SHOT_SKIP $id (0x0)"); return@runOnUiThread }
                val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
                v.draw(android.graphics.Canvas(bmp))
                val dir = java.io.File(rule.activity.getExternalFilesDir(null), "screens").apply { mkdirs() }
                java.io.FileOutputStream(java.io.File(dir, id + ".png")).use {
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it)
                }
            }
        } catch (e: Throwable) {
            println("SHOT_FAIL $id ${e.javaClass.simpleName}: ${e.message}")
        }
    }

    @Test fun everyRegisteredScreenIsMeasuredOnThisDevice() {
        // 2026-12-13 (عيب مقيس في رن 49052677282 · API 34 · x86_64): الجوب ده طلع
        // `ComposeTimeoutException: Condition still not satisfied after 120000 ms` على السطر ده،
        // فـrow.tsv ما اتكتبش و**صفر صورة** من ١٢٥ شاشة. السبب مش الرئيسية: `am instrument`
        // بيفتح عملية جديدة، و`CorpusImport.skipped` (CorpusImport.kt:72) حالة في الذاكرة مش على
        // القرص، فبترجع false — و`CorpusImport.warmUp` بيحوّل `needed` لـtrue (سطر ٦٢)،
        // و`MainActivity.kt:395` بيعرض `CorpusImportScreen()` بدل الرئيسية. يعني التست كان
        // مستني `home_scroller` على شاشة استيراد. الـworkflow بيدوس «بعدين» بالتاتش قبل السويب،
        // بس ده في عملية تانية وبيتمسح مع أول `am instrument`.
        // الإصلاح: نفس اللي بيعمله المستخدم — لو شاشة الاستيراد ظاهرة، دوس «بعدين»، وبعدين استنى الرئيسية.
        val ready = runCatching {
            rule.waitUntil(timeoutMillis = 30_000) {
                rule.onAllNodesWithTag("home_scroller").fetchSemanticsNodes().isNotEmpty() ||
                    rule.onAllNodesWithTag("import_skip").fetchSemanticsNodes().isNotEmpty() ||
                    rule.onAllNodesWithTag("load_failed").fetchSemanticsNodes().isNotEmpty()
            }
        }.isSuccess
        if (!ready) println("SWEEP_NOT_READY — لا رئيسية ولا شاشة استيراد ولا load_failed في ٣٠ ثانية")
        if (runCatching {
                rule.onAllNodesWithTag("import_skip").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        ) {
            println("SWEEP_SKIPPED_IMPORT")
            rule.onNodeWithTag("import_skip").performClick()
            rule.waitForIdle()
        }
        rule.waitUntil(timeoutMillis = 120_000) {
            rule.onAllNodesWithTag("home_scroller").fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodesWithTag("load_failed").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue("الشاشة الرئيسية ما فتحتش: البيانات مش محمّلة",
            rule.onAllNodesWithTag("home_scroller").fetchSemanticsNodes().isNotEmpty())

        val rootNode = rule.onRoot().fetchSemanticsNode()
        density = rootNode.layoutInfo.density.density
        fontScale = rootNode.layoutInfo.density.fontScale
        rootW = rootNode.boundsInRoot.width; rootH = rootNode.boundsInRoot.height; rootCx = rootW / 2f

        // 2026-12-13 (مقاس على run 49068855985): الجذر بياخد اتجاهه من Configuration بتاع الـActivity
        // (لغة الجهاز)، مش من CompositionLocalProvider. فالتأكيد على الجذر بيفشل على أي محاكي إنجليزي
        // حتى والتطبيق Rtl صح. القياس بقى على عقدة المحتوى اللي جوّه الـprovider.
        val contentNode = rule.onNodeWithTag("home_scroller").fetchSemanticsNode()
        assertEquals("اتجاه التخطيط لازم Rtl لكل التطبيق", LayoutDirection.Rtl, contentNode.layoutInfo.layoutDirection)

        // الفلتر كان بيقرا System.getProperty بس، والـinstrumentation args مش بتوصل كده —
        // فكل تشغيل كان بيلف على كل الشاشات. الاتنين بيتقروا دلوقتي.
        val only = (System.getProperty("zad.screens")
            ?: androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("zad.screens"))
            ?.split(',')?.filter { it.isNotBlank() }
        val defs = Registry.all().filter { only == null || it.id in only }
        shot("00_home")
        rows.add("screen,font_scale,density,clipped_text,outside_root,small_touch,clickables,back_on_right,body_threw")

        for (d in defs) {
            rule.onNodeWithTag("home_scroller").performScrollToNode(hasTestTag("home_" + d.id))
            rule.onNodeWithTag("home_" + d.id).performClick()
            rule.waitForIdle()
            measure(d.id)
            shot(d.id)
            rule.onNodeWithTag("back_home").performClick()
            rule.waitForIdle()
        }

        val out = File("build/reports"); out.mkdirs()
        File(out, "zad-live-sweep.csv").writeText(rows.joinToString("\n") + "\n")

        val bad = rows.drop(1).map { it.split(',') }
        val clipped = bad.sumOf { it[3].toInt() }
        val outside = bad.sumOf { it[4].toInt() }
        val small = bad.sumOf { it[5].toInt() }
        val threw = bad.sumOf { it[8].toInt() }
        val flipped = bad.count { it[7] == "0" }
        println("ZAD_LIVE screens=${defs.size} font_scale=$fontScale clipped=$clipped outside=$outside small_touch=$small threw=$threw back_not_on_right=$flipped")
        assertEquals("نص مقصوص على $clipped عقدة", 0, clipped)
        assertEquals("عقد برّه الجذر: $outside", 0, outside)
        assertEquals("هدف لمس أقل من ٤٨dp: $small", 0, small)
        assertEquals("شاشة رمت استثناء: $threw", 0, threw)
        assertEquals("شاشة مقلوبة (الرجوع مش على اليمين): $flipped", 0, flipped)
    }

/** 2026-12-11: الحدود غير المقصوصة = الموضع في الجذر + المقاس الكامل (boundsInRoot مقصوصة على الأب). */
private fun SemanticsNode.unclippedBounds(): Rect = Rect(positionInRoot, size.toSize())

}
