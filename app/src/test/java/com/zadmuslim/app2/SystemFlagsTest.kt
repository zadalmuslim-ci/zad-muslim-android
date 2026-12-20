/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * بوابة المفاتيح اللي بتحتاج وصول نظام.
 *
 * اللي بتقيسه:
 *  ١. كل صلاحية في المانيفست ليها كود بيقراها (مفيش صلاحية معلّقة).
 *  ٢. من غير وصول: المفتاح ما بيتغيّرش، والنص بيقول السبب — مفيش وعد معلّق.
 *  ٣. «الكتم وقت الصلاة» ما بيسكتش الموبايل فورًا — الكتم بيحصل مع الأذان.
 *  ٤. مفتاح عادي (زي «ملاحظاتي») ما بيعملش حاجة نظامية.
 *
 * Robolectric: الوصول مش ممنوح افتراضيًا، فالتست بيقيس مسار الرفض — وهو المسار اللي بيحصل
 * لأغلب المستخدمين أول مرة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SystemFlagsTest {

    private fun manifest(): String = File("src/main/AndroidManifest.xml").readText()

    private fun flagsCode(): String = File("src/main/java/com/zadmuslim/app2/SystemFlags.kt").readText()

    @Test fun everyDeclaredPermissionIsReadByTheCode() {
        val m = manifest()
        assertTrue("ACCESS_NOTIFICATION_POLICY مش في المانيفست", "ACCESS_NOTIFICATION_POLICY" in m)
        assertTrue("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS مش في المانيفست", "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" in m)
        val code = flagsCode()
        assertTrue("صلاحية عدم الإزعاج معلّقة بلا كود", "isNotificationPolicyAccessGranted" in code)
        assertTrue("صلاحية البطارية معلّقة بلا كود", "isIgnoringBatteryOptimizations" in code)
    }

    @Test fun turningOnWithoutAccessKeepsTheSwitchOffAndSaysWhy() {
        val ctx = RuntimeEnvironment.getApplication()
        val msg = SystemFlags.apply("silence", true, ctx)
        assertNotNull("المفتاح ما اتظبطش ولازم يقول السبب", msg)
        assertTrue("النص لازم يذكر عدم الإزعاج: $msg", msg!!.contains("عدم الإزعاج"))
        assertFalse("من غير وصول مفيش تغيير للفلتر", SystemFlags.setInterruption(ctx, true))
    }

    @Test fun thePrayerSilenceKeyNeverSilencesThePhoneImmediately() {
        val ctx = RuntimeEnvironment.getApplication()
        val msg = SystemFlags.apply(SystemFlags.PRAYER_SILENCE, true, ctx)
        assertNotNull("لازم يقول إن الوصول مطلوب أو إن الكتم مع الأذان", msg)
        assertTrue("ما ينفعش يسكت الموبايل فورًا: $msg", msg!!.contains("عدم الإزعاج") || msg.contains("الأذان"))
    }

    @Test fun theBatteryKeyAsksForTheExemptionNotASilentFlag() {
        val ctx = RuntimeEnvironment.getApplication()
        val msg = SystemFlags.apply(SystemFlags.BATTERY, true, ctx)
        assertNotNull("من غير استثناء لازم يقول السبب", msg)
        assertTrue("النص لازم يذكر تحسين البطارية: $msg", msg!!.contains("البطارية"))
    }

    @Test fun anOrdinaryKeyDoesNothingSystemWide() {
        val ctx = RuntimeEnvironment.getApplication()
        assertNull("مفتاح عادي ما بيعملش حاجة نظامية", SystemFlags.apply("notes", true, ctx))
    }
}
