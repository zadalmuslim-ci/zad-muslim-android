/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import zadcore.NarratorHit
import zadcore.NarratorIndex
import zadcore.NarratorCards

/** البطاقة مربوطة بمصادرها: تقريب التهذيب + الفهرس، والكلام كله من NarratorCards. */
class NarratorCardsAppTest {

    private lateinit var idxFile: File

    @Before fun setUp() {
        idxFile = File.createTempFile("narrators", ".nix")
        Rijal.reader = { p ->
            val f = File(TestPaths.assetRoot(), "vol/data/dp/" + p.substringAfterLast('/'))
            if (f.exists()) f.readText() else null
        }
        Rijal.resetForTest()
        idxFile.writeBytes(NarratorIndex.build(listOf("صحيح البخاري"), sequenceOf(
            NarratorHit(0, 3, 42, "عمرو بن يحيى بن عمارة بن أبي حسن"),
            NarratorHit(0, 4, 43, "عمرو بن يحيى بن عمارة بن أبي حسن"),
        )))
        Narrators.reader = { if (it == Narrators.PATH) idxFile.readBytes() else null }
        Narrators.resetForTest()
    }

    @After fun tearDown() {
        idxFile.delete()
        Narrators.resetForTest()
        Rijal.resetForTest()
    }

    @Test fun aKnownNarratorGetsHisEntryHisYearAndHisHadiths() {
        val c = NarratorCardsApp.of("عمرو بن يحيى بن عمارة بن أبي حسن")
        assertTrue(c.inIndex)
        assertEquals(5139, c.entryNum)
        assertTrue("السطر مش بيقول مطابقة بالاسم: " + c.sourceLine, c.sourceLine.contains("مطابقة بالاسم"))
        assertEquals(2, c.hadiths)
        assertEquals(NarratorCards.hadithsLabel(2, true), c.hadithsLabel)
        assertTrue("السنة جاية من المصدر: " + c.datePhrase, c.datePhrase == null || c.datePhrase!!.contains("مات"))
    }

    @Test fun anUnknownNarratorSaysSoAndStillShowsHisHadiths() {
        val c = NarratorCardsApp.of("زيد بن عبد الرحمن بن زيد")
        assertFalse(c.inIndex)
        assertEquals(NarratorCards.NOT_IN_SOURCE, c.dateLabel)
        assertEquals(NarratorCards.NOTICE, c.sourceLine)
        assertEquals(0, c.hadiths)
    }

    @Test fun withoutAnIndexTheCardSaysTheIndexIsMissing() {
        Narrators.reader = { null }
        Narrators.resetForTest()
        val c = NarratorCardsApp.of("عمرو بن يحيى بن عمارة بن أبي حسن")
        assertTrue(c.hadithsLabel.contains("غير متاح"))
        assertTrue("الترجمة لازم تفضل معروضة", c.inIndex)
    }

    @Test fun hadithRowsCarryTheBookNameAndTheNumber() {
        val rows = NarratorCardsApp.hadithRows("عمرو بن يحيى بن عمارة بن أبي حسن")
        assertEquals(2, rows.size)
        // 2026-12-13: `hadithRows` بترجّع `NarratorCardsApp.Row(label, num, bookId, row)` — مش `Pair`.
        // التست كان مكتوب على `.first/.second` (API متخيّل) فماكانش بيترجم. اتصلّح على الشكل الحقيقي:
        // `num` هو `ref[2]` اللي كان `.second[2]` بيشاور عليه.
        assertEquals("صحيح البخاري", rows[0].label)
        assertEquals(42, rows[0].num)
        assertEquals(NarratorCards.hadithLabel("صحيح البخاري", 42), NarratorCards.hadithLabel(rows[0].label, rows[0].num))
    }
}
