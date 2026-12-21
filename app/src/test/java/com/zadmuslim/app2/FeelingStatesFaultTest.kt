/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import zadcore.ReadFail

/**
 * `FeelingStates.parse` — «قائمة فاضية» كانت بتغطي تلات حالات مختلفة (2026-12-14):
 * أصل فاضي · أصل مش مفهوم · أصل مقروء وفيه صفر حالة. الشاشة كانت بتقول «مش متحمّل» للتلاتة،
 * والسبب ماكانش بيتعرف. دلوقتي كل واحدة ليها سببها، والمقروء-الفاضي مش عطل.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeelingStatesFaultTest {

    @Before fun setUp() { ReadFail.resetForTest() }

    @Test fun anEmptyAssetIsNamed() {
        assertEquals(0, FeelingStates.parse("").size)
        val f = FeelingStates.lastFault
        assertNotNull("أصل فاضي لازم يتسمّى", f)
        assertTrue("السبب لازم يقول إن الأصل فاضي: $f", f!!.contains("فاضي"))
        assertEquals(1, ReadFail.count)
    }

    @Test fun anUnreadableAssetIsNamedAsAParseFailure() {
        assertEquals(0, FeelingStates.parse("DB.feelings={\"states\":[").size)
        val f = FeelingStates.lastFault
        assertNotNull("تحليل فشل لازم يتسمّى", f)
        assertTrue("السبب لازم يقول إن التحليل فشل: $f", f!!.contains("التحليل فشل"))
        assertEquals("feelings", (ReadFail.lastOrNull() ?: throw AssertionError("سجل الفشل لازم يكون فيه صف للتحليل الفاشل")).tag)
    }

    @Test fun aReadableAssetWithNoStatesIsNotAFault() {
        // مقروء فعلًا وفيه صفر حالة = مفيش محتوى، مش فشل قراءة. الفرق ده هو اللي كان ضايع.
        assertEquals(0, FeelingStates.parse("DB.feelings={\"states\":[]};").size)
        assertNull("المقروء-الفاضي مش عطل", FeelingStates.lastFault)
        assertEquals(0, ReadFail.count)
    }
}
