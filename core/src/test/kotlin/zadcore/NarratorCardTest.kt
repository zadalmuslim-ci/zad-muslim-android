/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** كلام الشاشة عن الراوي: كل فرع منصوص، وصفر خانة فاضية وصفر تخمين. */
class NarratorCardTest {

    private fun entry(num: Int = 5139, phrase: String? = "ثقة من السادسة", byName: Boolean = true) =
        NarratorCards.Entry(num, "عمرو بن يحيى بن عمارة المازني المدني", phrase, "rijal_taqrib_2.js", byName)

    private fun death(status: String, year: Int? = null) = DeathYear(
        year,
        status == DeathYears.APPROX,
        if (status == DeathYears.ABSENT) null else "مات سنة ست وثلاثين",
        status,
    )

    @Test fun aNarratorOutsideTheSourceSaysSoAndShowsNoDate() {
        val c = NarratorCards.of("زيد بن مجهول", null, death(DeathYears.ABSENT), 0)
        assertFalse(c.inTaqrib)
        assertEquals(NarratorCards.NOT_IN_SOURCE, c.dateLabel)
        assertNull(c.datePhrase)
        assertEquals(NarratorCards.NOTICE, c.sourceLine)
    }

    @Test fun anExactYearShowsTheHijriYear() {
        val c = NarratorCards.of("عمرو بن يحيى", entry(), death(DeathYears.EXACT, 73), 12)
        assertTrue(c.inTaqrib)
        assertEquals("ت 73هـ", c.dateLabel)
        assertEquals(12, c.hadiths)
        assertTrue(c.sourceLine.contains("مطابقة بالاسم"))
        assertTrue(c.sourceLine.contains("5139"))
        assertTrue(c.sourceLine.contains("«ثقة من السادسة»"))
    }

    @Test fun anEntryWithoutAYearSaysTheYearIsNotInTheSource() {
        val c = NarratorCards.of("عمرو بن يحيى", entry(), death(DeathYears.ABSENT), 3)
        assertEquals(NarratorCards.NO_YEAR, c.dateLabel)
        assertNull(c.datePhrase)
    }

    @Test fun aHedgedYearIsNotTurnedIntoANumber() {
        val c = NarratorCards.of("عمرو بن يحيى", entry(), death(DeathYears.APPROX), 3)
        assertEquals(NarratorCards.HEDGED_YEAR, c.dateLabel)
        assertTrue(c.datePhrase!!.contains("مات سنة"))
    }

    @Test fun anEntryWithNoRankInTheSourceDoesNotInventOne() {
        val c = NarratorCards.of("عمرو بن يحيى", entry(phrase = null), death(DeathYears.EXACT, 73), 1)
        assertEquals(NarratorCards.NOTICE, c.sourceLine)
        assertEquals("ت 73هـ", c.dateLabel)
    }

    @Test fun theHadithCountLineSaysWhatIsTrue() {
        assertEquals("عدد أحاديثه في المكتبة: 12", NarratorCards.of("x", entry(), death(DeathYears.EXACT, 73), 12).hadithsLabel)
        assertEquals("فهرس الرواة غير متاح", NarratorCards.of("x", entry(), death(DeathYears.EXACT, 73), 0, indexAvailable = false).hadithsLabel)
        assertEquals("مفيش حديث مسجَّل له في الفهرس", NarratorCards.of("x", entry(), death(DeathYears.EXACT, 73), 0).hadithsLabel)
        assertEquals("صحيح البخاري · حديث 42", NarratorCards.hadithLabel("صحيح البخاري", 42))
    }

    @Test fun aLiteralMatchIsNotLabelledAsByName() {
        val c = NarratorCards.of("عمرو بن يحيى", entry(byName = false), death(DeathYears.EXACT, 73), 1)
        assertFalse("السطر ما يقولش مطابقة بالاسم على مطابقة حرفية", c.sourceLine.contains("مطابقة بالاسم"))
    }
}
