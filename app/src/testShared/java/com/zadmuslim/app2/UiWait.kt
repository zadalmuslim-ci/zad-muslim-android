/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.hasScrollAction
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

/**
 * سكرول لحد ما [target] يظهر، أو فشل بعدد محاولات معدود.
 *
 * 2026-12-14 (قرار main): قبل كده كانت بتاخد **أول** حاوية قابلة للسكرول (`onNode(hasScrollAction())`).
 * الشاشة اللي فيها أكتر من حاوية (الرئيسية فيها صفوف أفقية جوه صفحات، والإعدادات مجموعات) كانت
 * بتلف الحاوية الغلط ٢٨٥ مرة والهدف موجود على الشاشة — «مش موجود» وهي ما لفّتش الشجرة الصح.
 * المستخدم بيلف الحاوية الكبيرة، فبنجرّب الحاويات من الأكبر للأصغر، بميزانية محاولات واحدة،
 * وبعدها بنسأل الشجرة كلها قبل ما نعلن الفشل. مفيش لف أعمى: الميزانية هي [maxAttempts].
 */
fun SemanticsNodeInteractionsProvider.scrollToAndAssert(
    target: SemanticsMatcher,
    maxAttempts: Int = MAX_SCROLL_ATTEMPTS,
): SemanticsNodeInteraction {
    val all = onAllNodes(hasScrollAction())
    val nodes = all.fetchSemanticsNodes()
    if (nodes.isEmpty()) return assertAnywhere(target, "مفيش حاوية قابلة للسكرول في الشجرة")
    val order = nodes.indices.sortedByDescending { n -> nodes[n].size.width.toLong() * nodes[n].size.height.toLong() }
    var attempts = 0
    var containers = 0
    for (i in order) {
        if (attempts >= maxAttempts) break
        val sc = all[i]
        containers++
        if (visible(sc, target)) return sc
        while (attempts < maxAttempts) {
            attempts++
            scrollOneScreen(sc)
            if (visible(sc, target)) return sc
        }
    }
    return assertAnywhere(
        target,
        "بعد $attempts محاولة على $containers حاوية (من ${nodes.size}) والسقف $maxAttempts",
    )
}

/**
 * 2026-12-22 (وكيل التستات): «مش موجود في الشجرة» مش تشخيص.
 *
 * مقيس على شارد ١٠ (رن ٥٠٩٥١٥٨٢٣٧٠): ٢٨ تست `home_*` فشلوا كلهم بـ«صفر مطابقة»، والرسالة ما كانتش
 * بتقول **إيه** اللي على الشاشة — فاتصرف وقت في فرضيتين (شاشة استيراد · تسريب حالة) من غير دليل.
 * السطر ده بيطبع التاجات الموجودة فعلًا، فأول فشل في أي رن جاي يقول على أي شاشة إحنا.
 */
private fun SemanticsNodeInteractionsProvider.tagsOnScreen(limit: Int = 30): String {
    val tags = LinkedHashSet<String>()
    val nodes = onAllNodes(
        SemanticsMatcher("عقدة ليها تاج") { it.config.getOrNull(SemanticsProperties.TestTag) != null }
    ).fetchSemanticsNodes()
    for (n in nodes) {
        val t = n.config.getOrNull(SemanticsProperties.TestTag) ?: continue
        if (tags.add(t) && tags.size >= limit) break
    }
    return if (tags.isEmpty()) "(صفر تاج في الشجرة كلها — مفيش واجهة مرسومة أصلًا)" else tags.joinToString(", ")
}

/**
 * آخر فرصة قبل الفشل: الهدف موجود في الشجرة بس بره الحاويات اللي لفّيناها (شريط علوي، فوتر، حوار)؟
 * لو موجود بنرجّعه — ده «موجود على الشاشة» بمعنى المستخدم. ولو مش موجود الرسالة بتقول كده صراحة.
 */
private fun SemanticsNodeInteractionsProvider.assertAnywhere(
    target: SemanticsMatcher,
    what: String,
): SemanticsNodeInteraction {
    val hits = onAllNodes(target).fetchSemanticsNodes().size
    if (hits == 1) {
        println("SCROLL_FOUND_OUTSIDE_CONTAINER «${target.description}»")
        return onAllNodes(target)[0]
    }
    throw AssertionError(
        "الهدف «${target.description}» مش موجود في الشجرة — $what، وعدد المطابقات في الشجرة كلها $hits. " +
            "لو الهدف عنصر اختياري، التست لازم يتأكد إنه موجود قبل ما يسكرّل عليه. " +
            "· التاجات اللي على الشاشة فعلًا: " + tagsOnScreen()
    )
}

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
