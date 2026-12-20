/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * 2026-12-11 (red team، المصرف التالت): `CryptoStore.read` كانت بتحوّل الاسم مسارًا كاملًا زي `commit` قبل
 * الإصلاح. `staleName` بتحمي مكان `stale/`، لكنها مش بتحمي **مصدر** النقل: `read("../zad_corpus.pack")`
 * بيفتح الملف بره المجلد، والفك بيفشل (الملف مش مختوم)، فـ`keepStale` بينقله إلى `enc/stale/`.
 *
 * قبل الإصلاح: الملف بيتنقل من مكانه (التست بيفشل في `outside.isFile` و`length`).
 * بعد الإصلاح: الاسم بيترفض قبل أي لمس للقرص، والملف بيفضل مكانه.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class ReadNameGuardTest {

    private lateinit var app: Context
    private val dir get() = CryptoStore.dir

    @Before fun up() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
        KeyHolder.resetAfterTest()
    }

    @Test fun aTraversingNameCannotMoveAFileOutOfTheStore() {
        val outside = File(dir.parentFile, "zad_corpus.pack")
        outside.writeBytes(byteArrayOf(1, 2, 3, 4))

        assertNull(CryptoStore.read("../zad_corpus.pack"))

        assertTrue("الملف اللى بره المخزن اتنقل أو اتمسح", outside.isFile)
        assertEquals("حجم الملف بره المخزن اتغيّر", 4L, outside.length())
        val stale = File(dir, "stale")
        assertTrue("الملف اتنقل stale/", (stale.listFiles() ?: emptyArray<File>()).isEmpty())
    }

    /** الاسم السليم لازم يفضل شغال: الحراسة مش بتقفل الحالة العادية. */
    @Test fun aNormalNameStillWorks() {
        assertTrue(CryptoStore.writeNow("state", "v1".toByteArray()))
        assertEquals("v1", String(CryptoStore.read("state") ?: ByteArray(0)))
    }
}
