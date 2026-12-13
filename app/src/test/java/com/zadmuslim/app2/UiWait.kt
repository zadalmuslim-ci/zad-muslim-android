/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.ComposeTestRule

/**
 * سقف انتظار واحد لكل تستات الواجهة.
 *
 * قبل كده كل تست كتب رقمه بإيده: ٢٠٠٠ · ٣٠٠٠ · ٥٠٠٠ · ١٠٠٠٠ · ١٥٠٠٠ · ٢٠٠٠٠ · ٣٠٠٠٠ · ٦٠٠٠٠ · ١٨٠٠٠٠ ·
 * ٣٠٠٠٠٠ — ٩٩ موضع وتسعة أرقام مختلفة. على رانر CI محمّل أول إطار بيتأخر أكتر من ١٠ ثواني، فالتست بيفشل
 * بـ "Condition still not satisfied after 10000 ms" وهو بيسأل سؤالًا سليم. الرقم بقى هنا مرة واحدة.
 *
 * السقف مش تخفيف: مفيش انتظار بلا شرط، والشرط هو اللي بيفصل؛ السقف بس بيمنع الفشل الكاذب.
 * القياس: كل نداء بيطبع سطر WAIT بالزمن اللي استناه فعلًا، فالرقم اللي في التقرير مقيس مش مقدّر.
 * يتغيّر من `-Dzad.uiWait=<ms>` لقياس سقف تاني.
 */
object UiWait {
    /** سقف واحد لكل تستات الواجهة. */
    val CAP_MS: Long = System.getProperty("zad.uiWait")?.toLongOrNull()?.coerceIn(1_000L, 600_000L) ?: 60_000L

    /** يستنى شرطًا بالسقف الواحد ويطبع الزمن المقيس. */
    fun until(rule: ComposeTestRule, what: String, condition: () -> Boolean): Long {
        val t0 = System.nanoTime()
        rule.waitUntil(CAP_MS, condition)
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("WAIT $what ms=$ms cap=$CAP_MS")
        return ms
    }

    /** انتظار جاهزية المحتوى: نفس الشرط اللي كان في كل كلاس، بس بسقف واحد ومقيس. */
    fun dataReady(rule: ComposeTestRule) = until(rule, "content") { Data.ready.value || Data.loadFailed.value }
}
