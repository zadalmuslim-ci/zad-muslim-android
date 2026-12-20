/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2026-12-11: ترميز مسجد المستخدم وفكّه — المخزن المشفّر سطر واحد، وأي سطر تالف بيرجع null مش مسجد وهمي. */
class MasjidTest {

    @Test fun roundTripKeepsNameCoordinatesAndOffsets() {
        val m = Masjid("مسجد المحطة", 30.72665, 31.66842, mapOf("fajr" to 20, "dhuhr" to 14))
        val back = Masjid.decode(Masjid.encode(m))!!
        assertEquals("مسجد المحطة", back.name)
        assertEquals(30.72665, back.lat, 1e-9)
        assertEquals(31.66842, back.lon, 1e-9)
        assertEquals(20, back.offset("fajr"))
        assertEquals(14, back.offset("dhuhr"))
        assertEquals("مفيش فرق للعصر", IqamaRules.NONE, back.offset("asr"))
    }

    @Test fun anEmptyOrBrokenRecordIsNoMasjid() {
        assertNull(Masjid.decode(null))
        assertNull(Masjid.decode(""))
        assertNull("بلا اسم", Masjid.decode("lat=30.0;lon=31.0;off=fajr:20"))
        assertNull("سطر مش مفهوم", Masjid.decode("###"))
    }

    @Test fun offsetsOutOfRangeOrForUnknownPrayersAreDroppedOnLoad() {
        val back = Masjid.decode("n=مسجد;lat=30.0;lon=31.0;off=fajr:20,dhuhr:99,sunrise:5,asr:abc")!!
        assertEquals(20, back.offset("fajr"))
        assertEquals("٩٩ بره الحد", IqamaRules.NONE, back.offset("dhuhr"))
        assertEquals("الشروق مش صلاة إقامة", IqamaRules.NONE, back.offset("sunrise"))
        assertEquals("قيمة مش رقم", IqamaRules.NONE, back.offset("asr"))
    }

    @Test fun sourceIsKnownOnlyWhenSomeOffsetExists() {
        assertEquals(IqamaSource.UNKNOWN, Masjid("م", 0.0, 0.0, emptyMap()).source)
        assertEquals(IqamaSource.KNOWN, Masjid("م", 0.0, 0.0, mapOf("fajr" to 20)).source)
    }

    @Test fun withOffsetAddsAndRemoves() {
        val m = Masjid("م", 30.0, 31.0, emptyMap()).withOffset("isha", 15)
        assertEquals(15, m.offset("isha"))
        assertEquals("الصفر بيشيل الفرق", IqamaRules.NONE, m.withOffset("isha", 0).offset("isha"))
    }

    @Test fun theStoredLineNeverCarriesATabOrNewlineIntoTheName() {
        val back = Masjid.decode(Masjid.encode(Masjid("سطر\nجديد;ونقطة", 0.0, 0.0, emptyMap())))!!
        assertTrue("الاسم اتنضّف", !back.name.contains(";") && !back.name.contains("\n"))
    }
}
