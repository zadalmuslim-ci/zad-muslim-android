/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * حاسبة الزكاة — **حساب، مش فتوى**: النسب والنصاب أرقام ثابتة معروضة على الشاشة بحدودها،
 * والسعر **يدخله المستخدم** (آخر قيمة محفوظة، والافتراضي صفر) — مفيش سعر من الشبكة ولا سعر مكتوب هنا.
 *
 * **الأرقام المستخدمة:** نصاب الذهب ٨٥ جرام · نصاب الفضة ٥٩٥ جرام · المقدار ٢٫٥٪ · **الأقل هو المعتبر**.
 * الذهب بيتحوّل لعيار ٢٤ بالتناسب (`karat / 24`)، لأن سعر الجرام اللي المستخدم بيدخله هو سعر عيار ٢٤.
 *
 * كل الدوال حسابية بحتة (بتاخد الأرقام كمعاملات)، فبتتجرّب على الJVM من غير شاشة.
 */
object ZakatCalc {

    /** النصاب بالجرام — من النص المعتمد، معروض على الشاشة. */
    const val GOLD_NISAB_G = 85.0
    const val SILVER_NISAB_G = 595.0

    /** المقدار: ٢٫٥٪ = ١ على ٤٠. */
    const val RATE_DENOMINATOR = 40.0

    /** العيارات المسموحة. */
    val KARATS = intArrayOf(24, 22, 21, 18)

    /** حالة الحساب: محتاج سعر · تحت النصاب · واجبة. */
    enum class Status { NEED_PRICE, BELOW_NISAB, DUE }

    class Result(
        val status: Status,
        val goldValue: Double,
        val silverValue: Double,
        val cash: Double,
        val business: Double,
        val receivables: Double,
        val debts: Double,
        val net: Double,
        val goldNisab: Double,
        val silverNisab: Double,
        val nisab: Double,
        val due: Double,
    )

    /** قيمة الذهب بعيار ٢٤: الجرامات × سعر الجرام × (العيار ÷ ٢٤). */
    fun goldValue(grams: Double, karat: Int, price24: Double): Double {
        val k = if (karat in KARATS) karat else 24
        return grams * price24 * (k / 24.0)
    }

    /**
     * الحساب الكامل. [goldPrice24] أو [silverPrice] = صفر ⇒ [Status.NEED_PRICE] بلا أي رقم مخترع.
     */
    fun compute(
        goldGrams: Double, karat: Int, goldPrice24: Double,
        silverGrams: Double, silverPrice: Double,
        cash: Double, business: Double, receivables: Double, debts: Double,
    ): Result {
        val g = goldValue(goldGrams, karat, goldPrice24)
        val s = silverGrams * silverPrice
        val net = g + s + cash + business + receivables - debts
        val goldNisab = GOLD_NISAB_G * goldPrice24
        val silverNisab = SILVER_NISAB_G * silverPrice
        val nisab = when {
            goldPrice24 <= 0.0 && silverPrice <= 0.0 -> 0.0
            goldPrice24 <= 0.0 -> silverNisab
            silverPrice <= 0.0 -> goldNisab
            else -> minOf(goldNisab, silverNisab)
        }
        val status = when {
            goldPrice24 <= 0.0 && silverPrice <= 0.0 -> Status.NEED_PRICE
            net <= 0.0 -> Status.BELOW_NISAB
            net >= nisab && nisab > 0.0 -> Status.DUE
            else -> Status.BELOW_NISAB
        }
        val due = if (status == Status.DUE) round2(net / RATE_DENOMINATOR) else 0.0
        return Result(status, round2(g), round2(s), round2(cash), round2(business), round2(receivables),
            round2(debts), round2(net), round2(goldNisab), round2(silverNisab), round2(nisab), due)
    }

    fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0

    /** نص المقدار للعرض: «٢٫٥ بالمئة» — بالكلمة مش بالرمز، لأن «٪» بتتقلب في RTL وبتتلغبط. */
    fun rateText(): String = SkinC.num((100 / RATE_DENOMINATOR).toInt()) + "٫" + SkinC.num(5) + " بالمئة"

    /** هل السعر محفوظ من مرة سابقة؟ المفاتيح في نفس المخزن المشفّر. */
    fun savedPrice(key: String): Double = Guard.safe("zakat-price", 0.0) {
        CryptoStore.read("zakat_" + key)?.let { String(it) }?.trim()?.toDoubleOrNull() ?: 0.0
    }

    fun savePrice(key: String, v: Double) {
        Guard.safe("zakat-price-w", false) { CryptoStore.writeNow("zakat_" + key, v.toString().toByteArray()) }
    }
}
