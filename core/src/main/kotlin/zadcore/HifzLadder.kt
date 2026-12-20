/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/**
 * سلّم التكرار الصريح للحفظ: **١ · ٣ · ٧ · ٢١ · ٦٠** يومًا.
 *
 * الموجود فى `Hifz.kt` دلوقتى درجتين بس (`FIRST_INTERVAL = 1`, `SECOND_INTERVAL = 6`)، فالسلم بيقف
 * عند ٦ أيام. الملف ده بيحوّل السلّم لخطوة صريحة بتتحسب قبل السقف (`MAX_INTERVAL_DAYS = 365`):
 *  - نجاح ⇒ الدرجة اللي بعدها.
 *  - تخمين غلط ⇒ رجوع لأول درجة = مراجعة بكرة.
 *  - آخر درجة (٦٠ يوم) ثابتة: اللي ثبت بيتزار كل شهرين، ومفيش درجة تخرج من السلّم.
 *
 * الرقم اللي بيطلع من هنا هو عدد الأيام، وهو اللي بيتحط فى `due`. مفيش حساب خفى ومفيش سقف بيتخطّى.
 */
object HifzLadder {

    /** درجات السلّم بالأيام، من الأقصر للأطول. */
    val STEPS = intArrayOf(1, 3, 7, 21, 60)

    /** نفس السقف المعلن فى `Hifz` — أى فاصل أكبر بيتقص عليه. */
    const val MAX_INTERVAL_DAYS = 365

    /** أول درجة: مراجعة بكرة. */
    const val FIRST_STEP = 0

    /** آخر درجة: ٦٠ يوم، وبتفضل كده. */
    val TOP_STEP: Int get() = STEPS.size - 1

    /** عدد الأيام لدرجة معيّنة، مقصوصة بالسقف ومحصورة بين أول وآخر درجة. */
    fun daysOf(step: Int): Int = STEPS[step.coerceIn(FIRST_STEP, TOP_STEP)].coerceAtMost(MAX_INTERVAL_DAYS)

    /** الدرجة اللي بعد النجاح. آخر درجة بتفضل مكانها. */
    fun onPass(step: Int): Int = (step.coerceIn(FIRST_STEP, TOP_STEP) + 1).coerceAtMost(TOP_STEP)

    /** الدرجة اللي بعد التخمين الغلط: رجوع لأول درجة. */
    fun onFail(step: Int): Int = FIRST_STEP

    /** الفاصل الجديد بالأيام بعد مراجعة: نجاح ⇒ الدرجة اللي بعدها، غلط ⇒ يوم واحد. */
    fun nextDays(step: Int, passed: Boolean): Int = daysOf(if (passed) onPass(step) else onFail(step))

    /**
     * الدرجة اللي بيبدأ منها سجل قديم: الأعلى بين عدد النجاحات المخزّن وأقرب درجة للفاصل المخزّن.
     * السبب: فاصل قديم (٦ أو ١٠ أو ٣٠٠ يوم) مكتوب بحساب تانى، وعدد نجاحات قديم ممكن يكون أقل من
     * الدرجة اللي الفاصل بتاعه بيدل عليها. الاتنين بيتاخدوا، فالسجل القديم ما بيرجعش لورا ولا بيتخطّى.
     */
    fun stepFor(successes: Int, storedDays: Int): Int =
        successes.coerceIn(FIRST_STEP, TOP_STEP).coerceAtLeast(stepOf(storedDays))

    /** درجة قريبة من فاصل موجود — للقراءة من مخزن قديم فيه أيام مش على السلّم. */
    fun stepOf(days: Int): Int {
        var best = FIRST_STEP
        for (i in STEPS.indices) if (STEPS[i] <= days) best = i
        return best
    }
}
