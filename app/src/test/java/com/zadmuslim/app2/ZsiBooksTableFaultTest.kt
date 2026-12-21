/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.After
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
 * `ZsiBooks.loadTable` — أخطر مسار فقدان بيانات في الجرد (2026-12-14).
 *
 * العيب اللي اتقاس: `tableLoaded = true` كانت بتتعلّم **قبل** المحاولة. أول فشل — عابر أو دائم — بيتخزّن
 * كأن الجدول اتقرأ، والجدول بيفضل فاضي للأبد: كل مفتاح «مش موجود» ⇒ المكتبة كلها تبان مقفولة،
 * والسبب في errors.log لوحده.
 *
 * التست بيثبت تلات حاجات:
 * 1. جدول مش مقروء ⇒ سبب مسمّى (`tableFault`) مش `null`.
 * 2. الفشل بيتعدّ في [ReadFail] باسمه.
 * 3. الفشل **مش بيتخزّن**: محاولة تانية بعد ما الأصل يبقى مقروء بتنجح بلا `forgetTableForTest`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ZsiBooksTableFaultTest {

    private var hadLoader: ((String) -> String?)? = null

    @Before fun setUp() {
        hadLoader = BookPack.rootLoader
        ZsiBooks.forgetTableForTest()
        ReadFail.resetForTest()
    }

    @After fun tearDown() {
        BookPack.rootLoader = hadLoader
        ZsiBooks.forgetTableForTest()
        ReadFail.resetForTest()
    }

    @Test fun aTableThatWillNotLoadIsNamedNotSilentlyEmpty() {
        BookPack.rootLoader = { null }
        val fault = ZsiBooks.tableFault()
        assertNotNull("جدول مش مقروء لازم يرجّع سببًا، مش null", fault)
        assertTrue("السبب لازم يسمّي الأصل اللي دوّر عليه: $fault", fault!!.contains("zsi_keys.tsv"))
        assertEquals("الجدول مش مقروء ⇒ صفر مفتاح", 0, ZsiBooks.tableKeyCount())
        assertEquals("الفشل لازم يتعدّ مرة واحدة", 1, ReadFail.count)
        assertEquals("zsi.table", (ReadFail.lastOrNull() ?: throw AssertionError("سجل الفشل لازم يكون فيه صف لجدول zsi الفاشل")).tag)
    }

    @Test fun theFailureIsNotCachedAsRead() {
        BookPack.rootLoader = { null }
        assertNotNull(ZsiBooks.tableFault())
        // نفس الكائن، من غير أي تصفير: الأصل بقى مقروء، والمحاولة التانية لازم تنجح.
        BookPack.rootLoader = { "# keys=1\nk1\tb1\t1\tf1" }
        assertNull("الفشل العابر مايتخزّنش كـ«الجدول اتقرأ»", ZsiBooks.tableFault())
        assertEquals(1, ZsiBooks.tableKeyCount())
        assertEquals("نجاح بعد فشل مايزوّدش العدّاد", 1, ReadFail.count)
    }

    @Test fun aTableThatLoadsButHoldsNoKeyIsAFaultNotAnEmptyLibrary() {
        BookPack.rootLoader = { "# keys=0\n" }
        val fault = ZsiBooks.tableFault()
        assertNotNull("جدول مقروء وفاضي = عطل مسمّى، مش «مفيش كتب»", fault)
        assertTrue(fault!!.contains("zsi_keys.tsv"))
    }
}
