/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 2026-12-11 — FLAG_SECURE مع القفل.
 * القفل كان بيمنع القراءة على الشاشة، لكن صورة الشاشة كانت بتتحفظ فى الـrecents. التست ده بيقيس
 * العلم نفسه على الـwindow: بيتفعّل مع القفل، بينطفى معاه، والتطبيق بيفتح بيه لما القفل مفعّل.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SecureWindowFlagTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @After fun unlock() { File(CryptoStore.dir, BiometricLock.PREF).delete() }

    @Test fun theFlagFollowsTheLock() {
        rule.runOnUiThread { SecureScreen.apply(rule.activity, true) }
        assertTrue("FLAG_SECURE لازم يتفعّل مع القفل", SecureScreen.isOn(rule.activity))
        rule.runOnUiThread { SecureScreen.apply(rule.activity, false) }
        assertFalse("وبينطفى مع فتح القفل", SecureScreen.isOn(rule.activity))
    }

    @Test fun aLockedReaderOpensWithTheFlagOn() {
        val app = rule.activity.applicationContext
        KeyHolder.init(app); CryptoStore.init(app)
        BiometricLock.setEnabled(true)
        assertTrue(BiometricLock.enabled())
        rule.activityRule.scenario.recreate()
        assertTrue("القفل مفعّل بعد إعادة الفتح: الصورة لازم تكون محجوبة", SecureScreen.isOn(rule.activity))
    }
}
