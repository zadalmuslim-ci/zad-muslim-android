/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

/**
 * 2026-12-11 (F3): رقم جيل ملف `keys.enc` — بلا أندرويد، مقيس في KeyGenTest.
 *
 * قبل كده الملف كان بيتكتب مرة واحدة وما بيتغيّرش أبدًا: مفيش دوران، ومفيش طريقة تعرف إن الملف من بناء أقدم
 * أو أحدث. دلوقتى الجيل في أول سطر: أقدم ⇒ يُعاد التغليف بالمفتاح الحالى، أحدث ⇒ يُرفض.
 */
object KeyGen {
    /** جيل البناء الحالى. بيتزوّد لما تغليف المحتوى يتغيّر. */
    const val CURRENT = 2
    enum class Decision { KEEP, REWRITE, REFUSE }

    fun decide(stored: Int, current: Int = CURRENT): Decision = when {
        stored < current -> Decision.REWRITE
        stored == current -> Decision.KEEP
        else -> Decision.REFUSE
    }

    /** (الجيل، بقية الملف). ملف قديم بلا سطر جيل = الجيل 0. */
    fun parse(body: String): Pair<Int, String> {
        val first = body.substringBefore('\n')
        if (!first.startsWith("gen=")) return 0 to body
        return (first.removePrefix("gen=").trim().toIntOrNull() ?: 0) to body.substringAfter('\n', "")
    }

    fun compose(gen: Int, rest: String): String = "gen=" + gen + "\n" + rest
}
