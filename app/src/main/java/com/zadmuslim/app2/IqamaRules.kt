/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * فروق الإقامة (٢٠٢٦-١٢-١١، قرار محمد): الإقامة = وقت الأذان المحسوب + فرق المسجد.
 *
 * القاعدة كلها هنا، والعرض والتنبيه بينادوا نفس الدالة — مفيش نسخة تانية من الحساب في أي شاشة.
 *
 * **مفيش رقم تقديري:** الفرق إما أدخله المستخدم لمسجده (KNOWN)، أو مفيش إقامة خالص (UNKNOWN).
 * `NONE` يعني «مفيش إقامة معروفة»، مش «صفر دقايق» — والفرق بينهم في العرض: الثاني بيخفي سطر الإقامة،
 * والأول كان هيطبع «الإقامة = الأذان» وده ادعاء عن المسجد ماحدش قاله.
 */
object IqamaRules {
    /** أقصى فرق مسموح. ٦٠ دقيقة: أطول إقامة معتادة في مصر (العشاء في رمضان) أقل من كده، وأي رقم أكبر
     *  غالبًا خطأ إدخال — والفروق كلها دقايق صحيحة موجبة، مفيش سالب (الإقامة بعد الأذان دائمًا). */
    const val MAX_OFFSET_MIN = 60

    /** مفيش إقامة معروفة. مش «صفر». */
    const val NONE = 0

    /** الفرق مقبول للصلاة دي؟ الصلوات الخمس بس (الشروق مش صلاة، ومفيش إقامة له). */
    fun valid(prayer: String, offsetMinutes: Int): Boolean =
        prayer in PrayerAlarms.PRAYERS && offsetMinutes in NONE..MAX_OFFSET_MIN

    /** الفرق المعتمد — بيرجّع [NONE] لأي صلاة أو رقم بره الحد، بدل ما يمرر رقم غلط للعرض. */
    fun of(prayer: String, offsetMinutes: Int): Int = if (valid(prayer, offsetMinutes)) offsetMinutes else NONE

    /**
     * لحظة الإقامة من لحظة الأذان المحسوبة. `null` = مفيش إقامة معروفة (مفيش رقم نعرضه).
     * الحساب إضافة دقايق كاملة على لحظة الأذان نفسها، فالفرق ما بيزوّدش خطأ حساب جديد.
     */
    fun at(adhanMillis: Long, prayer: String, offsetMinutes: Int): Long? {
        val m = of(prayer, offsetMinutes)
        return if (m == NONE) null else adhanMillis + m * 60_000L
    }

    /** نص الفرق للعرض: «+٢٠ دقيقة» — الأرقام عربية زي باقي الشاشة. */
    fun label(offsetMinutes: Int): String = "+" + ar(of("fajr", offsetMinutes)) + " دقيقة"
}
