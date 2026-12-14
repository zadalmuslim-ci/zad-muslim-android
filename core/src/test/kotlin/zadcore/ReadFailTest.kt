/* © زاد المسلم · 2026 */
package zadcore

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * عدّاد القراءات الفاشلة (2026-12-14).
 *
 * الشرط اللي بيتقاس: الفشل **يتعدّ، ويتسمّى، ويتعرض** — والعدّاد مايتسقّفش بعدد المداخل المحفوظة.
 * قبل التغيير ده كل مسار قراءة فاشل كان بيرجّع `null`/`emptyList()` والفرق بين «مفيش حاجة» و«مش قادر أقرا»
 * كان ضايع على الشاشة.
 */
class ReadFailTest {

    @Before fun setUp() { ReadFail.resetForTest(); ReadFail.onFault = null }
    @After fun tearDown() { ReadFail.resetForTest(); ReadFail.onFault = null }

    @Test fun aFailureIsCountedNamedAndShown() {
        assertEquals(0, ReadFail.count)
        assertNull("قبل أي فشل مفيش سطر", ReadFail.lineOrNull())

        val why = ReadFail.fail("zsi.table", "zsi_keys.tsv", "rootLoader رجّع null")

        assertEquals(1, ReadFail.count)
        assertTrue("السبب الراجع للمستدعي لازم يسمّي الموضع: $why", why.contains("zsi.table"))
        val last = ReadFail.lastOrNull()
        assertNotNull(last)
        assertEquals("zsi_keys.tsv", last!!.what)
        assertTrue("السطر لازم يقول العدد والاسم", ReadFail.line().contains("1") && ReadFail.line().contains("zsi.table"))
        assertTrue(ReadFail.lineOrNull()!!.contains("zsi_keys.tsv"))
    }

    @Test fun everyFailureReachesTheLogHook() {
        val seen = ArrayList<String>()
        ReadFail.onFault = { seen.add(it) }
        ReadFail.fail("a", "one", "x")
        ReadFail.fail("b", "two", "y")
        assertEquals(2, seen.size)
        assertTrue(seen[1].contains("two"))
    }

    @Test fun theCountIsNotCappedByTheKeptList() {
        repeat(ReadFail.KEEP + 7) { ReadFail.fail("t", "w" + it, "y") }
        assertEquals("العدّاد لازم يعدّ كل فشل، والقائمة بس هي اللي بتتسقّف", ReadFail.KEEP + 7, ReadFail.count)
        assertEquals(ReadFail.KEEP, ReadFail.snapshot().size)
        assertEquals("آخر مدخل محفوظ هو الأحدث", "w" + (ReadFail.KEEP + 6), ReadFail.lastOrNull()!!.what)
    }
}
