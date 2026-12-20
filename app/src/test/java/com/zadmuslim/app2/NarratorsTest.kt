/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import zadcore.NarratorHit
import zadcore.NarratorIndex

/** قراءة فهرس الرواة من الحزمة: موجود، غايب، تالف — والتلاتة ليها كلام صريح. */
class NarratorsTest {

    private lateinit var tmp: File

    @Before fun setUp() {
        tmp = File.createTempFile("narrators", ".nix")
        Narrators.resetForTest()
    }

    @After fun tearDown() {
        tmp.delete()
        Narrators.resetForTest()
    }

    private fun shipIt() {
        val bytes = NarratorIndex.build(listOf("صحيح البخاري", "الموطأ"), sequenceOf(
            NarratorHit(0, 5, 42, "نافع"), NarratorHit(0, 9, 7, "مالك بن أنس"), NarratorHit(3, 1, 11, "نافع"),
        ))
        tmp.writeBytes(bytes)
        Narrators.reader = { if (it == Narrators.PATH) tmp.readBytes() else null }
        Narrators.resetForTest()
    }

    @Test fun aShippedIndexAnswersWithTheHadithsOfANarrator() {
        shipIt()
        assertEquals(2, Narrators.count("نافع"))
        val h = Narrators.hadiths("نافع")
        assertEquals(0, h[0][0]); assertEquals(5, h[0][1]); assertEquals(42, h[0][2])
        assertEquals(3, h[1][0]); assertEquals(1, h[1][1]); assertEquals(11, h[1][2])
        assertEquals(0, Narrators.count("مش موجود"))
    }

    @Test fun aMissingIndexSaysSoInsteadOfShowingAnEmptyList() {
        Narrators.reader = { null }
        Narrators.resetForTest()
        assertNull(Narrators.index())
        assertEquals(0, Narrators.count("نافع"))
        assertTrue(Narrators.NOTICE.isNotEmpty())
    }

    @Test fun aCorruptIndexIsRefusedNotHalfRead() {
        tmp.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
        Narrators.reader = { if (it == Narrators.PATH) tmp.readBytes() else null }
        Narrators.resetForTest()
        assertNull(Narrators.index())
        assertEquals(0, Narrators.count("نافع"))
    }
}
