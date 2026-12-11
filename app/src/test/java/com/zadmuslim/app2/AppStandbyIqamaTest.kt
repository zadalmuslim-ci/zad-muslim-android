/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.app.AlarmManager
import android.app.usage.UsageStatsManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 2026-12-11 (قرار المالك): وضع التقييد في النظام (App Standby) بيحدّ المنبّهات لـ١/ساعة في Rare
 * وواحد في اليوم في Restricted، والتطبيق محتاج ١٠ في اليوم منهم اتنين في نفس الساعة (أذان + إقامة).
 * القاعدة: **الأذان (الفرض) يفضل، وتنبيه الإقامة (تذكير) يتنازل**، والسطر بيقول السبب.
 *
 * البوابة بتقرا من `UsageStatsManager` نفسه (ShadowUsageStatsManager) — مفيش fake في الكود.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppStandbyIqamaTest {

    private lateinit var ctx: Context
    private val offsets = mapOf("fajr" to 20, "dhuhr" to 14, "asr" to 14, "maghrib" to 6, "isha" to 12)

    private fun am() = shadowOf(ctx.getSystemService(AlarmManager::class.java))
    private fun usm() = shadowOf(ctx.getSystemService(UsageStatsManager::class.java))

    /**
     * 2026-12-11: `setAppStandbyBucket(Int)` **مش موجود** — نسخة Robolectric 4.13 عندها:
     *   · `setAppStandbyBucket(String, int)` بيحط في خريطة لكل حزمة (appStandbyBuckets)
     *   · `setCurrentAppStandbyBucket(int)` بيحط في الحقل اللي الـgetter **بلا وسائط** بيقراه
     * والإنتاج بيقرا `usm.appStandbyBucket` (بلا وسائط) ⇒ الحقل التاني هو الصح.
     * النداء الأول كان **هيكومبايل ويقيس صفر**: الخريطة محدش بيقراها، فالتطبيق يفضل شايف ACTIVE
     * دايمًا، وتست «RARE بيوقّف الإقامة» يبقى بيثبت حاجة مش موجودة. عشان كده الـsetter ده
     * بيقرا القيمة رجوع من نفس المسار اللي الإنتاج بيقرا منه، وبيفشل فورًا لو مش متوصّلة.
     */
    private fun setBucket(b: Int) {
        usm().setCurrentAppStandbyBucket(b)
        assertEquals("الـsetter مش موصّل بالمسار اللي الإنتاج بيقرا منه: "
            + "حطيت $b والقراءة رجّعت " + AppStandby.bucket(ctx), b.toLong(), AppStandby.bucket(ctx).toLong())
    }

    private fun actions(): List<String> =
        am().scheduledAlarms.mapNotNull { shadowOf(it.operation).savedIntent.action }

    @Before fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        App.forget(); App.boot(ctx)
        PrayerSettings.forget(); PrayerSettings.save(ctx, PrayerSettings.DEFAULT)
        MasjidStore.forget(); MasjidStore.save(ctx, Masjid("مسجد المحطة", 30.72665, 31.66842, offsets))
        IqamaAlarms.honorStandby = true
        AlarmScheduler.forceInexactForTest = false
        am().scheduledAlarms.clear()
        setBucket(UsageStatsManager.STANDBY_BUCKET_ACTIVE)
    }

    @After fun tearDown() {
        IqamaAlarms.honorStandby = true
        MasjidStore.forget()
    }

    /** RARE ⇒ صفر تنبيه إقامة، والأذان الخمسة بيتسلّحوا زي ما هم، والسطر بيقول السبب. */
    @Test fun rareBucketKeepsTheAdhanAndDropsTheIqamaAlert() {
        setBucket(UsageStatsManager.STANDBY_BUCKET_RARE)

        assertEquals("الإقامة مش بتتسلّح في Rare", 0, IqamaAlarms.armAll(ctx))
        assertTrue("مفيش أي تنبيه إقامة: " + actions(), actions().none { it.startsWith(IqamaAlarms.ACTION) })

        assertEquals("والأذان الخمسة زي ما هم", 5, PrayerAlarms.armAll(ctx))
        assertEquals("٥ أذان مسلّحين", 5, actions().count { it.startsWith(PrayerAlarms.ACTION) })

        val line = IqamaAlarms.statusLine(ctx)
        assertNotNull("السطر لازم يقول للمستخدم ليه مفيش إقامة", line)
        assertTrue("السطر بيسمّي وضع التقييد: " + line, line!!.contains("Rare") || line.contains("تقييد"))
        assertTrue("وبيقول إن الأذان شغّال: " + line, line.contains("الأذان"))
    }

    /** ACTIVE ⇒ الاتنين بيتسلّحوا (٥ أذان + ٥ إقامة)، ومفيش سطر تقييد. */
    @Test fun activeBucketArmsBoth() {
        setBucket(UsageStatsManager.STANDBY_BUCKET_ACTIVE)

        assertEquals("٥ إقامة في النشط", 5, IqamaAlarms.armAll(ctx))
        assertEquals("٥ أذان", 5, PrayerAlarms.armAll(ctx))
        assertEquals("١٠ منبّهات", 10, am().scheduledAlarms.size)
        assertNull("مفيش تقييد ⇒ مفيش سطر", IqamaAlarms.statusLine(ctx))
    }

    /** WORKING SET (١٠/ساعة) ⇒ الإقامة بتتسلّح عادي: الحد مش ضيّق. */
    @Test fun workingSetIsNotThrottled() {
        setBucket(UsageStatsManager.STANDBY_BUCKET_WORKING_SET)
        assertEquals(5, IqamaAlarms.armAll(ctx))
        assertNull(IqamaAlarms.statusLine(ctx))
    }

    /** كاناري: نفس وضع RARE مع تعطيل الشرط ⇒ الإقامة بتترجع — يعني الشرط هو اللي بيوقّفها، مش حاجة تانية. */
    @Test fun theStandbyConditionIsWhatDropsTheIqama() {
        setBucket(UsageStatsManager.STANDBY_BUCKET_RARE)
        IqamaAlarms.honorStandby = false
        assertEquals("بلا شرط: الإقامة بتتسلّح حتى في Rare", 5, IqamaAlarms.armAll(ctx))
        assertNull("ومفيش سطر", IqamaAlarms.statusLine(ctx))
    }

    /** البوابة نفسها: القراءة بلا أي صلاحية — التطبيق مش بيطلب PACKAGE_USAGE_STATS. */
    @Test fun readingTheBucketNeedsNoPermission() {
        val perms = AppPermissions.names
        assertTrue("مفيش صلاحية إحصاءات استخدام", perms.none { it.contains("PACKAGE_USAGE_STATS") })
        assertEquals("القراءة شغالة بلا صلاحية", UsageStatsManager.STANDBY_BUCKET_ACTIVE, AppStandby.bucket(ctx))
    }
}
