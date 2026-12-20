/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.graphics.Typeface
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * تحقق على جهاز: عدد الأسطر الفعلي للصفحات الحاكمة، وأوسع سطر كنسبة من عرض الكتلة.
 * بيقيس بنفس الخط ونفس MushafFlow.layoutFixed ونفس MushafFlow.SIZE_RATIO اللي الشاشة بتستخدمهم،
 * من غير أي واجهة: TextMeasurer مباشرة على نفس الـFontFamilyResolver.
 *
 * سبب اختيار الصفحات: ١٩ (أول صفحة احتياطي عند النسبة القديمة ٠٫٠٤٣٧)، ٥٦٥ و٥٨٥ (الحاكمين)،
 * ٣٤٢ (سورة بتبدأ في أول الصفحة بسطر بسملة بدون شريط).
 */
class MushafPageLinesTest {

    private val pages = intArrayOf(19, 342, 565, 585)

    @Test
    fun governingPagesHave15Lines() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val surahs = loadQuran(ctx.assets.open("quran.js").bufferedReader().use { it.readText() })
        val typeface = Typeface.createFromAsset(ctx.assets, "fonts/KFGQPCUthmanicScriptHAFS.ttf")
        val density = Density(ctx.resources.displayMetrics.density)
        val measurer = TextMeasurer(
            defaultFontFamilyResolver = createFontFamilyResolver(ctx),
            defaultDensity = density,
            defaultLayoutDirection = LayoutDirection.Rtl,
        )
        // عرض الكتلة بالبكسل: النسبة هي اللي بتحدد التخطيط، فأي عرض كافٍ — نستخدم ١٠٠٠بك.
        val blockPx = 1000f
        val style = TextStyle(
            fontFamily = FontFamily(typeface),
            fontSize = with(density) { (blockPx * MushafFlow.SIZE_RATIO).toSp() },
        )
        MushafMap.ensure(ctx)
        val report = StringBuilder()
        report.append("SIZE_RATIO=").append(MushafFlow.SIZE_RATIO).append('\n')
        for (p in pages) {
            val verses = MushafMap.page(p).map { r ->
                PageAyah(r.surah, r.ayah, surahs.getValue(r.surah)[r.ayah - 1])
            }
            val lines = MushafFlow.layoutFixed(verses, blockPx) { text ->
                measurer.measure(text, style).size.width.toFloat()
            }
            val widest = lines.maxOfOrNull { measurer.measure(it.text, style).size.width } ?: 0
            val pct = String.format("%.1f", 100f * widest / blockPx)
            report.append("page ").append(p)
                .append(" lines=").append(lines.size)
                .append(" widest=").append(pct).append('%')
                .append(" first=").append(lines.firstOrNull()?.text?.take(30))
                .append('\n')
            assertEquals("page $p لازم ١٥ سطر", 15, lines.size)
        }
        println(report)
        android.util.Log.i("MushafPageLines", report.toString())
    }

    /** quran.js: تعليق في الأول، ثم مصفوفة JSON صحيحة تنتهي بفاصلة منقوطة. */
    private fun loadQuran(raw: String): Map<Int, List<String>> {
        val start = raw.indexOf('[', raw.indexOf("*/"))
        val json = raw.substring(start).trim().removeSuffix(";")
        val arr = JSONArray(json)
        val out = HashMap<Int, List<String>>(128)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val v = o.getJSONArray("v")
            out[o.getInt("n")] = (0 until v.length()).map { v.getString(it) }
        }
        return out
    }
}
