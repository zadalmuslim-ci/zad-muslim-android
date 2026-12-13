/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File

/**
 * 2026-12-11 (F13): الباك اللى مالوش بصمة فى البناء (`Integrity.FILES[name]` فاضى) كان بيتقبل
 * بمجرد إن الملف المستخرج «أكبر من صفر بايت». يعنى نسخة تالفة أو مبدَّلة من باك مش مثبَّت
 * بتتقدّم زى السليمة.
 *
 * القاعدة: «مفيش بصمة» عمرها ما تبقى «موثوق». الملف بيتقبل بس لما فيه بصمة مقيسة بتطابق.
 * البصمة بتتاخد من الأصل (الأصل بيتقاس مرة واحدة وبتتحفظ جنبه)، فالتشغيل اللى بعده بيقارن.
 *
 * الجزء اللى بيقرا الأصول ويتكتب الملف جنبه بيتحط فى `Packs.extract` (أندرويد) — القرار هنا نقي
 * ومفيش فيه أندرويد، فاختبار JVM بيقيسه.
 */
object PackPin {
    const val LEN = 64

    /** بصمة صالحة = ٦٤ حرف سداسى صغير. أى شكل تانى بيترجع null، وnull ما بتوافقش على حاجة. */
    fun normalise(measured: String?): String? =
        measured?.trim()?.lowercase()?.takeIf { it.length == LEN && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }

    /** القبول: لازم الاتنين موجودين ومتطابقين. لا «مفيش بصمة ⇒ اقبل»، ولا مقارنة على جزء. */
    fun accept(want: String?, measured: String?): Boolean {
        val w = normalise(want) ?: return false
        val m = normalise(measured) ?: return false
        return w == m
    }

    /** ملف البصمة اللى بيتحفظ جنب الباك المستخرج لما البناء ما بيثبّتش بصمته. */
    fun sidecar(dir: File, name: String): File = File(dir, name + ".sha")

    /** نتيجة قرار التثبيت. RECORD = أول استخراج لباك مش مثبَّت في البناء: تتقاس بصمته وتتحفظ جنبه. */
    enum class Verdict { RECORD, ACCEPT, REFUSE }

    /**
     * القرار كله في مكان واحد، و`Packs.extract` بينادي عليه — عشان الموديول يبقى له مستهلك حقيقي
     * (G79/G99 كانوا بيمسكوه ميت) والقرار يبقى مقيس بـJVM من غير أندرويد.
     * البصمة بتتاخد من البناء الأول، ولو البناء مش مثبّت بيقوم مقامها الـsidecar. مفيش حد فيهم ⇒ RECORD
     * (مرة واحدة بس: بعدها الـsidecar موجود وبيتقارن). أى بصمة مقيسة مش سليمة ⇒ REFUSE على طول.
     */
    fun verdict(buildPin: String?, sidecar: String?, measured: String?): Verdict {
        val m = normalise(measured) ?: return Verdict.REFUSE
        val w = normalise(buildPin)
        val s = normalise(sidecar)
        // 2026-12-13 (DEFECTS: PACKPIN-SIDECAR-IGNORED): النسخة القديمة كانت `?: return Verdict.REFUSE`
        // على بصمة البناء، فالـ`sidecar` **ما كانش بيتقرا خالص** و`Verdict.RECORD` كان ميتًا:
        // أي باك مش مثبّت في البناء كان بيترفض بدل ما تتقاس بصمته وتتحفظ جنبه (Packs.kt).
        // التستات في `PackPinTest` كانت بتتوقع RECORD وACCEPT من الـsidecar من الأول.
        return when {
            w == null && s == null -> Verdict.RECORD
            w != null -> if (w == m) Verdict.ACCEPT else Verdict.REFUSE
            else -> if (s == m) Verdict.ACCEPT else Verdict.REFUSE
        }
    }
}
