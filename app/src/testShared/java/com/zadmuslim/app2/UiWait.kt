/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.hasScrollAction
// 2026-12-13 (إصلاح ترجمة): `onNode` عضو في SemanticNodeInteractionsProvider مش دالة حرة،
// والنداء تحت شغال كعضو على المستقبِل ⇒ الـimport كان Unresolved reference.
import androidx.compose.ui.test.performSemanticsAction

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

const val MAX_SCROLL_ATTEMPTS = 10

/**
 * سقف لقوائم بيانات معروفة الطول (آخر صف في قائمة من ٣١١ كتاب مثلًا).
 *
 * السقف الافتراضي (١٠) معناه ١٠ شاشات، وده مش بيوصل لآخر قائمة طويلة. الحد هنا مش رقم سحري:
 * هو عدد صفوف القائمة نفسها + هامش ٨ للعناوين والفواصل. لسه رقم صريح ومحدود، ومش حلقة مفتوحة.
 * التكلفة الحقيقية للسقف الكبير صفر في الحالة الناجحة: الحلقة بتقف أول ما الهدف يظهر.
 */
fun scrollCapFor(rows: Int): Int = rows + 8

/** سكرول على أول حاوية قابلة للسكرول لحد ما [target] يظهر، أو فشل بعدد محاولات معدود. */
fun SemanticsNodeInteractionsProvider.scrollToAndAssert(
    target: SemanticsMatcher,
    maxAttempts: Int = MAX_SCROLL_ATTEMPTS,
): SemanticsNodeInteraction = scrollToAndAssert(onNode(hasScrollAction()), target, maxAttempts)

/** نفس اللي فوق، بس على حاوية محددة ([scrollable]). */
fun SemanticsNodeInteractionsProvider.scrollToAndAssert(
    scrollable: SemanticsNodeInteraction,
    target: SemanticsMatcher,
    maxAttempts: Int = MAX_SCROLL_ATTEMPTS,
): SemanticsNodeInteraction {
    require(maxAttempts >= 1) { "maxAttempts لازم ١ على الأقل، جاي $maxAttempts" }
    var attempts = 0
    while (attempts < maxAttempts) {
        if (visible(scrollable, target)) return scrollable
        attempts++
        scrollOneScreen(scrollable)
    }
    if (visible(scrollable, target)) return scrollable
    throw AssertionError(
        "الهدف «${target.description}» مش موجود بعد $attempts محاولة (السقف $maxAttempts). " +
            "لو الهدف عنصر اختياري، التست لازم يتأكد إنه موجود قبل ما يسكرّل عليه — " +
            "مش يسكرّل ويسيب الحاوية تلف."
    )
}

/** الهدف ظاهر جوه [scrollable]؟ نفس نطاق بحث `performScrollToNode`: الأبناء، مش الشجرة كلها. */
private fun visible(scrollable: SemanticsNodeInteraction, target: SemanticsMatcher): Boolean {
    val root = scrollable.fetchSemanticsNode()
    return descendants(root).any { target.matches(it) }
}

private fun descendants(node: SemanticsNode): Sequence<SemanticsNode> = sequence {
    for (child in node.children) {
        yield(child)
        yieldAll(descendants(child))
    }
}

/**
 * شاشة واحدة لقدّام. بنبعت الاتنين (عرض، طول) والـ`ScrollBy` بتاعة الحاوية بتاخد المحور
 * بتاعها وتتجاهل التاني — فالحل اللي بيشتغل للطول وللعرض من غير ما نسأل الحاوية نوعها.
 */
private fun scrollOneScreen(scrollable: SemanticsNodeInteraction) {
    val node = scrollable.fetchSemanticsNode()
    val dx = (node.size.width * 0.8f).coerceAtLeast(1f)
    val dy = (node.size.height * 0.8f).coerceAtLeast(1f)
    scrollable.performSemanticsAction(SemanticsActions.ScrollBy) { it(dx, dy) }
}
