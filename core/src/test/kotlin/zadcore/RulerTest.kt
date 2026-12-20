/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** المسطرة: ٢٠ سم بالحساب من xdpi، والمعايرة اليدوية — كل رقم متوقع بالحساب ومطبوع. */
class RulerTest {
    @Test fun twentyCentimetresIsTheDpiArithmetic() {
        // شاشات شائعة: xdpi ٤٢٠ (1080p ٥ بوصة) · ٤٤٠ · ٥٦٠ · ٣٢٠.
        for (xdpi in floatArrayOf(320f, 420f, 440f, 560f)) {
            val px = Ruler.cmToPx(20f, xdpi)
            val expect = 20f * xdpi / 2.54f
            assertEquals("xdpi=$xdpi", expect, px, 0.01f)
            assertEquals("رجوع ٢٠ سم", 20f, Ruler.pxToCm(px, xdpi), 0.001f)
            println("RULER xdpi=$xdpi px_per_cm=" + Ruler.pxPerCm(xdpi) + " px_20cm=" + px)
        }
    }

    @Test fun everyCentimetreTickLandsOnItsOwnPixel() {
        val xdpi = 440f
        var prev = -1f
        var count = 0
        for (cm in 0..20) {
            val px = Ruler.cmToPx(cm.toFloat(), xdpi)
            assertTrue("علامة $cm لازم تكون بعد اللي قبلها", px > prev)
            assertEquals("السنتيمتر $cm", cm * Ruler.pxPerCm(xdpi), px, 0.001f)
            prev = px
            count++
        }
        println("RULER_TICKS cm_marks=$count monotonic=true px_20=" + Ruler.cmToPx(20f, xdpi))
    }

    @Test fun manualCalibrationMovesTwentyCentimetresByTheMeasuredAmount() {
        val xdpi = 440f
        val base20 = Ruler.cmToPx(20f, xdpi)
        // المستخدم قال: الـ٢٠ سم عندي طلعت ٣٥٠٠ بكسل بدل 3464.6 ⇒ المعامل 1.0102…
        val cal = Ruler.calibrationFor(20f, 3500f, xdpi)
        val corrected = Ruler.cmToPx(20f, xdpi, cal)
        assertEquals("بعد المعايرة ٢٠ سم = ٣٥٠٠ بكسل", 3500f, corrected, 0.5f)
        println("RULER_CAL base20=" + base20 + " factor=" + cal + " corrected20=" + corrected)
    }

    @Test fun calibrationIsClampedSoAWrongMeasurementCannotBreakTheRuler() {
        assertEquals("معامل صفر ⇒ ١", 1f, Ruler.clampCalibration(0f), 0.0001f)
        assertEquals("معامل NaN ⇒ ١", 1f, Ruler.clampCalibration(Float.NaN), 0.0001f)
        assertEquals("حد أعلى", 1.3f, Ruler.clampCalibration(5f), 0.0001f)
        assertEquals("حد أدنى", 0.7f, Ruler.clampCalibration(0.1f), 0.0001f)
        assertEquals("xdpi صفر ⇒ صفر بكسل", 0f, Ruler.pxPerCm(0f), 0.0001f)
        println("RULER_CLAMP ok=true")
    }

    /** التباين المقيس: لون العلامة مقابل لون الخلفية لازم >= ٤٫٥:١ (WCAG AA). */
    @Test fun theRulerInkPassesWcagContrast() {
        val ink = 0xFF101010.toInt()
        val paper = 0xFFFFFFFF.toInt()
        val ratio = Ruler.contrastRatio(ink, paper)
        println("RULER_CONTRAST ink=#101010 paper=#FFFFFF ratio=" + "%.2f".format(ratio))
        assertTrue("تباين المسطرة لازم >= 4.5:1 — المقيس $ratio", ratio >= 4.5)
        val old = Ruler.contrastRatio(0xFF1F6F54.toInt(), 0xFF123A2E.toInt())
        println("RULER_CONTRAST_OLD ratio=" + "%.2f".format(old))
        assertTrue("اللون القديم كان أقل من الحد", old < 4.5)
    }
}
