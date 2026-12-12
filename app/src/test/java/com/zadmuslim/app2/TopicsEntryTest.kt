/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * الفهرس الموضوعي لازم يكون له مدخل ظاهر، مش بس مسجّل.
 *
 * التسجيل لوحده مش دليل: الشاشة كانت مسجّلة ومالهاش زرار. التست بيقيس **قايمة اللي بيتعرض فعلًا**
 * على الرئيسية ([homePages] هي اللي بتقسّم الشاشات لتايلات) — لو حد فلتر `topics` من الرئيسية،
 * التست يفشل حتى لو الشاشة لسه في [Registry].
 */
class TopicsEntryTest {
    @Test fun topicsIsRegistered() {
        assertTrue(Registry.all().any { it.id == "topics" })
    }

    @Test fun topicsIsOnTheHomeTilesForEveryLayout() {
        val defs = Registry.all()
        for (layout in HomeLayout.values()) {
            val shown = homePages(defs, layout).flatten().map { it.id }
            assertTrue("الفهرس الموضوعي مش على الرئيسية في التخطيط " + layout.name, "topics" in shown)
        }
    }
}
