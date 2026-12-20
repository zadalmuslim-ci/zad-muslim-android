/* © زاد المسلم · 2026 */
package zadcore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ترحيل الجدول القديم (`srs_<id>`) لجدول [Hifz] الواحد — JVM خالص.
 *
 * اللي بيتقاس هنا هو اللي العيب كان بيضيّعه: الفاصل والتكرارات والاستحقاق لازم يوصلوا
 * زي ما هم، والعنصر الموجود في الجدول الجديد ما بيترجعش لورا، والسطر التالف ما بيتحوّلش
 * لتقدّم مخترع. الترحيل بيتنفّذ مرتين في تست عشان يثبت إنه idempotent.
 */
class HifzLegacyTest {

    private val today = Khatma.toEpochDay(2026, 12, 12)

    @Test fun aValidLegacyLineKeepsItsIntervalRepsAndDueDate() {
        val it = HifzLegacy.item("2:255", "250|6|2|2026-12-20|4", today)
        assertNotNull("سطر سليم ما اترفضش", it)
        it!!
        assertEquals("الاستحقاق زي ما هو", Khatma.toEpochDay(2026, 12, 20), it.due)
        assertEquals("الفاصل", 6, it.interval)
        assertEquals("التكرارات", 2, it.reps)
        assertEquals("آخر تقييم", 4, it.lastGrade)
        assertEquals("ease 2.5", 2.5, it.ease, 0.0001)
        assertEquals("نوع الآية", Hifz.Kind.AYAH, it.kind)
        assertEquals("المعرّف يفضل مقروء", "2:255", it.title)
    }

    @Test fun theLadderStartsFromTheStoredIntervalNotFromZero() {
        val it = HifzLegacy.item("2:255", "250|21|4|2026-12-20|4", today)!!
        assertEquals("فاصل ٢١ = الدرجة الرابعة", 3, HifzLadder.stepOf(it.interval))
        assertEquals("النجاح الجاي ٦٠", 60, HifzLadder.daysOf(HifzLadder.stepFor(it.reps, it.interval)))
    }

    @Test fun aLessonIdBecomesAMatnWithTheLessonName() {
        val it = HifzLegacy.item("lesson:الأربعون-الحديث-الثالث", "200|3|1|2026-12-13|3", today)!!
        assertEquals(Hifz.Kind.MATN, it.kind)
        assertEquals("الأربعون-الحديث-الثالث", it.title)
    }

    @Test fun anUnknownIdShapeBecomesAMatnWithoutInventingAKind() {
        val it = HifzLegacy.item("باب-الطهارة", "150|1|0|2026-12-12|1", today)!!
        assertEquals(Hifz.Kind.MATN, it.kind)
        assertEquals("باب-الطهارة", it.title)
    }

    @Test fun aMalformedLineIsRejectedAndNeverBecomesANewDueItem() {
        assertNull("خانات ناقصة", HifzLegacy.item("x", "250|1|0|2026-12-12", today))
        assertNull("ease مش رقم", HifzLegacy.item("x", "abc|1|0|2026-12-12|1", today))
        assertNull("تاريخ مش تاريخ", HifzLegacy.item("x", "250|1|0|2026-13-40|1", today))
        assertNull("تقييم برّه ٠–٥", HifzLegacy.item("x", "250|1|0|2026-12-12|9", today))
        assertNull("معرّف فاضي", HifzLegacy.item("  ", "250|1|0|2026-12-12|1", today))
    }

    @Test fun easeIsClampedToTheRangeTheOldStoreUsed() {
        val low = HifzLegacy.item("x", "10|1|0|2026-12-12|1", today)!!
        assertEquals("ease تحت الحد", 1.3, low.ease, 0.0001)
        val high = HifzLegacy.item("x", "999|1|0|2026-12-12|1", today)!!
        assertEquals("ease فوق الحد", 2.5, high.ease, 0.0001)
    }

    @Test fun negativeIntervalAndRepsAreTreatedAsZero() {
        val it = HifzLegacy.item("x", "250|-3|-1|2026-12-12|1", today)!!
        assertEquals(0, it.interval)
        assertEquals(0, it.reps)
    }

    @Test fun anOverdueItemStaysOverdueAfterMigration() {
        val it = HifzLegacy.item("x", "250|3|1|2026-12-01|3", today)!!
        assertTrue("متأخر", it.due < today)
        assertEquals(11, Hifz.overdueDays(it, today))
    }

    @Test fun migrationIsIdempotentSoAnInterruptedRunLosesNothing() {
        val legacy = listOf("a" to "250|1|0|2026-12-12|1", "b" to "200|3|1|2026-12-13|3")
        val once = HifzLegacy.migrate(legacy, emptyList(), today)
        assertEquals("الاتنين دخلوا", 2, once.adopted)
        assertEquals(0, once.rejected)
        val twice = HifzLegacy.migrate(legacy, once.items, today)
        assertEquals("مفيش نسخة تانية", 0, twice.adopted)
        assertEquals("العدد ما اتضاعفش", 2, twice.items.size)
    }

    @Test fun theNewerItemWinsAndIsNotRolledBack() {
        val existing = listOf(Hifz.newItem(Hifz.Kind.AYAH, "2:255", "2:255", today))
            .map { Hifz.review(it, Hifz.TOP_GRADE, today) }
        val migrated = HifzLegacy.migrate(listOf("2:255" to "150|1|0|2026-12-12|0"), existing, today)
        assertEquals("مش اتضاف", 0, migrated.adopted)
        assertEquals("نفس العنصر", 1, migrated.items.size)
        assertEquals("التقدّم الجديد فضل", existing[0].reps, migrated.items[0].reps)
    }

    @Test fun corruptLinesAreCountedAndTheRestStillMove() {
        val legacy = listOf("a" to "250|1|0|2026-12-12|1", "b" to "تالف")
        val m = HifzLegacy.migrate(legacy, emptyList(), today)
        assertEquals(1, m.adopted)
        assertEquals(1, m.rejected)
        assertEquals("السليم وصل", 1, m.items.size)
    }
}
