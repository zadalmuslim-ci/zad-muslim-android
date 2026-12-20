/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * «مصدر» النص ← شاشة الكتاب اللي بتفتحه.
 *
 * 2026-12-12 (قرار المالك): «حدث في مثل هذا اليوم» و«الحقائق» بيعرضوا المصدر كنص ميت. المطلوب إن المصدر
 * يفتح الكتاب. المطابقة هنا **نقية**: بتاخد نص المصدر وقايمة (معرّف شاشة، عنوان) وبترجّع معرّف أو null.
 *
 * ثلاث قواعد:
 *  ١) **مفيش رابط ميت**: الناتج لازم يكون معرّف شاشة موجود في القايمة اللي اتادیته، مش اسم مخترع.
 *  ٢) **المطابقة بعد التطبيع**: تشكيل وألف/همزة/تاء مربوطة مش بتفرق — «البداية والنهاية» = «البدايه والنهايه».
 *  ٣) **الأطول بيفوز**: لو أكتر من عنوان اتطابق، اللي عنوانه أطول هو الأقرب (مصدر «البداية والنهاية — ابن كثير»
 *     بيفتح «البداية والنهاية» مش «ابن كثير»).
 *
 * اللي مالوش مطابقة ⇒ null، والشاشة ما بترسمش زر أصلًا. مفيش تخمين ومفيش «أول كتاب في المكتبة».
 */
internal object SourceBook {

    /** تطبيع بلا تشكيل: أ/إ/آ/ٱ ⇒ ا · ى ⇒ ي · ة ⇒ ه · الباقي حروف وأرقام ومسافة واحدة. */
    fun norm(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when (ch) {
                in '\u064B'..'\u0652', '\u0670', '\u0640' -> {}
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ى' -> sb.append('ي')
                'ة' -> sb.append('ه')
                else -> if (ch.isLetterOrDigit() || ch == ' ') sb.append(ch)
            }
        }
        return sb.toString().trim().replace(Regex("\\s+"), " ")
    }

    /** معرّف شاشة الكتاب اللي المصدر بيسمّيه، أو null لو المصدر مش كتاب في التطبيق. */
    fun route(source: String, titles: List<Pair<String, String>>): String? {
        val s = norm(source)
        if (s.length < 4) return null
        var best: String? = null
        var bestLen = 0
        for ((id, title) in titles) {
            val t = norm(title)
            if (t.length < 4) continue
            if (s != t && !s.contains(t) && !t.contains(s)) continue
            if (t.length > bestLen) {
                bestLen = t.length
                best = id
            }
        }
        return best
    }
}
