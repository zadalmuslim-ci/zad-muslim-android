/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * أيقونات v2 — شبكة ٢٤ واحدة، سماكة ١٫٩، أطراف مستديرة، بلا تعبئة، لون واحد لكل أيقونة
 * (DESIGN_V2.md §٥). مش drawable: الرسم هندسة هنا، فالسمك والشبكة بيتقاسوا بالكود مش بالعين.
 *
 * ليه مرسومة في Compose؟ لأن الأيقونات المشحونة drawable بـstroke من مكتبات مختلفة، ومستحيل تتوحّد
 * سماكتها من غير ما تتعاد رسمها. هنا كل مسار مرسوم على شبكة ٢٤ بإحداثيات مكتوبة، فالبوابة بتتحقق من
 * الشبكة والسماكة والطرف، وأي أيقونة بتعدي حد ٢..٢٢ بترسب.
 *
 * اللون: [Color] واحد بيتحدد من الدور — نعناعي للحالة العادية، وذهبي-٢ لما تكون نشطة.
 */
@Composable
fun IconV2(
    kind: V2Icon,
    tint: Color,
    /**
     * وصف عربي **لوظيفة الزرار** مش لشكل الأيقونة («افتح الإعدادات» مش «ترس»).
     * إلزامي بلا قيمة افتراضية: وضع المكفوفين في التطبيق، وأيقونة بلا وصف = زرار أعمى.
     */
    desc: String,
    modifier: Modifier = Modifier,
    sizeDp: Int = V2.Icon.SIZE_DP,
) {
    require(desc.isNotBlank()) { "أيقونة بلا وصف — الوضع الأعمى مكسور" }
    Canvas(
        modifier
            .size(dpx(sizeDp.toFloat()))
            .semantics { contentDescription = desc }
    ) { drawIconV2(kind, tint) }
}

