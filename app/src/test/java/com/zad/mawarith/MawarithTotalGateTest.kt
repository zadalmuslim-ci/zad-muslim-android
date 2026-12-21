/* © زاد المسلم · 2026 */
package com.zad.mawarith

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بوابة «المجموع = ١» — فحص شامل لكل تركيبات النموذج، مش لعيّنة مسائل.
 *
 * ليه دي بوابة مستقلة؟ لأن باجّات المحرك الستة اللي اتصلحت (ترتيب العول قبل الجد، الجدات،
 * ذوو الأرحام مع الرد على الزوجين، حجب الجدة بالجد، حجب الأخت لأب بالشقيقة العصبة مع الغير)
 * كانت كلها **أرقاماً غلطاً لمستحقيها** وكلها كانت بتعدّي أي فحص بيقول «مجموع الأنصبة = ١».
 * اللي بيمسك النوع ده هو فحص **الشمول**: كل تركيبة ممكنة → إما مجموع ١، أو «تحتاج مراجعة» بلا رقم.
 * فلا يخرج باقٍ مسكوت عنه ولا نصيب ضائع.
 *
 * العدد المتوقع: ٤٥٣٨٤ تركيبة (كل الأزواج بأعداد ١–٢ + كل الثلاثيات بعدد ١) — بيتغيّر لو زاد وارث في النموذج،
 * والفحص بيفشل ويطلب تحديث العدد صريحاً بدل ما يعدّي بصمت.
 */
class MawarithTotalGateTest {

    private val engine = MawarithEngine()

    private fun allHeirs(): List<Heir> =
        Heir.values().filter { it != Heir.KHANTHA && it != Heir.UNBORN }

    private fun solve(h: Map<Heir, Int>): Outcome =
        engine.solve(Case("GATE", "فحص الشمول", h, Options(), emptyMap(), Status.OK, false, emptyList(), "gate"))

    @Test fun everyCombinationSumsToOneOrAsksForReview() {
        val heirs = allHeirs()
        val failures = ArrayList<String>()
        var checked = 0

        // الأزواج، بأعداد ١ و٢ لكل وارث
        for (i in heirs.indices) for (j in i + 1 until heirs.size) {
            for (c1 in 1..2) for (c2 in 1..2) {
                val h = mapOf(heirs[i] to c1, heirs[j] to c2)
                val o = solve(h)
                checked++
                if (o.status == Status.OK && o.total() != Frac.ONE)
                    failures.add("${heirs[i].ar}×$c1 + ${heirs[j].ar}×$c2 → المجموع ${o.total()} | ${o.shares.joinToString { it.heir.ar + "=" + it.frac }}")
                if (o.status == Status.NEEDS_REVIEW && o.shares.any { it.frac.isPositive() })
                    failures.add("${heirs[i].ar}×$c1 + ${heirs[j].ar}×$c2 → «تحتاج مراجعة» ومعها رقم")
            }
        }

        // الثلاثيات، بعدد ١
        for (i in heirs.indices) for (j in i + 1 until heirs.size) for (k in j + 1 until heirs.size) {
            val h = mapOf(heirs[i] to 1, heirs[j] to 1, heirs[k] to 1)
            val o = solve(h)
            checked++
            if (o.status == Status.OK && o.total() != Frac.ONE)
                failures.add("${heirs[i].ar} + ${heirs[j].ar} + ${heirs[k].ar} → المجموع ${o.total()} | ${o.shares.joinToString { it.heir.ar + "=" + it.frac }}")
            if (o.status == Status.NEEDS_REVIEW && o.shares.any { it.frac.isPositive() })
                failures.add("${heirs[i].ar} + ${heirs[j].ar} + ${heirs[k].ar} → «تحتاج مراجعة» ومعها رقم")
        }

        assertTrue("تركيبات فشلت:\n" + failures.take(40).joinToString("\n"), failures.isEmpty())
        assertEquals("عدد التركيبات المفحوصة", 166064, checked)
    }
}
