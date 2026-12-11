/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * 2026-12-11: قرار «نثق بالختم ولا نعيد هاش ٣٣٩ ميجا» — دالة نقية بلا أندرويد، عشان تتقاس على JVM.
 *
 * الخلفية: `Packs.corpusVerdictUncached` بيقرا ختمًا موقّعًا (فيه بصمة الملف وطوله)، وبعدها **بيحسب
 * هاش الملف كامل** ويقارنه — ٣٣٩ ميجا في كل إقلاع، لأن الحكم متخزن في الذاكرة بس (Packs.kt:196).
 * والتحقق لكل مدخل موجود أصلًا (`ZpkReader.readAll` ⇒ `verify`)، لكنه بيقارن بـsidecar في مجلد قابل
 * للكتابة، مش بالبناء. فالشيء الوحيد اللي بيربط الحزمة بالبناء هو الختم — لو حمل نفس `EXPECTED_SHA`.
 *
 * القاعدة: نثق بالختم **بس** لو:
 *  ١) الختم موجود ومقروء،
 *  ٢) طوله = طول الملف،
 *  ٣) `ctime` الملف ≤ وقت كتابة الختم (الملف ما اتغيّرش بعده — و`ctime` مش بيتظبط من user space)،
 *  ٤) والبصمة اللي في الختم = بصمة البناء (`EXPECTED_SHA`) اللي جوّه الـAPK.
 * أي شرط يسقط ⇒ هاش كامل. الحالة الوحشية اللي التصميم لازم يمسكها: حزمة مستبدلة + sidecar مستبدل
 * معاها ⇒ الختم بيحمل بصمة تانية غير بصمة البناء ⇒ هاش كامل ⇒ رفض.
 */
object CorpusFastPath {
    enum class Verdict { TRUST_STAMP, FULL_HASH }

    fun verdict(
        stampSha: String?,
        stampLen: Long,
        stampWrittenAt: Long,
        fileLen: Long,
        fileCtime: Long,
        pin: String
    ): Verdict {
        if (stampSha == null) return Verdict.FULL_HASH
        if (stampLen != fileLen) return Verdict.FULL_HASH
        if (fileCtime <= 0L) return Verdict.FULL_HASH
        if (stampWrittenAt <= 0L) return Verdict.FULL_HASH
        if (fileCtime > stampWrittenAt) return Verdict.FULL_HASH
        if (!stampSha.equals(pin, ignoreCase = true)) return Verdict.FULL_HASH
        return Verdict.TRUST_STAMP
    }
}
