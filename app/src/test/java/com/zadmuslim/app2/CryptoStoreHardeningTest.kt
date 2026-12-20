/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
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
import org.robolectric.annotation.Config
import java.io.File

/**
 * 2026-12-11 — التوصيل الحقيقى للمخزن: العدّاد (F4) والحفظ عند تغيّر المفتاح (F11).
 * القرارات الصافية مقيسة على JVM فى SeqTest و StatePolicyTest؛ هنا الملفات والـHMAC والكتابة.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class CryptoStoreHardeningTest {
    private lateinit var app: Context
    private val dir get() = CryptoStore.dir

    @Before fun up() {
        app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
        CryptoStore.stale.clear(); dir.listFiles()?.forEach { it.deleteRecursively() }
    }

    @After fun down() { dir.listFiles()?.forEach { it.deleteRecursively() }; CryptoStore.stale.clear() }

    @Test fun theLedgerIsWrittenAndSigned() {
        CryptoStore.writeNow("state", "A".toByteArray())
        val ledger = File(dir, ".seq")
        assertTrue("ملف العدادات لازم يتكتب", ledger.isFile)
        assertEquals("A", String(CryptoStore.read("state")!!))
    }

    @Test fun anOlderBlobIsRefusedAndKept() {
        CryptoStore.writeNow("state", "A".toByteArray())
        val old = File(dir, "state").readBytes()
        CryptoStore.writeNow("state", "B".toByteArray())
        assertEquals("B", String(CryptoStore.read("state")!!))
        File(dir, "state").writeBytes(old)                       // رجوع لنسخة أقدم
        assertNull("بلوب أقدم ما يتقبلش", CryptoStore.read("state"))
        assertTrue("البلوب المرفوض بيتحفظ: " + CryptoStore.stale, CryptoStore.stale.any { it.startsWith("state") })
    }

    @Test fun aKeyChangeKeepsTheOldBytesAsideAndSaysSo() {
        CryptoStore.writeNow("state", "A".toByteArray())
        KeyHolder.resetAfterTest()                                // مفتاح جهاز جديد = كل البلوبات مش بتتفك
        assertNull(CryptoStore.read("state"))
        assertTrue("لازم يتحفظ مش يتمسح: " + CryptoStore.stale, CryptoStore.stale.any { it.startsWith("state") })
        assertTrue("مجلد stale فيه نسخة", (File(dir, "stale").listFiles()?.size ?: 0) >= 1)
        CryptoStore.writeNow("state", "fresh".toByteArray())      // الكتابة الجديدة بتبدأ من جديد
        assertEquals("fresh", String(CryptoStore.read("state")!!))
    }

    @Test fun aBlobCopiedFromAnotherNameStillDoesNotOpen() {
        CryptoStore.writeNow("viewmode", "1".toByteArray())
        File(dir, "lock.reader").writeBytes(File(dir, "viewmode").readBytes())
        assertNull(CryptoStore.read("lock.reader"))
        assertNotNull(CryptoStore.read("viewmode"))
    }
}
