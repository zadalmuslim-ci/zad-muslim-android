/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * يثبّت الـ٤١ سمة بالاسم على شكل التنقّل اللي بتعلنه، ويثبّت إن الـ٨ أشكال كلها منفّذة.
 *
 * **القاعدة اللي الملف ده بيحرسها:** السمة بتعلن شكل التنقّل في الجزء التاني من `layout` بعد « · »،
 * و[NavShape.of] بيترجمه. قبل الشغل ده كانت ٣٧ سمة بتعلن ٩ نصوص و٨ أشكال، والمنفّذ واحد. الجدول تحت
 * مكتوب بالاسم مش بالتعداد، فأي تعديل على نص `layout` في سمة بيفشّل التست باسم السمة.
 *
 * الأرقام من الشجرة الحالية (2026-12-13): ٤١ سمة · ٨ أشكال · كل شكل مستخدم (٧/٤/٥/٥/٥/٥/٥/٥).
 */
class NavShapeTest {

    /** السمة ← الشكل، مكتوب بالاسم. */
    private val expected: Map<String, NavShape> = mapOf(
        "مرجان" to NavShape.DOCK_FULL,
        "جمر" to NavShape.DOCK_CENTER,
        "كهرمان" to NavShape.DOCK_ICONS_LINE,
        "دبس" to NavShape.RAIL_RIGHT,
        "ليمون" to NavShape.DRAWER_FAB,
        "طحلب" to NavShape.DOCK_PILL,
        "ربيع" to NavShape.TOP_TABS,
        "سرخس" to NavShape.DOCK_NAMES,
        "يشم" to NavShape.DOCK_FULL,
        "ملاكيت" to NavShape.DOCK_CENTER,
        "تركواز" to NavShape.DOCK_ICONS_LINE,
        "لجّة" to NavShape.RAIL_RIGHT,
        "أفق" to NavShape.DRAWER_FAB,
        "محيط" to NavShape.DOCK_PILL,
        "غدير" to NavShape.TOP_TABS,
        "ليل" to NavShape.DOCK_NAMES,
        "خزامى" to NavShape.DOCK_FULL,
        "ليلك" to NavShape.DOCK_CENTER,
        "زنبق" to NavShape.DOCK_ICONS_LINE,
        "شفق" to NavShape.RAIL_RIGHT,
        "ورد" to NavShape.DRAWER_FAB,
        "جلّنار" to NavShape.DOCK_PILL,
        "فضة" to NavShape.DOCK_NAMES,
        "برونز" to NavShape.DOCK_ICONS_LINE,
        "بلاتين" to NavShape.TOP_TABS,
        "ذهب وردي" to NavShape.DOCK_ICONS_LINE,
        "تيتانيوم" to NavShape.DOCK_FULL,
        "فولاذ" to NavShape.DRAWER_FAB,
        "كروم" to NavShape.DOCK_FULL,
        "نحاس أصفر" to NavShape.DRAWER_FAB,
        "العتيق" to NavShape.DOCK_FULL,
        "مخطوطة" to NavShape.DOCK_NAMES,
        "الحرم" to NavShape.DOCK_CENTER,
        "كسوة" to NavShape.RAIL_RIGHT,
        "النيل" to NavShape.DOCK_PILL,
        "الأزهر" to NavShape.TOP_TABS,
        "مصحف الليل" to NavShape.DOCK_ICONS_LINE,
        // ٤ سمات من Themes41.NEW4 (2026-12-13)
        "الأوقات" to NavShape.DOCK_NAMES,
        "الفسيفساء" to NavShape.TOP_TABS,
        "الرخام والذهب" to NavShape.RAIL_RIGHT,
        "الزجاج" to NavShape.DOCK_PILL,
    )

    @Test fun allFortyOneThemesArePinnedByName() {
        val themes = Themes41.all()
        assertEquals("عدد السمات", 41, themes.size)
        assertEquals("عدد السمات المثبتة بالاسم", 41, expected.size)
        assertEquals("أسماء السمات في الشجرة مش في الجدول", emptyList<String>(),
            themes.map { it.name }.filter { it !in expected })
        val wrong = themes.filter { expected[it.name] != NavShape.of(it.layout) }
        assertEquals("سمات بتعلن شكلاً غير اللي في الجدول", emptyList<String>(), wrong.map { it.name })
    }

    @Test fun everyThemeDeclaresANavPart() {
        val missing = Themes41.all().filter { !it.layout.contains("·") || it.layout.substringAfter("·").isBlank() }
        assertEquals("سمات بلا شكل تنقّل معلن", emptyList<String>(), missing.map { it.name })
    }

    @Test fun allEightShapesAreUsedAndDeclared() {
        val used = Themes41.all().map { NavShape.of(it.layout) }.toSet()
        assertEquals("عدد الأشكال المعلنة", 8, NavShape.values().size)
        assertEquals("أشكال معلنة ومش مستخدمة في أي سمة", emptyList<NavShape>(),
            NavShape.values().filter { it !in used })
        assertEquals("أشكال بتحجز تحت", 5, NavShape.values().count { it.bottomBar })
        assertEquals("أشكال بتحجز عرض", 1, NavShape.values().count { it.endRail })
    }

    @Test fun shapeTableIsPrinted() {
        val table = Themes41.all().joinToString("\n") { "${it.name}\t${NavShape.of(it.layout).name}\t${it.layout}" }
        println("=== ٤١ سمة ← الشكل ===")
        println(table)
        assertTrue(table.lines().size == 41)
    }
}
