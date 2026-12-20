/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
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
 * 2026-12-11 (red team، الناقص التاني من مراجعة باتش ٢): لوحة العدّادات.
 *
 * كل تستات إعادة التشغيل بتفصل الذاكرة عن القرص بـ`forgetSeqsForTest()` **بعد** تغيير القرص، مش قبله.
 * التست القديم `anOldBlobIsRefusedAfterTheLedgerIsDeleted` كان بيعدّي والعدّاد لسه في الذاكرة، فاتشال.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class LedgerOrderTest {

    private lateinit var app: Context
    private val dir get() = CryptoStore.dir
    private fun sealedLedger() = File(app.filesDir, "state.seq")
    private fun legacyLedger() = File(dir, ".seq")
    private fun blob(name: String): File = File(dir, name)
    private fun counterOf(name: String): Long? =
        KeyHolder.keys.decrypt(blob(name).readBytes(), name)?.let { Seq.unframe(it).first }

    @Before fun up() {
        app = RuntimeEnvironment.getApplication()
        App.forget(); App.boot(app)
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
        KeyHolder.persistentForTest() // مفتاح بيعيش: شرط الكوبي المختوم
        AtomicIo.failAfterTempForTest = false
        CryptoStore.forgetSeqsForTest()
        sealedLedger().delete(); legacyLedger().delete()
        dir.listFiles()?.forEach { if (it.isFile) it.delete() }
        File(dir, "stale").deleteRecursively()
    }

    /** فشل/قتل بين البلوب واللوحة ما بيودّيش آخر قيمة سليمة لـ`stale/`. */
    @Test fun aFailedWriteNeverLosesTheLastGoodValue() {
        assertTrue(CryptoStore.writeNow("state", "v1".toByteArray()))
        assertEquals("v1", String(CryptoStore.read("state") ?: ByteArray(0)))

        AtomicIo.failAfterTempForTest = true
        assertFalse(CryptoStore.writeNow("state", "v2".toByteArray()))
        AtomicIo.failAfterTempForTest = false

        CryptoStore.forgetSeqsForTest() // إعادة تشغيل
        assertEquals("v1", String(CryptoStore.read("state") ?: ByteArray(0)))
    }

    /** اللوحة أقدم من البلوب (قتل بعد البلوب وقبل فلش اللوحة): البلوب الأحدث بيتقبل، مش بيترفض. */
    @Test fun aCrashBetweenBlobAndLedgerIsBenign() {
        CryptoStore.writeNow("state", "v1".toByteArray())
        val lagSealed = sealedLedger().readBytes()
        val lagLegacy = legacyLedger().readBytes()
        CryptoStore.writeNow("state", "v2".toByteArray())
        sealedLedger().writeBytes(lagSealed)
        legacyLedger().writeBytes(lagLegacy)

        CryptoStore.forgetSeqsForTest()
        assertEquals("v2", String(CryptoStore.read("state") ?: ByteArray(0)))
    }

    /** إرجاع بلوب قديم مع إعادة تشغيل حقيقية واللوحة سليمة: بيترفض بالعدّاد. */
    @Test fun anOldBlobIsRefusedAfterARealRestart() {
        CryptoStore.writeNow("state", "v1".toByteArray())
        val old = blob("state").readBytes()
        CryptoStore.writeNow("state", "v2".toByteArray())

        blob("state").writeBytes(old)
        CryptoStore.forgetSeqsForTest()

        assertNull(CryptoStore.read("state"))
    }

    /** مسح الكوبي المختوم لوحده: الكوبي التانى بيحمل العدّاد، فالرجوع بيترفض والحالة ما بتتقفلش. */
    @Test fun deletingTheSealedCopyStillRefusesAnOldBlob() {
        CryptoStore.writeNow("state", "v1".toByteArray())
        val old = blob("state").readBytes()
        CryptoStore.writeNow("state", "v2".toByteArray())

        sealedLedger().delete()
        blob("state").writeBytes(old)
        CryptoStore.forgetSeqsForTest()

        assertFalse(CryptoStore.locked)
        assertNull(CryptoStore.read("state"))
    }

    /** مسح الاتنين + إرجاع بلوب قديم: الحالة بتتقفل، والبلوبات بتفضل على القرص. */
    @Test fun deletingEveryCounterCopyLocksTheState() {
        CryptoStore.writeNow("state", "v1".toByteArray())
        CryptoStore.writeNow("state", "v2".toByteArray())
        val old = blob("state").readBytes()
        CryptoStore.writeNow("state", "v3".toByteArray())

        sealedLedger().delete(); legacyLedger().delete()
        blob("state").writeBytes(old)
        CryptoStore.forgetSeqsForTest()

        assertTrue("الحالة ما اتقفلتش بعد مسح اللوحتين", CryptoStore.locked)
        assertNull(CryptoStore.read("state"))
        assertFalse(CryptoStore.writeNow("state", "v4".toByteArray()))
        assertTrue("البلوبات اتمسحت — القفل لازم يحفظها مش يمسحها", blob("state").isFile)
    }

    /** تثبيت جديد: مفيش لوحة ومفيش بلوبات ⇒ مش مقفول، والكتابة شغالة، واللوحة بتتولد قبل البلوب. */
    @Test fun aFreshInstallIsNotLocked() {
        assertNull(CryptoStore.read("state"))
        assertFalse(CryptoStore.locked)
        assertTrue(CryptoStore.writeNow("state", "v1".toByteArray()))
        assertTrue(sealedLedger().isFile)
        CryptoStore.forgetSeqsForTest()
        assertEquals("v1", String(CryptoStore.read("state") ?: ByteArray(0)))
    }

    /** الترقية: نسخة قديمة عندها `enc/.seq` بس. لازم تفتح عادى، ما تتقفلش. */
    @Test fun anUpgradeWithOnlyTheLegacyLedgerIsNotLocked() {
        CryptoStore.writeNow("state", "v1".toByteArray())
        sealedLedger().delete() // الحالة القديمة: مفيش كوبي مختوم
        CryptoStore.forgetSeqsForTest()

        assertFalse(CryptoStore.locked)
        assertEquals("v1", String(CryptoStore.read("state") ?: ByteArray(0)))
    }

    /**
     * إعادة التهيئة بترجّع النظام لحالة شغالة كاملة: اللوحة بتتكتب من تانى، والكتابة بتشتغل،
     * والملفات القديمة بتتحفظ مش بتتمسح.
     */
    @Test fun reinitRestoresWritingAndTheLedger() {
        CryptoStore.writeNow("state", "v1".toByteArray())
        CryptoStore.writeNow("state", "v2".toByteArray())
        sealedLedger().delete(); legacyLedger().delete()
        CryptoStore.forgetSeqsForTest()
        assertTrue(CryptoStore.locked)

        val line = CryptoStore.reinitLocked()
        assertTrue("الرسالة فاضية", line.isNotEmpty())
        assertFalse("لسه مقفول بعد إعادة التهيئة", CryptoStore.locked)
        assertFalse("اللوحة لسه موجودة بعد المسح", sealedLedger().isFile)

        assertTrue("الكتابة لسه مرفوضة بعد إعادة التهيئة", CryptoStore.writeNow("state", "n1".toByteArray()))
        assertTrue("اللوحة ما اتكتبتش من تانى", sealedLedger().isFile)
        assertEquals("n1", String(CryptoStore.read("state") ?: ByteArray(0)))
        assertEquals(1L, counterOf("state") ?: -1L)

        val kept = File(dir, "stale").listFiles()?.filter { it.isDirectory && it.name.startsWith("locked-") } ?: emptyList()
        assertTrue("الملفات القديمة اتمسحت — لازم تتحفظ", kept.isNotEmpty())
    }

    /** الاسم المشتق: اللوحة بتتكتب باسم الملف لا بالاسم المنطقي. */
    @Test fun theLedgerUsesTheDerivedName() {
        val logical = "note:data/asd/asd01.js:screen"
        assertTrue(CryptoStore.writeNow(logical, "v".toByteArray()))
        val body = String(KeyHolder.keys.decrypt(sealedLedger().readBytes(), "zad.state.seq") ?: ByteArray(0))
        assertFalse("اللوحة فيها الاسم المنطقي: " + body, body.contains("note:"))
        assertTrue("اللوحة مفيهاش الاسم المشتق: " + body, body.contains(CryptoStore.diskName(logical)))
    }
}
