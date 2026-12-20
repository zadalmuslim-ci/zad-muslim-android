/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.util.concurrent.atomic.AtomicInteger

/**
 * عدّاد الكتابات الفاشلة: الرقم اللي بيحوّل «الحفظ فشل في السكوت» لعطل مقيس.
 *
 * العيب (جرد 2026-12-13، مقيس على `UserData.kt:57`): `CryptoStore.writeWait` بترجّع `false` لما الحفظ
 * يفشل، و`UserData.put` كانت بترمي القيمة ونوعها `Unit` — فـ`add`/`removeAt`/`setFlag`/`setInput`
 * كلهم `Unit`، وصفر مكان في التطبيق كان يقدر يعرف إن الحفظ فشل. المستخدم بيضيف ورد أو ذكر أو ملاحظة،
 * الشاشة بتعرضه، وبعد إعادة التشغيل بيروح: بلا رسالة وبلا سجل.
 *
 * القاعدة اللي بتحكم الملف ده: **الفشل يرجع للمستدعي، أو يتعدّ هنا. ممنوع يتبلع.** العدّ بيتحسب في
 * نقطة واحدة (`CryptoStore.commit`) عشان كل مسار كتابة يتغطى، حتى اللي بيتكتب على خيط في الخلفية
 * (`writeAsync`) واللي معندهوش مستدعي يقرا النتيجة.
 */
object WriteFaults {
    private val n = AtomicInteger(0)
    @Volatile private var lastName: String? = null

    /** عدد الكتابات اللي فشلت من آخر [reset]. */
    val count: Int get() = n.get()

    /** آخر مفتاح فشل حفظه (اسم منطقي، بلا مسار ولا محتوى). */
    val last: String? get() = lastName

    fun fail(name: String) {
        n.incrementAndGet()
        val clean = LogRedact.clean(name).take(80)
        lastName = clean
        ErrLog.log("WRITE_FAIL", clean + " — الحفظ فشل، والقيمة مش على القرص")
    }

    fun reset() { n.set(0); lastName = null }

    /** السطر اللي بيتحط في تقرير الفحص. */
    fun line(): String = "  كتابات فاشلة: " + count + (last?.let { " (آخرها: $it)" } ?: "")

    /** زي [line] بس `null` لما مفيش فشل — الشاشة بتعرض سطر لما يبقى فيه حاجة تتقال بس. */
    fun lineOrNull(): String? = if (count == 0) null else line()
}

/**
 * نصوص فشل الحفظ اللي الشاشات بتعرضها — مكان واحد، عشان كل شاشة تقول نفس الكلام بالحرف.
 *
 * «مفيش رسالة» = عيب. و«العنصر ظاهر كأنه اتحفظ» = كذبة؛ الشاشات بتقرا من المخزن بعد كل كتابة،
 * فالفاشل ما بيظهرش، والنص ده هو اللي بيقول للمستخدم إن اللي كتبه لسه مش محفوظ.
 */
object SaveNote {
    /** فشل حفظ عنصر المستخدم (ورد · ذكر · ملاحظة · صدقة · مصروف…). */
    const val FAILED = "تعذّر الحفظ — اللي كتبته مش محفوظ على الجهاز. جرّب تاني."
    /** فشل حفظ إعداد أو مفتاح: الشاشة بترجع للحالة المحفوظة، والنص بيقول كده. */
    const val PREFS_FAILED = "تعذّر الحفظ — الإعداد رجع زي ما كان. جرّب تاني."
    /** نص زرار إعادة المحاولة. */
    const val RETRY = "أعد المحاولة"

    /** `null` = اتحفظ. غير كده = النص اللي الشاشة بتعرضه. */
    fun of(ok: Boolean): String? = if (ok) null else FAILED

    fun prefs(ok: Boolean): String? = if (ok) null else PREFS_FAILED
}
