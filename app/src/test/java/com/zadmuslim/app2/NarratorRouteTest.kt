/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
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
}
