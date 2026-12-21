/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * تصنيف الكتاب لمحرك الجواب — **مدخل واحد**، مقروء من الكتالوج المشحون نفسه ([OiLib]).
 *
 * ليه: [zadcore.AnswerEngine] بيرفض يقدّم جواب من كتاب لغة/نحو/تجويد، لأن «باب الربا» في كتاب لغة
 * شرح لرسم الكلمة مش حكم شرعي — وده أخطر من «مفيش نص» لأنه بيتلبّس على المستخدم إنه حكم.
 *
 * **اللي مش معروف بيقول `unknown`، مش بيخترع تصنيف.** القرار إن `unknown` يتستبعد أو يتعدّي
 * محتاج تغطية تصنيف كاملة: مقيس ٢١ ديسمبر ٢٠٢٦ — كل الـ٣٣ جواب الصح جايين من كتب تصنيفها
 * `unknown` في الكتالوج الحالي، فاستبعاد `unknown` دلوقتي بيصفّر المحرك (٣٣/٣٤ ← ٠/٣٤).
 * عشان كده [BLOCK_UNKNOWN] مقفولة لحد ما التصنيف يكمل، والحقيقة مكتوبة هنا مش مخفية.
 */
object BookCats {

    /** استبعاد `unknown` كمان؟ مقفولة بوعي، والسبب فوق. تتحوّل `true` بعد تصنيف الكتالوج. */
    const val BLOCK_UNKNOWN = false

    @Volatile private var lib: OiLib? = null

    fun ensure(l: OiLib?) { if (l != null) lib = l }

    /** تصنيف الكتاب، أو `unknown` لو مش في الكتالوج أو بلا تصنيف. */
    fun of(key: String): String {
        val b = lib?.book(key) ?: return "unknown"
        val c = b.cat.trim()
        return if (c.isEmpty()) "unknown" else c
    }
}
