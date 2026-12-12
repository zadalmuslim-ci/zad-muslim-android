package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * حالة قاموس الغريب: «المعجم مش محمّل» ≠ «الكلمة مش في المعجم».
 * الحالتان كانتا بتطلعوا نفس النص، وده نفي كاذب لما الباك مش موجود.
 */
class GharibStatusTest {

    @Test fun theTwoMessagesAreDifferent() {
        assertNotEquals(
            "«مش محمّل» و«مش في المعجم» لازم يكونوا نصين مختلفين",
            com.zadmuslim.app2.Gharib.NOT_LOADED,
            com.zadmuslim.app2.Gharib.NOT_FOUND,
        )
        assertTrue(com.zadmuslim.app2.Gharib.NOT_LOADED.isNotBlank())
    }

    @Test fun notLoadedSaysSoInsteadOfPretendingTheWordIsMissing() {
        com.zadmuslim.app2.Gharib.adopt(emptyList())
        assertEquals(
            com.zadmuslim.app2.Gharib.NOT_LOADED,
            com.zadmuslim.app2.Gharib.statusFor("أي كلمة"),
        )
    }

    @Test fun aLoadedDictionaryDistinguishesFoundFromMissing() {
        com.zadmuslim.app2.Gharib.adopt(listOf(com.zadmuslim.app2.Gharib.Entry("كلمة", "معناها")))
        assertEquals("معناها", com.zadmuslim.app2.Gharib.statusFor("كلمة"))
        assertEquals(
            com.zadmuslim.app2.Gharib.NOT_FOUND,
            com.zadmuslim.app2.Gharib.statusFor("كلمة غير موجودة"),
        )
    }
}
