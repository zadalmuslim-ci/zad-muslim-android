/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * 2026-12-11 — القفل البيومتري: الفشل بيقفل.
 * قبل التغيير كان `ReaderKit.kt:261` بيرجّع DEFAULT_ON (false) على أى استثناء، فالقفل كان بيفتح
 * على الحالة الوحيدة اللى وُجد عشانها (مفتاح الجهاز ضاع، والملف موجود ومش بيتفك).
 * القرار نفسه مقيس على JVM فى LockPolicyTest؛ التست ده بيقيس التوصيل الحقيقى: الملف، والـAAD، والقرار.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class BiometricLockFailClosedTest {
    private lateinit var app: Context
    private val file get() = File(CryptoStore.dir, BiometricLock.PREF)

    @Before fun up() {
        app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
        file.delete()
    }

    @After fun down() { file.delete(); File(CryptoStore.dir, "viewmode").delete() }

    @Test fun noStoredRequestMeansTheShippedDefault() {
        assertFalse("مفيش ملف قبل أى تفعيل", file.exists())
        assertEquals(BiometricLock.DEFAULT_ON, BiometricLock.enabled())
        assertFalse(BiometricLock.enabled())
    }

    @Test fun aStoredOnStaysOn() {
        BiometricLock.setEnabled(true)
        assertTrue("الإعداد لازم يتكتب على القرص", file.isFile)
        assertTrue(BiometricLock.enabled())
    }

    @Test fun aStoredOffStaysOff() {
        BiometricLock.setEnabled(false)
        assertTrue(file.isFile)
        assertFalse(BiometricLock.enabled())
    }

    /** الحالة اللى وُجد القفل عشانها: طلب محفوظ ومش بيتفك ⇒ مقفول، مش مفتوح. */
    @Test fun anUnreadableRequestKeepsTheReaderLocked() {
        BiometricLock.setEnabled(true)
        file.writeBytes(ByteArray(48) { 7 })   // بلوب مش صالح: مش هيتفك بأى مفتاح
        assertTrue("طلب قفل مش مقروء لازم يفضل مقفول", BiometricLock.enabled())
    }

    /** نسخ بلوب من تفضيل تانى فوق ملف القفل ما يفتحش القفل (الـAAD = اسم الملف). */
    @Test fun aBlobCopiedFromAnotherPreferenceDoesNotOpenTheLock() {
        CryptoStore.writeNow("viewmode", "1".toByteArray())
        val other = File(CryptoStore.dir, "viewmode")
        assertTrue(other.isFile)
        file.writeBytes(other.readBytes())
        assertTrue("بلوب منسوخ من viewmode ما يفتحش lock.reader", BiometricLock.enabled())
    }
}
