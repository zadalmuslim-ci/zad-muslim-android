/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * شاشة `needs_source` بتعرض رسالة — **مش حاسبة ومش أرقام**.
 * والشرط التاني: كل معرّف في القايمة لازم يكون شاشة مسجّلة فعلًا (مفيش معرّف مخترع).
 */
class UdNeedsSourceTest {

    @Test fun theThreeSourceScreensAreExactlyTheOnes() {
        assertEquals(setOf("b20Mawarith", "b8MirathTree", "b7Calc"), UdNeedsSource.IDS)
    }

    @Test fun everyNeedsSourceScreenShowsAMessageAndNoNumbers() {
        for (id in UdNeedsSource.IDS) {
            assertEquals(UdNeedsSource.MESSAGE, UdNeedsSource.message(id))
            assertNull("$id لازم ما يعرضش أرقام — UdSummary رجّع سطر", UdSummary.of(id))
        }
    }

    @Test fun everyNeedsSourceIdIsADeclaredScreen() {
        val declared = UserDataSpecs.ALL.map { it.id }.toSet()
        assertEquals(emptySet<String>(), UdNeedsSource.IDS - declared)
    }

    @Test fun theMessageSaysItIsNotAvailableYet() {
        assertTrue(UdNeedsSource.MESSAGE.contains("غير متاح بعد"))
        assertTrue(UdNeedsSource.MESSAGE.contains("مصدر معتمد"))
    }

    @Test fun otherScreensAreNotAffected() {
        assertNull(UdNeedsSource.message("meds"))
        assertNull(UdNeedsSource.message("budget"))
    }
}
