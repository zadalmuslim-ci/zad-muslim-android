/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Rule 5 ratchet: the number of casts in main source may only go down. Baseline measured 20:32. */
class CastRatchetTest {
    @Test fun castsDoNotGrow() {
        val re = Regex(" as\\??  ?[A-Z][A-Za-z<>*, ?]*")
        val n = File("src/main/java/com/zadmuslim/app2").listFiles { x -> x.name.endsWith(".kt") }!!.sumOf { re.findAll(it.readText()).count() }
        println("CAST_COUNT=$n baseline=99")
        assertTrue("casts grew to $n (baseline 99)", n <= 99)
    }
}
