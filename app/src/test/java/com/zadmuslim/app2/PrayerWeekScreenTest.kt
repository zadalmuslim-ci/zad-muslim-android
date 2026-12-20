/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * شاشة «تتبّع الصلاة — الأسبوع»: مسجّلة في السجل، وبروبها بيقرا من [PrayerTracker] نفسه،
 * والشاشة بترسم بيانات الأسبوع الحقيقية وحالتها الفاضية. Robolectric: JVM بس، مش جهاز.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class PrayerWeekScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val emptyText = "مفيش تسجيل لسه — سجّل صلاة من الرئيسية"

    private fun dayLabel(day: String) =
        LocalDate.parse(day).format(DateTimeFormatter.ofPattern("EEEE d", Locale("ar")))

    @Before
    fun up() {
        val ctx = RuntimeEnvironment.getApplication()
        KeyHolder.init(ctx)
        CryptoStore.init(ctx)
    }

    @Test
    fun screenIsRegisteredWithAProbeThatReadsTheTracker() {
        val def = Registry.all().firstOrNull { it.id == "prayerWeek" }
        assertNotNull("prayerWeek مسجّلة في Screens.kt", def)
        assertEquals("تتبّع الصلاة — الأسبوع", def!!.title)

        // البروب مش نص ثابت: بيتغيّر مع البيانات
        assertEquals("آخر ٧ أيام: 0 صلاة مسجّلة", def.probe())
        PrayerTracker.set(PrayerTracker.today(), PrayerTracker.Prayer.FAJR, true)
        PrayerTracker.set(PrayerTracker.today(), PrayerTracker.Prayer.DHUHR, true)
        PrayerTracker.set(PrayerTracker.today(), PrayerTracker.Prayer.ISHA, true)
        assertEquals("آخر ٧ أيام: 3 صلاة مسجّلة", def.probe())
    }

    @Test
    fun theScreenOpensAndShowsTheRealWeekFromTheTracker() {
        val today = PrayerTracker.today()
        PrayerTracker.set(today, PrayerTracker.Prayer.FAJR, true)
        PrayerTracker.set(today, PrayerTracker.Prayer.ISHA, true)

        compose.setContent {
            PrayerWeekScreen(
                dark = false,
                fonts = SkinCFonts(),
                title = "صلاتي هذا الأسبوع",
                monthLabel = "إحصاء الشهر الحالي",
            )
        }

        // صف النهاردة بعنوانه الحقيقي (مش صف وهمي)
        compose.onNodeWithText(dayLabel(today)).assertIsDisplayed()
        // إحصاء الشهر: الفجر والعشاء كل واحد ١ ⇒ الرقم «١» مرتين في الكارت
        compose.onAllNodesWithText(SkinC.num(1)).assertCountEquals(2)
        // وفيه تسجيل ⇒ حالة الفراغ مش ظاهرة
        compose.onAllNodesWithText(emptyText).assertCountEquals(0)
    }

    @Test
    fun theEmptyStateShowsWhenNothingIsLogged() {
        compose.setContent {
            PrayerWeekScreen(
                dark = true,
                fonts = SkinCFonts(),
                title = "صلاتي هذا الأسبوع",
                monthLabel = "إحصاء الشهر الحالي",
            )
        }
        compose.onAllNodesWithText(emptyText).assertCountEquals(1)
        assertTrue("مفيش ولا صلاة مسجّلة", PrayerTracker.week().all { r -> r.second.all { it == 0 } })
    }
}
