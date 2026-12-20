/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/**
 * تعديل مستويات صفحة المصحف المصوّرة (تباين) + خطوات الهامش — دالة نقية بلا أندرويد، عشان تتقاس بالبكسل على الـJVM.
 *
 * الفكرة: الصفحة الممسوحة أرضيتها فاتحة وحبرها غامق، فرفع التباين حوالين ١٢٨ بيغمّق الحبر ويسيب الورق أبيض.
 * [apply] بياخد مصفوفة ARGB كاملة ويرجّع واحدة بنفس الطول (يعني نفس الأبعاد بالبكسل) — القناة الشفافة ما بتتلمسش.
 */
object MushafTone {
    /** ٠ = الأصل · ١ خفيف · ٢ قوي · ٣ أقصى. */
    const val LEVELS = 4

    /** معامل التباين لكل مستوى. المستوى صفر معامله ١ = الصورة كما هي بالحرف. */
    private val GAINS = floatArrayOf(1f, 1.25f, 1.6f, 2.1f)

    fun clamp(level: Int): Int = if (level < 0) 0 else if (level > LEVELS - 1) LEVELS - 1 else level

    fun gain(level: Int): Float = GAINS[clamp(level)]

    fun levelName(level: Int): String = when (clamp(level)) {
        0 -> "الأصل"
        1 -> "خفيف"
        2 -> "قوي"
        else -> "أقصى"
    }

    /** المستوى اللي بعده، وبيلفّ من الآخر على الأول. */
    fun next(level: Int): Int = (clamp(level) + 1) % LEVELS

    /** تعديل مستوى واحد حوالين ١٢٨، ومحصور ٠..٢٥٥. */
    fun adjust(v: Int, g: Float): Int {
        val x = (v - 128) * g + 128
        return if (x <= 0f) 0 else if (x >= 255f) 255 else x.toInt()
    }

    /**
     * مصفوفة جديدة بنفس الطول بعد تعديل التباين. المستوى صفر بيرجّع نسخة مطابقة للأصل.
     * الشفافية (c ushr 24) بتفضل زي ما هي حرفيًا.
     */
    fun apply(argb: IntArray, level: Int): IntArray {
        val g = gain(level)
        val out = IntArray(argb.size)
        if (g == 1f) {
            System.arraycopy(argb, 0, out, 0, argb.size)
            return out
        }
        for (i in argb.indices) {
            val c = argb[i]
            val a = c ushr 24
            val r = adjust((c shr 16) and 0xFF, g)
            val gg = adjust((c shr 8) and 0xFF, g)
            val b = adjust(c and 0xFF, g)
            out[i] = (a shl 24) or (r shl 16) or (gg shl 8) or b
        }
        return out
    }

    // ───── قراءة الصفحة: تباين فعلي (WCAG 2.1) مش «في فرق بكسل» ─────

    /** الإضاءة النسبية لبكسل واحد (0..1) — نفس معادلة WCAG 2.1. */
    fun luminance(argb: Int): Float {
        fun ch(v: Int): Float {
            val s = v / 255f
            return if (s <= 0.03928f) s / 12.92f else Math.pow(((s + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        }
        val r = ch((argb shr 16) and 0xFF)
        val g = ch((argb shr 8) and 0xFF)
        val b = ch(argb and 0xFF)
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    /** نسبة التباين بين إضاءتين (١:١ لـ٢١:١). */
    fun contrastRatio(l1: Float, l2: Float): Float =
        (maxOf(l1, l2) + 0.05f) / (minOf(l1, l2) + 0.05f)

    /**
     * تباين الصفحة كصورة: إضاءة الشريحة المئوية [highPct] مقابل [lowPct].
     * النسب المئوية (٥٪ و٩٥٪ افتراضيًا) عشان بكسل شاذ واحد ما يحكمش على الصفحة كلها.
     * التقريب: الإضاءة بتتحسب في ٢٥٦ شريحة، فالرقم تقريبي في حدود ٠٫٠٥ من النسبة.
     */
    fun pageContrast(argb: IntArray, lowPct: Float = 0.05f, highPct: Float = 0.95f): Float {
        if (argb.isEmpty()) return 1f
        val bins = IntArray(256)
        for (c in argb) {
            val b = (luminance(c) * 255f).toInt().coerceIn(0, 255)
            bins[b]++
        }
        val total = argb.size
        fun at(pct: Float): Float {
            val want = (total * pct).toInt().coerceIn(0, total - 1)
            var acc = 0
            for (i in 0 until 256) {
                acc += bins[i]
                if (acc > want) return i / 255f
            }
            return 1f
        }
        return contrastRatio(at(highPct), at(lowPct))
    }

    /** خطوات الهامش كنسبة من أصغر بُعد للصفحة. */
    val MARGINS = floatArrayOf(0f, 0.03f, 0.06f, 0.10f)

    fun marginIndex(pct: Float): Int {
        val p = pct.coerceIn(0f, MARGINS[MARGINS.size - 1])
        var best = 0
        var bestD = kotlin.math.abs(MARGINS[0] - p)
        for (i in 1 until MARGINS.size) {
            val d = kotlin.math.abs(MARGINS[i] - p)
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }

    fun marginAt(i: Int): Float = MARGINS[if (i < 0) 0 else if (i > MARGINS.size - 1) MARGINS.size - 1 else i]

    fun nextMargin(cur: Float): Float = marginAt(marginIndex(cur) + 1)

    fun prevMargin(cur: Float): Float = marginAt(marginIndex(cur) - 1)

    /** الهامش بالبكسل من أصغر بُعد، محصور في ٢٠٪ كحد أقصى. */
    fun marginPx(sizePx: Int, pct: Float): Int {
        if (sizePx <= 0) return 0
        return (sizePx * pct.coerceIn(0f, 0.2f)).toInt()
    }
}
