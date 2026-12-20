/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-11: فروق الإقامة — القاعدة الوحيدة اللي العرض والتنبيه بينادوها.
 * المهم هنا الحدود: مفيش فرق سالب (الإقامة بعد الأذان دايمًا)، ومفيش «صفر يعني إقامة = الأذان»
 * (الصفر في [IqamaRules] معناه «مش معروفة»، والفرق بينهم هو الفرق بين سطر بيظهر وسطر بيتشال).
 */
class IqamaRulesTest {

    @Test fun aKnownOffsetIsTheAdhanPlusExactlyThoseMinutes() {
        val adhan = 1_700_000_000_000L
        assertEquals(adhan + 20 * 60_000L, IqamaRules.at(adhan, "fajr", 20))
        assertEquals(adhan + 14 * 60_000L, IqamaRules.at(adhan, "dhuhr", 14))
        // الإقامة ما بتسبقش الأذان أبدًا
        assertTrue("الإقامة قبل الأذان", IqamaRules.at(adhan, "asr", 1)!! > adhan)
    }

    @Test fun noOffsetMeansUnknownNotZeroMinutes() {
        assertNull("صفر = مش معروفة، مفيش وقت إقامة", IqamaRules.at(1_700_000_000_000L, "fajr", IqamaRules.NONE))
        assertEquals(IqamaRules.NONE, IqamaRules.of("fajr", 0))
    }

    @Test fun theRangeIsZeroToSixtyAndEverythingElseIsDropped() {
        assertEquals(60, IqamaRules.of("isha", 60))
        assertEquals(0, IqamaRules.of("isha", 61))
        assertEquals(0, IqamaRules.of("isha", -5))
        assertTrue("٦٠ مقبول", IqamaRules.valid("isha", 60))
        assertTrue("٦١ مرفوض", !IqamaRules.valid("isha", 61))
        assertTrue("سالب مرفوض", !IqamaRules.valid("isha", -1))
    }

    @Test fun onlyTheFivePrayersHaveIqama() {
        assertTrue(IqamaRules.valid("maghrib", 12))
        assertTrue("الشروق مش صلاة مفروضة ومفيش إقامة له", !IqamaRules.valid("sunrise", 12))
        assertTrue("اسم مش معروف", !IqamaRules.valid("tahajjud", 12))
    }
}
