/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * 2026-12-11 (red team، عيب عالي): ترتيب العدّاد مقابل البلوب في `CryptoStore`، واللوحة لما تضيع.
 *
 * قبل الإصلاح التلاتة بيفشلوا:
 *  - `aFailedWriteNeverLosesTheLastGoodValue`: `nextSeq` بيفلّش اللوحة على القرص قبل البلوب، فكتابة
 *    فاشلة بتخلّي اللوحة تسبق القرص. بعد إعادة التشغيل القراءة بترفض آخر قيمة سليمة وترجّع null.
 *  - `losingTheLedgerDoesNotRestartTheCounter`: مسح `.seq` بيخلّي `seen=0`، فالعدّاد بيرجع لـ1 تاني.
 *  - `anOldBlobIsRefusedAfterTheLedgerIsDeleted`: نفس السبب، فبلوب قديم محفوظ بيترجع ويبقى مقبول.
 *
 * الملف ده بيتطبق فوق باتش ١ (اللى حوّل `write`/`writeNow` لـBoolean وضاف `nameOk`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class LedgerOrderTest {

    private lateinit var app: Context
    private val dir get() = CryptoStore.dir
    private fun blob(name: String): File = File(dir, name)
    private fun counterOf(name: String): Long? =
        KeyHolder.keys.decrypt(blob(name).readBytes(), name)?.let { Seq.unframe(it).first }

    @Before fun up() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
        KeyHolder.resetAfterTest()
        AtomicIo.failAfterTempForTest = false
        CryptoStore.forgetSeqsForTest()
        File(dir, ".seq").delete()
    }

    /** قتل/فشل بين فلش اللوحة وكتابة البلوب كان بيودّي آخر قيمة سليمة لـ`stale/`. */
    @Test fun aFailedWriteNeverLosesTheLastGoodValue() {
        assertTrue(CryptoStore.writeNow("state", "v1".toByteArray()))
        assertEquals("v1", String(CryptoStore.read("state") ?: ByteArray(0)))

        AtomicIo.failAfterTempForTest = true
        assertFalse(CryptoStore.writeNow("state", "v2".toByteArray()))
        AtomicIo.failAfterTempForTest = false

        CryptoStore.forgetSeqsForTest() // إعادة تشغيل: الذاكرة ضاعت، القرص فضل
        assertEquals("v1", String(CryptoStore.read("state") ?: ByteArray(0)))
    }

    /** مسح اللوحة ما بيرجّعش العدّاد للصفر، لأن العدّاد الحقيقي جوّه البلوب المختوم. */
    @Test fun losingTheLedgerDoesNotRestartTheCounter() {
        CryptoStore.writeNow("state", "v1".toByteArray())
        CryptoStore.writeNow("state", "v2".toByteArray())
        CryptoStore.writeNow("state", "v3".toByteArray())
        assertEquals(3L, counterOf("state") ?: -1L)

        File(dir, ".seq").delete()
        CryptoStore.forgetSeqsForTest()

        CryptoStore.writeNow("state", "v4".toByteArray())
        assertEquals(4L, counterOf("state") ?: -1L)
    }

    /** الهجوم الفعلي: مسح اللوحة + إرجاع بلوب قديم. لازم يترفض. */
    @Test fun anOldBlobIsRefusedAfterTheLedgerIsDeleted() {
        CryptoStore.writeNow("state", "v1".toByteArray())
        val old = blob("state").readBytes()
        CryptoStore.writeNow("state", "v2".toByteArray())
        CryptoStore.writeNow("state", "v3".toByteArray())

        File(dir, ".seq").delete()
        CryptoStore.forgetSeqsForTest()
        blob("state").writeBytes(old)

        assertNull(CryptoStore.read("state"))
    }
}
