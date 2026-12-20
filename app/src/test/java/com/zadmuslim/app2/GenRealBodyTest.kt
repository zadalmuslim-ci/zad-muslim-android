/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * بوابة المجموعة المكتوبة بالإيد في `GenScreens.kt`.
 *
 * العيب اللي البوابة اتكتبت عشانه (2026-12-13): `hifzSrs` كان ليه كومبوزابل حقيقي والفلتر بيرميه،
 * والإصلاح كان `GEN_REAL_BODY = setOf("hifzSrs")` — مجموعة بالإيد. أول شاشة جديدة ليها جسم حقيقي
 * هتتنسى منها وتختفي بصمت.
 *
 * القاعدة: `GEN_REAL_BODY` = **بالظبط** المعرّفات اللي ليها فرع `g.id == "…"` في `genDefs`.
 * أي واحد فيهم من غير التاني = فشل.
 */
class GenRealBodyTest {
    private val src = File("src/main/java/com/zadmuslim/app2/GenScreens.kt").readText()

    /** الفروع الحقيقية المقروءة من الكود نفسه — مش قايمة تانية. */
    private val branches: Set<String> =
        Regex("g\\.id == \"([A-Za-z0-9_]+)\"").findAll(src).map { it.groupValues[1] }.toSet()

    @Test fun theListIsExactlyTheRealBranches() {
        assertTrue("مفيش ولا فرع حقيقي في genDefs — الريجيكس اتكسر", branches.isNotEmpty())
        assertEquals(
            "GEN_REAL_BODY وفرع genDefs مش متطابقين — زوّد الناقص في الاتنين",
            branches,
            GEN_REAL_BODY,
        )
    }

    @Test fun theFilterActuallyUsesTheList() {
        assertTrue(
            "الفلتر مش بيقرا GEN_REAL_BODY — أي معرّف فيه مش هيتعرض",
            "it.id in GEN_REAL_BODY" in src,
        )
    }
}
