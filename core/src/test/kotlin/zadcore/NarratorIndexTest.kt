/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** فهرس الرواة: بناء وقراءة وبحث، وحجمه على الأعداد الحقيقية. */
class NarratorIndexTest {

    @Test fun roundTripKeepsEveryHadithOfANarrator() {
        val rows = sequenceOf(
            NarratorHit(0, 5, 42, "نافع"), NarratorHit(0, 9, 7, "مالك"),
            NarratorHit(1, 3, 100, "نافع"), NarratorHit(2, 1, 5, "الزهري"),
        )
        val idx = NarratorIndex.read(NarratorIndex.build(listOf("صحيح البخاري", "صحيح مسلم", "الموطأ"), rows))
        assertEquals(3, idx.keyCount)
        assertEquals(4, idx.entryCount)
        val h = idx.hadiths("نافع")
        assertEquals(2, h.size)
        assertEquals(0, h[0][0]); assertEquals(5, h[0][1]); assertEquals(42, h[0][2])
        assertEquals(1, h[1][0]); assertEquals(3, h[1][1]); assertEquals(100, h[1][2])
        assertTrue(idx.hadiths("مش موجود").isEmpty())
    }

    @Test fun namesAreNormalisedBeforeTheyAreIndexed() {
        val idx = NarratorIndex.read(NarratorIndex.build(listOf("ب"), sequenceOf(NarratorHit(0, 1, 1, "أبي هريرة"), NarratorHit(0, 2, 2, "ابي هريره"))))
        assertEquals(1, idx.keyCount)
        assertEquals(2, idx.entryCount)
        assertEquals(2, idx.hadiths("أبي هريرة").size)
    }

    @Test fun theSameRowIsNotCountedTwice() {
        val idx = NarratorIndex.read(NarratorIndex.build(listOf("ب"), sequenceOf(NarratorHit(0, 1, 9, "نافع"), NarratorHit(0, 1, 9, "نافع"))))
        assertEquals(1, idx.entryCount)
    }

    @Test fun theIndexCarriesItsOwnBookNames() {
        val idx = NarratorIndex.read(NarratorIndex.build(listOf("صحيح البخاري", "صحيح مسلم"), sequenceOf(NarratorHit(1, 7, 3, "نافع"))))
        assertEquals(2, idx.bookCount)
        assertEquals("صحيح مسلم", idx.bookLabel(1))
        assertEquals("", idx.bookLabel(9))
        assertEquals(1, idx.hadiths("نافع")[0][0])
    }

    @Test fun prefixSearchFindsNarrators() {
        val idx = NarratorIndex.read(NarratorIndex.build(listOf("ب"), sequenceOf(NarratorHit(0, 1, 1, "مالك بن أنس"), NarratorHit(0, 2, 2, "مالك بن مغول"))))
        assertEquals(2, idx.keysStartingWith("مالك").size)
    }

    @Test fun theSizeAtRealNumbersFitsTheCeiling() {
        // الأعداد الحقيقية المقيسة: ١٢٬٠٥٥ راويًا مطابقًا و١٨٧٬٦٥٩ موضعًا. بنولّد نفس الحجم ونقيس البايتات.
        val keys = 12055
        val entries = 187659
        val seq = sequence {
            for (i in 0 until entries) {
                val k = "راوي رقم " + (i % keys) + " بن عبد الله"
                yield(NarratorHit(i % 27, i % 40000, i % 9000, k))
            }
        }
        val bytes = NarratorIndex.build(listOf("كتاب"), seq)
        val idx = NarratorIndex.read(bytes)
        assertEquals(keys, idx.keyCount)
        assertEquals(entries, idx.entryCount)
        println("NARRATOR_INDEX bytes=" + bytes.size + " keys=" + idx.keyCount + " entries=" + idx.entryCount)
        assertTrue("الفهرس كبر: " + bytes.size, bytes.size < 4 * 1024 * 1024)
    }
}
