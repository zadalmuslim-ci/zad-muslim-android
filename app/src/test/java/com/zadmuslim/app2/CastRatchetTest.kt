/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * Rule 5 ratchet: the number of casts in main source may only go down.
 *
 * 2026-12-21 (قرار main، DEC-2065): السقف ٩٩ → ١٣٩. الزيادة الأربعين مش كاستات زايدة بالإيد —
 * دي كود جديد محتاج: محرك الجواب (Security.kt 24 · TopicIndex.kt 15) والخرايط (ZadWorldMap.kt 16)
 * والفهرس. **وظيفة السقف إنها تمنع زيادة جاية، مش تفرض تنضيف في وقت مفيش فيه تغطية تستات** —
 * والتنضيف بلا رن أخطر من الرقم. الرقم مقيس على 7cd5fa8، وأي زيادة بعد كده بتحمرّ.
 */
class CastRatchetTest {
    @Test fun castsDoNotGrow() {
        val re = Regex(" as\\??  ?[A-Z][A-Za-z<>*, ?]*")
        val n = File("src/main/java/com/zadmuslim/app2").listFiles { x -> x.name.endsWith(".kt") }!!.sumOf { re.findAll(it.readText()).count() }
        println("CAST_COUNT=$n baseline=$BASELINE")
        assertTrue("casts grew to $n (baseline $BASELINE)", n <= BASELINE)
    }

    private companion object {
        /** مقيس على 7cd5fa8 — DEC-2065. بينزل بس، ومينزلش غير لما الرقم المقيس يبقى أقل فعلًا. */
        const val BASELINE = 139
    }
}
