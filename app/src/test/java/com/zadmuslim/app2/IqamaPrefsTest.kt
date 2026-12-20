/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * فروق الإقامة كتفضيلات مستخدم (٢٠٢٦-١٢-١٢) — JVM خالص بلا أندرويد.
 *
 * اللي بيتقاس: الترميز بيفضل زي ترميز المسجد (مسار فك واحد)، الصفر = «مش محددة» مش «إقامة =
 * الأذان»، والقيم برّه الحد بتترفض. الرقم ده تفضيل — الشاشة هي اللي بتحذّر إن المسجد ممكن يختلف.
 */
class IqamaPrefsTest {

    @Test fun encodeKeepsOnlyKnownPrayers() {
        val line = IqamaPrefs.encode(mapOf("fajr" to 20, "dhuhr" to 0, "isha" to 14, "sunrise" to 5))
        assertEquals("fajr:20,isha:14", line)
    }

    @Test fun decodeRoundTripsAndSkipsCorruptFields() {
        val m = IqamaPrefs.decode("fajr:20,dhuhr:xx,asr:99,sunrise:5,isha:14")
        assertEquals(2, m.size)
        assertEquals(20, m["fajr"])
        assertEquals(14, m["isha"])
        assertNull("الشروق مش صلاة إقامة", m["sunrise"])
        assertNull("٩٩ بره الحد", m["asr"])
    }

    @Test fun emptyOrNullMeansNoPreferencesNotZeroMinutes() {
        assertTrue(IqamaPrefs.decode(null).isEmpty())
        assertTrue(IqamaPrefs.decode("").isEmpty())
        assertEquals("", IqamaPrefs.encode(emptyMap()))
        assertEquals(IqamaRules.NONE, IqamaPrefs.offset(emptyMap(), "fajr"))
    }

    @Test fun withAddsRemovesAndRefusesOutOfRange() {
        val a = IqamaPrefs.with(emptyMap(), "fajr", 18)
        assertEquals(18, IqamaPrefs.offset(a, "fajr"))
        val b = IqamaPrefs.with(a, "fajr", 0)
        assertTrue("الصفر بيشيل التفضيل", b.isEmpty())
        assertTrue("٦١ مرفوض", IqamaPrefs.with(emptyMap(), "fajr", 61).isEmpty())
        assertTrue("سالب مرفوض", IqamaPrefs.with(emptyMap(), "fajr", -1).isEmpty())
    }

    @Test fun aSeededMosqueKeepsTheUsersOwnOffsets() {
        val prefs = mapOf("fajr" to 20, "isha" to 14)
        val fresh = Masjid("مسجد", 0.0, 0.0, emptyMap()).seedFrom(prefs)
        assertEquals("التفضيلات بقت نقطة البداية", 20, fresh.offset("fajr"))
        val edited = fresh.withOffset("fajr", 25)
        val again = edited.seedFrom(mapOf("fajr" to 20))
        assertEquals("تعديل المستخدم ما بيتمسحش", 25, again.offset("fajr"))
    }
}
