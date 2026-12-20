/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * 2026-12-11: قرار «نثق بالختم ولا نعيد هاش ٣٣٩ ميجا» — دالة نقية بلا أندرويد، عشان تتقاس على JVM.
 *
 * الخلفية: `Packs.corpusVerdictUncached` بيقرا ختمًا موقّعًا (فيه بصمة الملف وطوله)، وبعدها **بيحسب
 * هاش الملف كامل** ويقارنه — ٣٣٩ ميجا في كل إقلاع، لأن الحكم متخزن في الذاكرة بس.
 * والتحقق لكل مدخل موجود أصلًا (`ZpkReader.readAll` ⇒ `verify`)، لكنه بيقارن بـsidecar في مجلد قابل
 * للكتابة، مش بالبناء. فالشيء الوحيد اللي بيربط الحزمة بالبناء هو الختم — لو حمل نفس `EXPECTED_SHA`.
 *
 * القاعدة: نثق بالختم **بس** لو:
 *  ١) الختم موجود ومقروء،
 *  ٢) طوله = طول الملف،
 *  ٣) `ctime` الملف أقدم من وقت كتابة الختم **بثانية كاملة على الأقل** (الملف ما اتغيّرش بعده،
 *     و`ctime` مش بيتظبط من user space). الهامش مهم: `StructStat.st_ctime` في أندرويد **ثواني بلا
 *     كسور** (مفيش `st_ctime_nsec` — المرجع ده مش موجود في الـSDK)، فبلا الهامش تعديل يحصل في نفس
 *     ثانية كتابة الختم كان هيعدّي،
 *  ٤) والبصمة اللي في الختم = بصمة البناء (`EXPECTED_SHA`) اللي جوّه الـAPK.
 *
 * الحدود: الثقة دي مشوبة. بتمنع العبث العادي (ملف مستبدل، sidecar مستبدل، ملف أحدث من الختم)،
 * **مش مهاجم بصلاحيات root** — اللي يقدر يكتب في مجلد التطبيق ويعدّل `ctime` يقدر على أي حاجة.
 * مفيش فحص في التطبيق بيمنع ده، والكود ده مش بيدّعي عكسه.
 *
 * أي شرط يسقط ⇒ هاش كامل. الافتراضي الآمن هو الهاش، مش الثقة.
 */
object CorpusFastPath {
    enum class Verdict { TRUST_STAMP, FULL_HASH }

    /** `st_ctime` بثواني بلا كسور ⇒ أي مقارنة أدق من ثانية وهم. الهامش بيخلي «نفس ثانية الختم» = هاش كامل. */
    const val CTimeSlackMs = 1000L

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
        if (fileCtime + CTimeSlackMs > stampWrittenAt) return Verdict.FULL_HASH
        if (!stampSha.equals(pin, ignoreCase = true)) return Verdict.FULL_HASH
        return Verdict.TRUST_STAMP
    }
}