/** الرسم نفسه، منفصل عن الـComposable عشان يتقاس في تست على DrawScope بلا شاشة. */
fun DrawScope.drawIconV2(kind: V2Icon, tint: Color) {
    val u = size.minDimension / V2.Icon.GRID.toFloat()
    val w = V2.Icon.STROKE * u
    val stroke = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(tint, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), strokeWidth = w, cap = StrokeCap.Round)

    fun circle(cx: Float, cy: Float, r: Float) =
        drawCircle(tint, r * u, Offset(cx * u, cy * u), style = stroke)

    fun dot(cx: Float, cy: Float, r: Float) =
        drawCircle(tint, r * u, Offset(cx * u, cy * u))

    fun roundRect(l: Float, t: Float, r: Float, b: Float, rad: Float) =
        drawRoundRect(
            tint,
            Offset(l * u, t * u),
            Size((r - l) * u, (b - t) * u),
            CornerRadius(rad * u),
            style = stroke,
        )

    fun poly(closed: Boolean = false, vararg xy: Float) {
        val p = Path()
        p.moveTo(xy[0] * u, xy[1] * u)
        var i = 2
        while (i + 1 < xy.size) {
            p.lineTo(xy[i] * u, xy[i + 1] * u)
            i += 2
        }
        if (closed) p.close()
        drawPath(p, tint, style = stroke)
    }

    fun curve(build: Path.(Float) -> Unit) {
        val p = Path()
        p.build(u)
        drawPath(p, tint, style = stroke)
    }

    when (kind) {
        // بيت: سقف مائل + جسم + باب
        V2Icon.HOME -> {
            poly(false, 3.5f, 11.2f, 12f, 3.5f, 20.5f, 11.2f)
            poly(false, 5.6f, 9.6f, 5.6f, 20.2f, 18.4f, 20.2f, 18.4f, 9.6f)
            poly(false, 10f, 20.2f, 10f, 14.6f, 14f, 14.6f, 14f, 20.2f)
        }
        // مصحف مفتوح: كعبان + خط الوسط
        V2Icon.MUSHAF -> {
            curve {
                moveTo(12f * it, 6.2f * it)
                cubicTo(9.9f * it, 4.7f * it, 7f * it, 4.3f * it, 4.2f * it, 5.1f * it)
                lineTo(4.2f * it, 18.7f * it)
                cubicTo(7f * it, 17.9f * it, 9.9f * it, 18.3f * it, 12f * it, 19.8f * it)
                cubicTo(14.1f * it, 18.3f * it, 17f * it, 17.9f * it, 19.8f * it, 18.7f * it)
                lineTo(19.8f * it, 5.1f * it)
                cubicTo(17f * it, 4.3f * it, 14.1f * it, 4.7f * it, 12f * it, 6.2f * it)
                close()
            }
            line(12f, 6.2f, 12f, 19.8f)
        }
        // أذكار: نجمة ثمانية
        V2Icon.AZKAR -> poly(
            true,
            12f, 3.2f, 13.9f, 8.6f, 20.2f, 7.6f, 15.6f, 12f, 20.2f, 16.4f,
            13.9f, 15.4f, 12f, 20.8f, 10.1f, 15.4f, 3.8f, 16.4f, 8.4f, 12f, 3.8f, 7.6f, 10.1f, 8.6f,
        )
        // بحث
        V2Icon.SEARCH -> {
            circle(10.8f, 10.8f, 6.2f)
            line(15.4f, 15.4f, 20.4f, 20.4f)
        }
        // علامة مرجع
        V2Icon.BOOKMARK -> poly(true, 6.8f, 4f, 17.2f, 4f, 17.2f, 20f, 12f, 15.8f, 6.8f, 20f)
        // إعدادات: تلاتة أشرطة بمقابض — الترس المرسوم بخطوط بيبان شمس، والمقابض أوضح على ٢٤
        // إعدادات: تلات شرائح والمقبض بيقطعها (لو الشرطة عدّت من نص الدايرة بتطلع كتلة)
        V2Icon.SETTINGS -> {
            line(4.4f, 7.4f, 6.25f, 7.4f)
            line(12.55f, 7.4f, 19.6f, 7.4f)
            circle(9.4f, 7.4f, 2.2f)
            line(4.4f, 12f, 12.05f, 12f)
            line(18.35f, 12f, 19.6f, 12f)
            circle(15.2f, 12f, 2.2f)
            line(4.4f, 16.6f, 5.05f, 16.6f)
            line(11.35f, 16.6f, 19.6f, 16.6f)
            circle(8.2f, 16.6f, 2.2f)
        }
        // أدوات: شبكة ٢×٢
        V2Icon.TOOLS -> {
            roundRect(4f, 4f, 10.6f, 10.6f, 2.4f)
            roundRect(13.4f, 4f, 20f, 10.6f, 2.4f)
            roundRect(4f, 13.4f, 10.6f, 20f, 2.4f)
            roundRect(13.4f, 13.4f, 20f, 20f, 2.4f)
        }
        // كتب: تلات كعوب على رف
        V2Icon.BOOKS -> {
            line(5.6f, 6f, 5.6f, 19f)
            line(12f, 4.6f, 12f, 19f)
            line(18.4f, 6f, 18.4f, 19f)
            line(4.2f, 19f, 19.8f, 19f)
        }
        // قبلة: بوصلة وإبرة
        V2Icon.QIBLA -> {
            circle(12f, 12f, 8.6f)
            poly(true, 12f, 6.4f, 15.2f, 14.2f, 12f, 12.2f, 8.8f, 14.2f)
        }
        // تقويم
        V2Icon.CALENDAR -> {
            roundRect(4f, 6.2f, 20f, 20f, 2.6f)
            line(8.4f, 3.6f, 8.4f, 7.6f)
            line(15.6f, 3.6f, 15.6f, 7.6f)
            line(4f, 10.6f, 20f, 10.6f)
        }
        // ساعة
        V2Icon.CLOCK -> {
            circle(12f, 12f, 8.6f)
            line(12f, 7.4f, 12f, 12.4f)
            line(12f, 12.4f, 15.4f, 14.4f)
        }
        // جرس
        V2Icon.BELL -> {
            curve {
                moveTo(12f * it, 4f * it)
                cubicTo(8.9f * it, 4f * it, 7.2f * it, 6.3f * it, 7.2f * it, 9.4f * it)
                lineTo(7.2f * it, 13f * it)
                lineTo(5.4f * it, 16.6f * it)
                lineTo(18.6f * it, 16.6f * it)
                lineTo(16.8f * it, 13f * it)
                lineTo(16.8f * it, 9.4f * it)
                cubicTo(16.8f * it, 6.3f * it, 15.1f * it, 4f * it, 12f * it, 4f * it)
                close()
            }
            curve {
                moveTo(10.3f * it, 19f * it)
                cubicTo(10.7f * it, 20.2f * it, 11.3f * it, 20.8f * it, 12f * it, 20.8f * it)
                cubicTo(12.7f * it, 20.8f * it, 13.3f * it, 20.2f * it, 13.7f * it, 19f * it)
            }
        }
        // قلب
        V2Icon.HEART -> curve {
            moveTo(12f * it, 20f * it)
            cubicTo(12f * it, 20f * it, 4f * it, 15.2f * it, 4f * it, 9.8f * it)
            cubicTo(4f * it, 7.1f * it, 6f * it, 5.2f * it, 8.4f * it, 5.2f * it)
            cubicTo(10f * it, 5.2f * it, 11.3f * it, 6f * it, 12f * it, 7.2f * it)
            cubicTo(12.7f * it, 6f * it, 14f * it, 5.2f * it, 15.6f * it, 5.2f * it)
            cubicTo(18f * it, 5.2f * it, 20f * it, 7.1f * it, 20f * it, 9.8f * it)
            cubicTo(20f * it, 15.2f * it, 12f * it, 20f * it, 12f * it, 20f * it)
            close()
        }
        // معلومة
        V2Icon.INFO -> {
            circle(12f, 12f, 8.6f)
            line(12f, 11f, 12f, 16.4f)
            dot(12f, 8.1f, 1.05f * u)
        }
        // سهم لليسار (اتجاه القراءة في واجهة عربية)
        V2Icon.CHEVRON -> poly(false, 14.4f, 6.8f, 9.4f, 12f, 14.4f, 17.2f)
        // ساعة أذان: هلال
        V2Icon.MOON -> curve {
            moveTo(15.4f * it, 4.4f * it)
            cubicTo(9.6f * it, 5.6f * it, 6.4f * it, 11.6f * it, 9.4f * it, 16.6f * it)
            cubicTo(11.4f * it, 19.9f * it, 15.6f * it, 20.6f * it, 18.6f * it, 18.6f * it)
            cubicTo(12.4f * it, 17.9f * it, 9.4f * it, 10.6f * it, 15.4f * it, 4.4f * it)
            close()
        }
    }
}

