/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import zadcore.Hifz
import zadcore.HifzCodec
import zadcore.Khatma

/**
 * تسامح القراءة في [HifzStore] — JVM خالص بلا Robolectric وبلا أندرويد.
 *
 * الطلب: «القراءة متسامحة مع قيمة تالفة (ترجع فاضي وتتسجل، مش ترمي)». الاختبار بيدّي المخزن بايتات
 * تالفة فعلًا (مش نص فاضي) وبيتأكد من التلاتة: مفيش استثناء، النتيجة فاضية، وفي سطر في [ErrLog].
 *
 * [HifzStore.decodeDeck] و[HifzStore.decodePlan] مفصولين عن [CryptoStore] عن قصد: الحساب اللي بيتختبر
 * هنا هو نفس اللي بيشتغل على البايتات اللي طالعة من المخزن المشفّر.
 */
class HifzStoreToleranceTest {

    private fun bytes(s: String): ByteArray = s.toByteArray(Charsets.UTF_8)

    private fun logLines(): List<String> = ErrLog.snapshot()

    @Test fun aMissingDeckIsEmptyAndSilent() {
        val before = logLines().size
        assertEquals(0, HifzStore.decodeDeck(null).size)
        assertEquals(0, HifzStore.decodeDeck(ByteArray(0)).size)
        assertEquals("a missing value is not damage, so it must not be logged", before, logLines().size)
    }

    @Test fun aCorruptDeckComesBackEmptyAndIsLogged() {
        val junk = byteArrayOf(0x00, 0x01, 0x7F, -1, -2, 0x40, 0x23)
        val before = logLines().size
        val out = HifzStore.decodeDeck(junk)
        assertEquals(0, out.size)
        val lines = logLines()
        assertTrue("nothing was logged for a corrupt deck", lines.size > before)
        assertTrue("the log line does not name the feature: " + lines.last(), lines.last().contains("HIFZ"))
    }

    @Test fun aDeckWithAWrongHeaderIsEmptyAndLogged() {
        val out = HifzStore.decodeDeck(bytes("{\"items\":[]}"))
        assertEquals(0, out.size)
        assertTrue(logLines().any { it.contains("HIFZ") && it.contains("header") })
    }

    @Test fun aGoodDeckRoundTripsThroughBytes() {
        val today = 20500
        val deck = listOf(
            Hifz.newItem(Hifz.Kind.SURAH, "سورة الملك", "١-٥", today),
            Hifz.review(Hifz.newItem(Hifz.Kind.HADITH, "حديث النية", "١", today), 4, today),
        )
        val back = HifzStore.decodeDeck(bytes(HifzCodec.encode(deck)))
        assertEquals(deck, back)
    }

    @Test fun oneBrokenLineDoesNotTakeTheGoodOnesWithIt() {
        val today = 20500
        val good = Hifz.newItem(Hifz.Kind.MATN, "متن", "", today)
        val text = HifzCodec.encode(listOf(good)) + "سطر بايظ بلا حقول\n"
        val back = HifzStore.decodeDeck(bytes(text))
        assertEquals(1, back.size)
        assertEquals(good.id, back[0].id)
        assertTrue(logLines().any { it.contains("HIFZ") && it.contains("dropped") })
    }

    @Test fun aMissingPlanIsNullAndSilent() {
        val before = logLines().size
        assertNull(HifzStore.decodePlan(null))
        assertNull(HifzStore.decodePlan(ByteArray(0)))
        assertEquals(before, logLines().size)
    }

    @Test fun aCorruptPlanIsNullAndLogged() {
        assertNull(HifzStore.decodePlan(bytes("khatma1\nلا\tأرقام\tهنا\n")))
        assertTrue(logLines().any { it.contains("KHATMA") })
        assertNull(HifzStore.decodePlan(bytes("خطة مش مفهومة")))
        assertNull(HifzStore.decodePlan(byteArrayOf(0, 0, 0, 9)))
    }

    @Test fun aGoodPlanRoundTripsThroughBytes() {
        val plan = Khatma.start(targetDay = 20600, nextPage = 120, maxDailyPages = 25)
        val text = HifzStore.PLAN_HEADER + "\n" + plan.targetDay + "\t" + plan.nextPage + "\t" + plan.maxDailyPages + "\n"
        val back = HifzStore.decodePlan(bytes(text))
        assertNotNull(back)
        back as Khatma.Plan
        assertEquals(plan.targetDay, back.targetDay)
        assertEquals(plan.nextPage, back.nextPage)
        assertEquals(plan.maxDailyPages, back.maxDailyPages)
    }

    @Test fun aPlanWithAnOutOfRangePositionIsClampedNotRejected() {
        val text = HifzStore.PLAN_HEADER + "\n20600\t9999\t0\n"
        val back = HifzStore.decodePlan(bytes(text))
        assertNotNull(back)
        back as Khatma.Plan
        assertEquals(Khatma.FINISHED_PAGE, back.nextPage)
        assertEquals(1, back.maxDailyPages)
    }

    @Test fun todayIsACivilDayThatConvertsBack() {
        val t = HifzStore.today()
        val c = Khatma.civil(t)
        assertEquals(t, Khatma.toEpochDay(c[0], c[1], c[2]))
        assertTrue("today is not in this century: " + Khatma.formatDate(t), c[0] >= 2020 && c[0] <= 2100)
    }
}
