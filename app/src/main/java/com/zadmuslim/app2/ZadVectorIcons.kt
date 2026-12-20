/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser

/**
 * أيقونات زاد — vector مش PNG.
 *
 * **ليه الملف ده موجود:** أيقونات الشجرة كانت PNG بأحجام وسماكات من مكتبات مختلفة، فمستحيل تتوحّد.
 * هنا كل أيقونة `ImageVector` واحدة، **مسار واحد** (نص SVG واحد لكل أيقونة، وكل فروعه جوّاه)،
 * **سماكة واحدة** ([DesignTokens.ICON_STROKE_DP]) على **شبكة ٢٤** ([DesignTokens.ICON_GRID_DP])،
 * وطرف/زاوية مستديرة. كل إحداثي بين ٢ و٢٢ (مربّع الحماية)، وبوابة G115 بتمنع أي PNG جديد كأيقونة
 * وبتقيس الشبكة والسماكة من النصوص دي.
 *
 * **اللون مش هنا:** الرسم أسود، واللون بيجي من `Icon(tint = …)`. أيقونة بلونين مش أيقونة.
 * الإحداثيات بأرقام الشبكة (٠..٢٤) — مفيش dp هنا، لأن المتجه بيتقاس بالشبكة مش بالشاشة.
 */
enum class VIcon {
    HOME, MUSHAF, LIBRARY, SEARCH, BOOKMARK, SETTINGS, QIBLA,
    CALENDAR, CLOCK, BELL, HEART, CHEVRON, BACK, MOON, AZKAR, INFO, PLUS, SHARE,
    READING, DATA,
}

/** خرزة: دايرة صغيرة بقوسين — نفس نمط الدواير في كل الأيقونات. */
private fun bead(cx: Float, cy: Float): String =
    "M" + (cx - 0.9f) + " " + cy + " A0.9 0.9 0 1 0 " + (cx + 0.9f) + " " + cy +
        " A0.9 0.9 0 1 0 " + (cx - 0.9f) + " " + cy + " Z "

object ZadVectors {

