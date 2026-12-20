/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.After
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
 * 2026-12-11 (F7): الوضع الآمن كان بيتمسح بأول إعادة تشغيل (App.boot كان بينادى reset).
 * هنا: بينجى بعد إعادة التشغيل طول ما نفس السبب بيتلقط، وبيتشال لوحده لو الفحص بقى نضيف — بلا زرار.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class SafeModePersistenceTest {
    private lateinit var f: File

    @Before fun up() {
        f = File(RuntimeEnvironment.getApplication().filesDir, "safemode-test.txt")
        if (f.isFile) f.delete()
        SafeMode.attach(f)
        SafeMode.forgetForTest()
    }

    @After fun down() {
        SafeMode.reset()
        if (f.isFile) f.delete()
    }

    @Test fun theStateIsOnDiskWhileTheCauseIsThere() {
        SafeMode.enter("توقيع التطبيق غير مطابق")
        assertTrue("السبب لازم يتكتب على القرص", f.isFile)
        assertTrue(f.readText().contains("توقيع التطبيق غير مطابق"))
    }

    @Test fun aRestartKeepsItUntilTheChecksSayOtherwise() {
        SafeMode.enter("hook")
        SafeMode.forgetForTest()          // عملية جديدة: الذاكرة فاضية والملف موجود
        SafeMode.restore()
        assertTrue("الحالة لازم تفضل بعد إعادة التشغيل", SafeMode.on)
        assertTrue(SafeMode.reasons.contains("hook"))
    }

    @Test fun aCleanBootClearsItAndDeletesTheFile() {
        SafeMode.enter("hook")
        SafeMode.forgetForTest()
        SafeMode.restore()
        assertFalse("مفيش سبب جديد ⇒ مفيش وضع آمن", SafeMode.sync())
        assertFalse(SafeMode.on)
        assertFalse("الملف بيتشال مع الحالة", f.isFile)
    }

    @Test fun aBootThatStillFailsKeepsIt() {
        SafeMode.enter("hook")
        SafeMode.forgetForTest()
        SafeMode.restore()
        SafeMode.enter("hook")            // الفحص فى التشغيل ده لقط نفس السبب تانى
        assertTrue(SafeMode.sync())
        assertTrue(SafeMode.on)
        assertTrue(f.isFile)
    }

    @Test fun theUserLineNamesTheReason() {
        SafeMode.enter("توقيع التطبيق غير مطابق")
        assertTrue(SafeMode.line().contains("توقيع التطبيق غير مطابق"))
    }
}
