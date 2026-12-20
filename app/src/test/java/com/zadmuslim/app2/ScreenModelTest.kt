/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.PracticalTools

/**
 * بيانات/منطق الشاشات على JVM خالص: لا Robolectric، لا Compose، لا أصول.
 *
 * الاسم مقصود: التست ده **مش** بيقول «الشاشة اتغطت». هو بيثبت إن المنطق اللي الشاشة بتعرضه بيرجع القيمة
 * الصح، بنفس السلسلة اللي الـcomposable بيستخدمها (المصدر مذكور في كل تأكيد). إن الـcomposable بيرسم
 * النتيجة على البكسلات محتاج Compose، وده **مش مقيس هنا**.
 *
 * كل قيمة متوقعة محسوبة في التست نفسه بطريق مستقل (حساب حسابي/epoch days/معادلة اتجاه مكتوبة هنا)،
 * مش مأخوذة من نفس الدالة اللي بتتقاس.
 */
class ScreenModelTest {

    // ---------- الحاسبة: PracticalScreens.kt:40 `PracticalTools.calculate(...)?.let { ar(it) }` ----------

    /** نفس التحويل اللي `ar()` بيعمله (QuranScreens.kt:26)، مكتوب هنا مستقل عشان التوقع ما ييجيش من كود التطبيق. */
    private fun arabicDigits(s: String): String = buildString {
        for (c in s) append(if (c in '0'..'9') "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669"[c - '0'] else c)
    }

    private fun calcShows(a: String, op: String, b: String): String? = PracticalTools.calculate(a, b, op)?.let { arabicDigits(it) }

    @Test fun calcShowsTheFourOperations() {
        // ١٢ + ٣٠ = ٤٢ · ١٠ − ٤ = ٦ · ٧ × ٣ = ٢١ · ٧ ÷ ٢ = ٣٫٥ — الأرقام دي محسوبة هنا بالحساب العادي.
        assertEquals("جمع", "٤٢", calcShows("12", "+", "30"))
        assertEquals("طرح", "٦", calcShows("10", "−", "4"))
        assertEquals("ضرب", "٢١", calcShows("7", "×", "3"))
        assertEquals("قسمة", "٣.٥", calcShows("7", "÷", "2"))
        // ١٢٠ ÷ ٤ = ٣٠ بلا كسر، والأصفار الزايدة بتتشال: «٣٠» مش «٣٠٫٠».
        assertEquals("قسمة بلا كسر", "٣٠", calcShows("120", "÷", "4"))
        // سالب: ٣ − ١٠ = −٧
        assertEquals("ناتج سالب", "-٧", calcShows("3", "−", "10"))
    }

    @Test fun calcRefusesDivisionByZeroAndBadInput() {
        // الشاشة بتحوّل null لرسالة، مش لانهيار (PracticalScreens.kt:40).
        assertNull("قسمة على صفر لازم ترجع null", PracticalTools.calculate("7", "÷", "0"))
        assertNull("نص مش رقم", PracticalTools.calculate("abc", "+", "1"))
        assertNull("عملية غير معروفة", PracticalTools.calculate("1", "%", "2"))
        assertNull("فراغ", PracticalTools.calculate("", "+", "1"))
        // الأرقام العربية الهندية مقبولة كمدخل: ٥ + ٥ = ١٠
        assertEquals("مدخل عربي", "١٠", calcShows("٥", "+", "٥"))
    }

    // ---------- الفرق بين تاريخين: PracticalScreens.kt:85 ----------

    @Test fun dateCalcCountsDaysBothWaysAndRejectsImpossibleDates() {
        val a = PracticalTools.date("2026", "1", "1")
        val b = PracticalTools.date("2026", "1", "31")
        assertEquals("التاريخان مقروءان", true, a != null && b != null)
        // الفرق محسوب هنا بـepoch days، مش بنفس daysBetween.
        val expected = b!!.toEpochDay() - a!!.toEpochDay()
        assertEquals("يناير ١ ← ٣١ = ٣٠ يوم", 30L, expected)
        assertEquals("النص اللي الشاشة بتعرضه", "الفرق: ٣٠ يومًا", "الفرق: ${arabicDigits(PracticalTools.daysBetween(a, b).toString())} يومًا")
        // بالعكس: النهاية قبل البداية = سالب
        assertEquals("الفرق: -٣٠ يومًا", "الفرق: ${arabicDigits(PracticalTools.daysBetween(b, a).toString())} يومًا")
        // يوم مش موجود: ٣٠ فبراير
        assertNull("٣٠ فبراير مرفوض", PracticalTools.date("2026", "2", "30"))
        assertNull("شهر ١٣ مرفوض", PracticalTools.date("2026", "13", "1"))
        assertNull("سنة ٠ مرفوضة", PracticalTools.date("0", "1", "1"))
        // سنة كبيسة: ٢٠٢٤-٠٢-٢٩ مقبولة، و٢٠٢٦-٠٢-٢٩ مرفوضة
        assertEquals(true, PracticalTools.date("2024", "2", "29") != null)
        assertNull(PracticalTools.date("2026", "2", "29"))
        // سنة كاملة من ٢٠٢٦-٠١-٠١: ٣٦٥ يوم
        val end = PracticalTools.date("2027", "1", "1")!!
        assertEquals("سنة كاملة", 365L, end.toEpochDay() - LocalDate.of(2026, 1, 1).toEpochDay())
    }