/**
 * أيقونة القسم: كل معنى له أيقونة واحدة من المجموعة، ومفيش قسم بيرسم شكل من عنده.
 * الأقسام اللي مش في الخريطة بترجع null، والشاشة بتقرر بديل معلن (مش شريحة بحرف).
 */
enum class V2Icon {
    HOME, MUSHAF, AZKAR, SEARCH, BOOKMARK, SETTINGS, TOOLS, BOOKS, QIBLA, CALENDAR, CLOCK, BELL, HEART, INFO, CHEVRON, MOON;

    companion object {
        fun forSection(id: String): V2Icon? = when (id) {
            "home" -> HOME
            "quran", "surah", "mushaf", "surahSearch", "juzMap", "qTour", "bookmarks", "textStats" -> MUSHAF
            "azkar", "hisn", "duaJami", "tasbih" -> AZKAR
            "settings", "about", "selfcheck" -> SETTINGS
            "tools", "calc", "datecalc", "emergency" -> TOOLS
            "library", "bukhari", "muslim", "tirmidhi", "abudawud", "nasai", "ibnmajah", "malik",
            "darimi", "ibnhibban", "ibnkhuzaymah", "adabmufrad", "riyad", "tafsirJalalayn",
            "tafsirBaghawi", "tafsirSadi", "seerah", "bidaya", "ulum" -> BOOKS
            "qibla" -> QIBLA
            "calendars", "occasions", "jumua", "hijri" -> CALENDAR
            "prayer", "muezzin" -> CLOCK
            "hisnAlMuslim" -> BELL
            "wisdom", "asma", "tazkiya" -> HEART
            "search", "wikt120" -> SEARCH
            else -> null
        }
    }
}