    /**
     * المسار الواحد لكل أيقونة. الرموز: M/C/L/A/Z بس، بلا تعبئة (fill) وبلا transform.
     * الدواير كلها قوسين ١٨٠° بنفس النمط: `A r r 0 1 0 x y  A r r 0 1 0 x y`.
     */
    fun pathOf(kind: VIcon): String = when (kind) {
        VIcon.HOME ->
            "M3.5 11.2 L12 4.2 L20.5 11.2 M5.8 9.8 L5.8 19.8 L18.2 19.8 L18.2 9.8 " +
                "M10 19.8 L10 14.4 L14 14.4 L14 19.8"
        VIcon.MUSHAF ->
            "M12 6.8 C9.6 5 6.4 4.6 3.4 5.4 L3.4 18 C6.4 17.2 9.6 17.6 12 19.4 " +
                "C14.4 17.6 17.6 17.2 20.6 18 L20.6 5.4 C17.6 4.6 14.4 5 12 6.8 Z M12 6.8 L12 19.4"
        VIcon.LIBRARY ->
            "M4.4 6.8 L4.4 19.6 L8 19.6 L8 6.8 Z M8.8 6.8 L8.8 19.6 L12.4 19.6 L12.4 6.8 Z " +
                "M14 6.6 L17.6 5.6 L20 18.6 L16.4 19.6 Z M3.2 21 L20.8 21"
        VIcon.SEARCH ->
            "M4.4 10.6 A6.2 6.2 0 1 0 16.8 10.6 A6.2 6.2 0 1 0 4.4 10.6 Z M15.2 15.2 L20 20"
        VIcon.BOOKMARK ->
            "M6.6 4.4 L17.4 4.4 L17.4 20 L12 16.2 L6.6 20 Z"
        VIcon.SETTINGS ->
            "M3.6 7.4 L20.4 7.4 M7 7.4 A2 2 0 1 0 11 7.4 A2 2 0 1 0 7 7.4 Z " +
                "M3.6 12 L20.4 12 M13.2 12 A2 2 0 1 0 17.2 12 A2 2 0 1 0 13.2 12 Z " +
                "M3.6 16.6 L20.4 16.6 M5.6 16.6 A2 2 0 1 0 9.6 16.6 A2 2 0 1 0 5.6 16.6 Z"
        VIcon.QIBLA ->
            "M3.6 12 A8.4 8.4 0 1 0 20.4 12 A8.4 8.4 0 1 0 3.6 12 Z " +
                "M12 5.6 L14.6 13.2 L12 11.6 L9.4 13.2 Z"
        VIcon.CALENDAR ->
            "M6.4 6.4 L17.6 6.4 A2.4 2.4 0 0 1 20 8.8 L20 17.6 A2.4 2.4 0 0 1 17.6 20 " +
                "L6.4 20 A2.4 2.4 0 0 1 4 17.6 L4 8.8 A2.4 2.4 0 0 1 6.4 6.4 Z " +
                "M8.6 3.8 L8.6 7.4 M15.4 3.8 L15.4 7.4 M4 10.8 L20 10.8"
        VIcon.CLOCK ->
            "M3.6 12 A8.4 8.4 0 1 0 20.4 12 A8.4 8.4 0 1 0 3.6 12 Z M12 7.4 L12 12.2 L15.6 14.2"
        VIcon.BELL ->
            "M12 4.4 C8.8 4.4 6.6 6.9 6.6 10.2 L6.6 13.6 L4.8 16.6 L19.2 16.6 L17.4 13.6 " +
                "L17.4 10.2 C17.4 6.9 15.2 4.4 12 4.4 Z " +
                "M9.8 19.2 C10.2 20.2 11 20.8 12 20.8 C13 20.8 13.8 20.2 14.2 19.2"
        VIcon.HEART ->
            "M12 19.6 C12 19.6 4.4 15 4.4 9.8 C4.4 7 6.5 4.9 9.2 4.9 C10.7 4.9 11.6 5.6 12 6.4 " +
                "C12.4 5.6 13.3 4.9 14.8 4.9 C17.5 4.9 19.6 7 19.6 9.8 C19.6 15 12 19.6 12 19.6 Z"
        // في واجهة عربية (RTL) السهم اللي بيفتح جوّه بيشاور شمال، والرجوع بيشاور يمين.
        VIcon.CHEVRON ->
            "M14.4 5.6 L8 12 L14.4 18.4"
        VIcon.BACK ->
            "M9.6 5.6 L16 12 L9.6 18.4"
        VIcon.MOON ->
            "M15.6 4.6 A7.6 7.6 0 1 0 15.6 19.4 A9.4 9.4 0 0 1 15.6 4.6 Z"
        // سبحة: خمس خرزات على خيط دائري + خيط نازل بخرزة. مش عدسة (العدسة للبحث بس).
        VIcon.AZKAR ->
            bead(12f, 4.1f) + bead(17.54f, 7.3f) + bead(17.54f, 13.7f) + bead(6.46f, 13.7f) +
                bead(6.46f, 7.3f) + "M12 17.2 L12 20.0 " + bead(12f, 21.0f)
        VIcon.INFO ->
            "M3.6 12 A8.4 8.4 0 1 0 20.4 12 A8.4 8.4 0 1 0 3.6 12 Z M12 11.2 L12 16.6 " +
                "M11.1 7.8 A0.9 0.9 0 1 0 12.9 7.8 A0.9 0.9 0 1 0 11.1 7.8 Z"
        VIcon.PLUS ->
            "M12 5.4 L12 18.6 M5.4 12 L18.6 12"
        // «صفحة فيها سطور» — قسم طرق القراءة. مش كتاب مفتوح (ده المصحف) ومش رفوف (دي المكتبة).
        VIcon.READING ->
            "M6.8 4.4 L17.2 4.4 A2.4 2.4 0 0 1 19.6 6.8 L19.6 19.6 L6.8 19.6 " +
                "A2.4 2.4 0 0 1 4.4 17.2 L4.4 6.8 A2.4 2.4 0 0 1 6.8 4.4 Z " +
                "M8.6 9.2 L15.4 9.2 M8.6 12.4 L15.4 12.4 M8.6 15.6 L12.4 15.6"
        // «صندوق بحزمة» — البيانات والحزمة.
        VIcon.DATA ->
            "M5.4 8.2 L18.6 8.2 A1.6 1.6 0 0 1 20.2 9.8 L20.2 18.4 A1.6 1.6 0 0 1 18.6 20 " +
                "L5.4 20 A1.6 1.6 0 0 1 3.8 18.4 L3.8 9.8 A1.6 1.6 0 0 1 5.4 8.2 Z " +
                "M4.4 8.2 L6.2 5.2 L17.8 5.2 L19.6 8.2 M10.2 13.6 L13.8 13.6"
        VIcon.SHARE ->
            "M8.4 10.6 L5.4 10.6 L5.4 20 L18.6 20 L18.6 10.6 L15.6 10.6 " +
                "M12 14.6 L12 4.6 M9 7.6 L12 4.6 L15 7.6"
    }

    private val cache = HashMap<VIcon, ImageVector>()

    /** نفس المتجه بيرجع في كل نداء — الرسم بيتبني مرة، والـImageVector ثابت. */
    fun of(kind: VIcon): ImageVector = cache.getOrPut(kind) { build(kind) }

    /** كل الأيقونات — البوابة والتست بيلفّوا عليها بدل ما يكتبوا قائمة تانية. */
    fun all(): List<VIcon> = VIcon.values().toList()

    private fun build(kind: VIcon): ImageVector {
        val grid = DesignTokens.ICON_GRID_DP.toFloat()
        return ImageVector.Builder(
            name = "zad_" + kind.name.lowercase(),
            defaultWidth = dpx(grid),
            defaultHeight = dpx(grid),
            viewportWidth = grid,
            viewportHeight = grid,
        ).addPath(
            pathData = PathParser().parsePathString(pathOf(kind)).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = DesignTokens.ICON_STROKE_DP,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }
}
