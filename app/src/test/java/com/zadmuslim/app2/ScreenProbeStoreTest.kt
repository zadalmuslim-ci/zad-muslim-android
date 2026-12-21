/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 2026-12-21 (قرار main): البروبات الرقمية اللي مصدرها **مخزن** — التست هي اللي بتحط المدخل بعدد
 * معروف، والبروب (اللي الشاشة بتعرضه) لازم يرجّع نفس الرقم. المدخل من التست والقيمة من الشاشة:
 * مسارين مختلفين. البروب اللي بيعدّ حاجة التست ما حطّتهاش بيتحسب فشل، مش تخطّي.
 *
 * ليه كلاس لوحده؟ `ScreenProbeDataTest` بيشتغل JVM خالص بلا Robolectric (ده قراره المكتوب)،
 * والمخازن دي محتاجة `Context` — فمقعدها هنا مع `KeyHolder.init` + `CryptoStore.init` زي
 * `PrayerWeekScreenTest`، مش في الكلاس اللي بيدّعي إنه بلا أندرويد.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScreenProbeStoreTest {

    private fun digits(s: String): Int? {
        val m = Regex("[0-9٠-٩]+").find(s) ?: return null
        var n = 0
        for (c in m.value) n = n * 10 + (if (c in '٠'..'٩') c - '٠' else c - '0')
        return n
    }

    private fun probe(id: String): String {
        val def = Registry.all().firstOrNull { it.id == id }
            ?: throw IllegalStateException("الشاشة $id مش مسجّلة في Registry.all()")
        return def.probe()
    }

    @Before fun up() {
        val ctx = RuntimeEnvironment.getApplication()
        KeyHolder.init(ctx)
        CryptoStore.init(ctx)
    }

    @Test fun prayerWeekReportsWhatTheTestLogged() {
        val day = PrayerTracker.today()
        PrayerTracker.set(day, PrayerTracker.Prayer.FAJR, true)
        PrayerTracker.set(day, PrayerTracker.Prayer.DHUHR, true)
        PrayerTracker.set(day, PrayerTracker.Prayer.ISHA, true)
        val text = probe("prayerWeek")
        assertEquals("prayerWeek: البروب مش بيعدّ اللي التست سجّلته (نصه: $text)", 3, digits(text))
    }

    @Test fun wirdReportsTheSavedPositions() {
        Store.resume[1] = 1
        Store.resume[2] = 1
        val text = probe("wird")
        assertEquals("wird: البروب مش بيعدّ المواضع اللي التست حطّتها (نصه: $text)", 2, digits(text))
    }

    @Test fun hifzReportsTheDueItemsTheTestPutInTheDeck() {
        val today = HifzStore.today()
        val deck = listOf(
            zadcore.Hifz.Item("t1", zadcore.Hifz.Kind.AYAH, "آية", "2:1", today, today),
            zadcore.Hifz.Item("t2", zadcore.Hifz.Kind.SURAH, "سورة", "2", today, today),
        )
        assertTrue("hifz: كتابة الكارت فشلت — المدخل مش متحطوط", HifzStore.saveDeck(deck))
        val text = probe("hifz")
        assertEquals("hifz: البروب مش بيعدّ المستحق اللي التست حطّه (نصه: $text)", 2, digits(text))
    }

    @Test fun streakDaysReportsTheRowsTheTestAdded() {
        assertTrue("streakDays: كتابة الصف فشلت",
            UserData.add("streakDays", UDRow("يوم", "تم", 0L)))
        assertTrue("streakDays: كتابة الصف التاني فشلت",
            UserData.add("streakDays", UDRow("يوم", "تم", 0L)))
        val text = probe("streakDays")
        assertEquals("streakDays: البروب مش بيعدّ الصفوف اللي التست ضافتها (نصه: $text)", 2, digits(text))
    }

    @Test fun ramadanPlanReportsTheDaysTheTestMarked() {
        for (i in 1..3) {
            assertTrue("ramadanPlan: تعليم اليوم $i فشل",
                UserData.add("ramadanPlan", UDRow("يوم $i", "تم", i.toLong())))
        }
        val text = probe("ramadanPlan")
        assertEquals("ramadanPlan: البروب مش بيعدّ الأيام اللي التست علّمتها (نصه: $text)", 3, digits(text))
    }
}
