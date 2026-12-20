/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Test

/** 2026-12-11 (F11): «مفيش ملف» و«ملف مش بيتفك» كانوا نفس الـnull. التست ده بيفرّقهم. */
class StatePolicyTest {
    @Test fun aMissingFileIsFresh() = assertEquals(StatePolicy.Outcome.FRESH, StatePolicy.outcome(existed = false, opened = false))

    @Test fun anOpenedFileIsNormal() = assertEquals(StatePolicy.Outcome.OPENED, StatePolicy.outcome(existed = true, opened = true))

    @Test fun aFileThatWillNotOpenIsLostNotFresh() = assertEquals(StatePolicy.Outcome.LOST, StatePolicy.outcome(existed = true, opened = false))
}