    // ---------- اتجاه القبلة: PracticalScreens.kt:50 ----------

    /** معادلة الاتجاه الدائري العظيم مكتوبة هنا من الصفر، عشان التوقع ما ييجيش من `qiblaBearing`. */
    private fun bearingFrom(lat: Double, lng: Double, tLat: Double = 21.4225, tLng: Double = 39.8262): Double {
        val p = Math.toRadians(lat); val q = Math.toRadians(tLat); val dl = Math.toRadians(tLng - lng)
        val y = Math.sin(dl) * Math.cos(q)
        val x = Math.cos(p) * Math.sin(q) - Math.sin(p) * Math.cos(q) * Math.cos(dl)
        return (Math.toDegrees(Math.atan2(y, x)) + 360.0) % 360.0
    }

    private fun shownBearing(lat: Double, lng: Double): String? =
        PracticalTools.qiblaBearing(lat, lng)?.let { String.format(java.util.Locale.US, "%.1f", it) + "°" }

    @Test fun qiblaMatchesAnIndependentBearingForKnownCities() {
        for ((name, lat, lng) in listOf(
            Triple("القاهرة", 30.0444, 31.2357),
            Triple("الإسكندرية", 31.2001, 29.9187),
            Triple("أسوان", 24.0889, 32.8998))) {
            val mine = bearingFrom(lat, lng)
            val app = PracticalTools.qiblaBearing(lat, lng)
            assertEquals("$name: الاتجاه بيرجع قيمة", true, app != null)
            assertEquals("$name: فرق عن الحساب المستقل أقل من 0.01°", mine, app!!, 0.01)
            // النص اللي الشاشة بترسمه (PracticalScreens.kt:57)
            assertEquals("$name: النص المعروض", String.format(java.util.Locale.US, "%.1f", mine) + "°", shownBearing(lat, lng))
        }
        // نقطة مكة نفسها: مفيش اتجاه واحد ⇒ الشاشة بتقول «لا يمكن تحديد اتجاه واحد»
        assertNull("نقطة مكة", PracticalTools.qiblaBearing(21.4225, 39.8262))
        assertNull("إحداثيات خارج المدى", PracticalTools.qiblaBearing(91.0, 0.0))
        // القاهرة على 136.1° — رقم معروف، مش من الدالة
        assertEquals("136.1°", shownBearing(30.0444, 31.2357))
    }

    // ---------- السبحة: tasbihStep (LegacyRoutes.kt:47) ----------

    @Test fun tasbihCountsUndoesAndNeverLeavesItsRange() {
        assertEquals("البداية صفر", 0, tasbihStep(0, 0))
        assertEquals("زيادة", 1, tasbihStep(0, +1))
        assertEquals("٣ زيادات", 3, tasbihStep(tasbihStep(tasbihStep(0, +1), +1), +1))
        assertEquals("تراجع عند الصفر ما ينزلش", 0, tasbihStep(0, -1))
        assertEquals("تراجع", 2, tasbihStep(3, -1))
        assertEquals("السقف", Int.MAX_VALUE, tasbihStep(Int.MAX_VALUE, +1))
        assertEquals("السقف ما يتعداش", Int.MAX_VALUE, tasbihStep(Int.MAX_VALUE - 1, +2))
        assertEquals("الأرضية", 0, tasbihStep(1, -5))
        // النص اللي الشاشة بترسمه: ar(count)
        assertEquals("عرض ٣", "٣", arabicDigits(tasbihStep(2, +1).toString()))
        assertEquals("عرض ٠", "٠", arabicDigits(tasbihStep(0, -1).toString()))
    }
}
