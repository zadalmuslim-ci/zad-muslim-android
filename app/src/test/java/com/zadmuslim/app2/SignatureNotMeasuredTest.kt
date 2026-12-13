/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * حارس التوقيع: «مفيش شهادة تُقرأ» ≠ «شهادة غلط».
 *
 * 2026-12-12 (قياس على `ab8d425`): على مضيف اختبار مفيش signingInfo، فـ`actual` بترجّع null، و`decide` بترجّع
 * false، فالحارس كان بيقفل التطبيق: `blockedState` + `SafeMode` + `loadAll` ترجّع ٠ ⇒ كل تست بيفتح شاشة فشل
 * بـ«content load failed» (٦٨٥ حالة في `UiTest` لوحدها من ١٣٩٣ فشل في الرن).
 *
 * الإصلاح: على مضيف JVM وبـ`actualSha == null` بس، الفحص بيقول «مش متقاس» ويكمّل — **من غير** ما يفتح أي باب:
 * الشهادة الغلط (actualSha != null) ما زالت بتترفض بنفس القواعد، والحكم ده متقاس هنا على نفس الدالة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SignatureNotMeasuredTest {

    private val ctx get() = RuntimeEnvironment.getApplication()

    @Before fun clean() {
        SignatureGuard.blockForTest(false)
        SignatureGuard.forgetNotMeasuredForTest()
        SafeMode.reset()
    }

    @Test fun noCertificateOnATestHostIsNotMeasuredNotRefused() {
        // Robolectric's PackageManager carries no signingInfo: this is the exact input the guard used to read as a refusal.
        assertNull("المضيف لازم يبقى بلا شهادة، وإلا التست ده مش بيقيس الحالة اللي بيقولها", SignatureGuard.actual(ctx))
        assertTrue("غياب الشهادة على مضيف اختبار = مش متقاس، مش رفض",
            SignatureGuard.verify(ctx, null))
        assertFalse("ما ينفعش يقفل التطبيق على قياس ما اشتغلش", SignatureGuard.blocked)
        assertFalse("وما ينفعش يدخل وضع آمن على قياس ما اشتغلش", SafeMode.on)
        assertTrue("ولازم يتسجّل إنه مش متقاس، عشان ما يبانش «عدّى»", SignatureGuard.notMeasured)
    }

    @Test fun aWrongCertificateIsStillRefusedAndIsNotCalledNotMeasured() {
        // الحكم النقي (بلا أندرويد): الشهادة الغلط مرفوضة في نسخة الإصدار، وnull كمان — الباب ما اتفتحش.
        assertFalse(SignatureGuard.decide(false, "ab".repeat(32)))
        assertFalse(SignatureGuard.decide(false, null))
        assertTrue("الشهادة الصح مقبولة", SignatureGuard.decide(false, SignatureGuard.EXPECTED_CERT_SHA256))
        // وفي التشغيل: شهادة موجودة وغالطة بتترفض على أي بناء — **وما بتتحسبش** «مش متقاس».
        // 2026-12-14: السطر ده كان بيتوقع إن البناء الـdebug بيعدّيها؛ الكود بيقول العكس (قرار المالك
        // 2026-12-11، و`ALLOW_DEBUG_CERT=false` في build.gradle.kts:460). التست اتظبط على القاعدة المنفّذة.
        assertFalse(SignatureGuard.verify(ctx, "ab".repeat(32)))
        assertFalse("شهادة موجودة ما ينفعش تتحسب «مش متقاس»", SignatureGuard.notMeasured)
    }
}
