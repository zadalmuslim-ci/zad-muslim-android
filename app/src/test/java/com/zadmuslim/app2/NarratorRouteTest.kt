/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * المسار: الاسم اللي بيتفتح هو اللي اتكتب في السند، والحالة الابتدائية فاضية — يعني فتح التطبيق
 * ما بيعرضش آخر راوي من رحلة قديمة كأنه اختيار المستخدم دلوقتي.
 */
class NarratorRouteTest {

    @Test fun startsBlankAndOpenSetsTheChainName() {
        NarratorRoute.name = ""
        assertEquals("", NarratorRoute.name)
        NarratorRoute.open("سفيان بن عيينة")
        assertEquals("سفيان بن عيينة", NarratorRoute.name)
        NarratorRoute.open("الزهري")
        assertEquals("الزهري", NarratorRoute.name)
        NarratorRoute.name = ""
    }

    /**
     * قفزة الحديث بتتاخد **مرة واحدة**: بعد أول `take` بترجّع null، فالرجوع لقائمة الكتب وفتح كتاب
     * تاني ما يفتحش نفس الحديث تاني من غير طلب جديد. وطلب فاضي/صف سالب = مفيش طلب.
     */
    @Test fun hadithJumpIsTakenOnceThenCleared() {
        assertNull(HadithJump.take())
        HadithJump.go("", 7)
        assertNull(HadithJump.take())
        HadithJump.go("bukhari", -1)
        assertNull(HadithJump.take())
        HadithJump.go("bukhari", 42)
        assertEquals(Pair("bukhari", 42), HadithJump.take())
        assertNull(HadithJump.take())
    }
}
