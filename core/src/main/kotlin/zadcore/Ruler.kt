/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/**
 * حساب المسطرة: بكسلات السنتيمتر من كثافة الشاشة الحقيقية (`DisplayMetrics.xdpi`) ومعايرة يدوية.
 *
 * `xdpi` هي اللي بتوصف البوصة الفيزيائية؛ `densityDpi` قيمة منطقية (بتتقرّب لـ١٢٠/١٦٠/…/٦٤٠) فمابتصلحش
 * لمسطرة. عشان كده الحساب بياخد `xdpi` صريح، والمعايرة اليدوية معامل بيضربه المستخدم لما يقيس بمسطرة حقيقية.
 */
object Ruler {
    /** أقصى طول على الشاشة: ٢٠ سم — البند اللي اتطلب. */
    const val MAX_CM = 20f
    private const val CM_PER_INCH = 2.54f

    fun pxPerCm(xdpi: Float, calibration: Float = 1f): Float {
        if (xdpi <= 0f || calibration <= 0f) return 0f
        return xdpi / CM_PER_INCH * calibration
    }

    fun cmToPx(cm: Float, xdpi: Float, calibration: Float = 1f): Float = cm * pxPerCm(xdpi, calibration)

    fun pxToCm(px: Float, xdpi: Float, calibration: Float = 1f): Float {
        val per = pxPerCm(xdpi, calibration)
        return if (per <= 0f) 0f else px / per
    }

    /** معايرة من قياس المستخدم: قطعة طولها [knownCm] ظهرت على الشاشة بـ[measuredPx] بكسل. */
    fun calibrationFor(knownCm: Float, measuredPx: Float, xdpi: Float): Float {
        val base = pxPerCm(xdpi)
        if (base <= 0f || knownCm <= 0f || measuredPx <= 0f) return 1f
        return (measuredPx / knownCm) / base
    }

    /** حدود المعايرة المقبولة: ±٣٠٪ — برّاها يعني المستخدم غلط في القياس مش إن الشاشة غلط. */
    fun clampCalibration(c: Float): Float = if (c.isNaN() || c <= 0f) 1f else c.coerceIn(0.7f, 1.3f)

    /**
     * نسبة تباين WCAG بين لونين (٠–٢٥٥ لكل قناة): (L١+٠٫٠٥)/(L٢+٠٫٠٥) بعد تحويل sRGB لسطوع نسبي.
     * الحد المقروء ٤٫٥:١ — والمسطرة بتقيسه في التست مش بتفترضه.
     */
    fun contrastRatio(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun channel(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }

    private fun luminance(rgb: Int): Double {
        val r = (rgb shr 16) and 0xFF
        val g = (rgb shr 8) and 0xFF
        val b = rgb and 0xFF
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }
}
