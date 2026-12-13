package com.zadmuslim.app2.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** الشرط اللي مش بيتنازل عنه: التطبيق شغال بصفر مزوّد. */
class AssistantAbsentTest {

    @Test
    fun assistant_absent_build_ok() {
        AssistantRegistry.apiKey = ""
        assertFalse("مفيش مزوّد متحمّل بلا مفتاح", AssistantRegistry.isRemoteEnabled)
        assertEquals("none", AssistantRegistry.current.id)
        assertNull(AssistantRegistry.current.review("نص تجريبي"))
    }
}
