/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import org.junit.After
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
import java.security.MessageDigest

/**
 * 2026-12-11 (V4): «الملف موجود» ≠ «المكتبة جاهزة».
 *
 * القاعدة القديمة `Packs.corpusReady || corpusFile(ctx).isFile` كانت بتخلي الشاشة تختفى لما الملف موجود
 * ومرفوض، فالمكتبة تختفى بلا سبب ظاهر. التستات دى بتفشل على الكود القديم عند أول تأكيد `needed` — لأن
 * الكود القديم بيرجع `needed = false` بمجرد وجود الملف.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34])
class CorpusImportCheckTest {
    private lateinit var app: Context
    private lateinit var corpus: File
    private lateinit var stamp: File

    @Before fun up() {
        app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
        corpus = Packs.corpusFile(app); stamp = Packs.corpusStamp(app)
        corpus.delete(); stamp.delete()
        Packs.forgetCorpusVerdict(); Packs.corpusReady = false; Packs.corpusPin = CorpusImport.EXPECTED_SHA
        CorpusImport.resetForTest()
        // 2026-12-13: القواعد تحت بتاعت مسار الحزمة، فالاختبار بيفترض شجرة فاضية. وجود المحتوى في الشجرة
        // ليه تست لوحده (contentInTheApkTreeMeansNoImportScreenEvenWithNoPack).
        CorpusImport.contentVolumes = { 0 }
    }

    @After fun down() {
        corpus.delete(); stamp.delete()
        Packs.forgetCorpusVerdict(); Packs.corpusReady = false; Packs.corpusPin = CorpusImport.EXPECTED_SHA
        CorpusImport.resetForTest()
    }

    private fun sha(b: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @Test fun withNoFileTheScreenIsShownAndSaysNothingAlarming() {
        CorpusImport.check(app)
        assertTrue("أول تشغيل: الشاشة تظهر", CorpusImport.needed)
        assertNull("من غير رسالة خطأ", CorpusImport.message)
    }

    @Test fun aFileWithNoStampBringsTheScreenBackWithAReason() {
        corpus.writeBytes(ByteArray(1024) { 1 })
        CorpusImport.check(app)
        assertTrue("الملف موجود ومش متحقق منه: الشاشة لازم ترجع", CorpusImport.needed)
        assertEquals(CorpusImportPolicy.rejectionLine("no stamp"), CorpusImport.message)
    }

    @Test fun aChangedFileBringsTheScreenBackWithTheHashReason() {
        val original = ByteArray(4096) { 1 }
        corpus.writeBytes(original)
        stamp.writeText(CorpusStamp.seal(CorpusImport.EXPECTED_SHA, original.size.toLong(), KeyHolder.keys::hmac))
        corpus.writeBytes(ByteArray(4096) { 2 })          // نفس الطول، محتوى تانى
        Packs.forgetCorpusVerdict()
        CorpusImport.check(app)
        assertTrue(CorpusImport.needed)
        assertEquals(CorpusImportPolicy.rejectionLine("hash does not match the stamp"), CorpusImport.message)
    }

    @Test fun aVerifiedFileThatFailsToOpenIsNotReportedAsTampering() {
        val body = ByteArray(1024) { 3 }
        corpus.writeBytes(body)
        Packs.corpusPin = sha(body)                        // الملف مطابق للـpin
        stamp.writeText(CorpusStamp.seal(sha(body), body.size.toLong(), KeyHolder.keys::hmac))
        Packs.forgetCorpusVerdict()
        CorpusImport.check(app)
        assertTrue("مفيش باك حقيقى، فمفيش فتح — بس الشاشة ترجع", CorpusImport.needed)
        assertEquals(CorpusImportPolicy.openFailedLine(), CorpusImport.message)
    }

    @Test fun aReadyCorpusKeepsTheScreenAway() {
        Packs.corpusReady = true
        CorpusImport.check(app)
        assertFalse(CorpusImport.needed)
    }

    @Test fun aUserWhoSkippedIsNotAskedAgainEvenWhenTheFileIsRefused() {
        corpus.writeBytes(ByteArray(1024) { 4 })
        CorpusImport.skipped = true
        CorpusImport.check(app)
        assertFalse("اللى اختار «لاحقًا» ما يتزنقش", CorpusImport.needed)
        // والسبب يفضل مكتوب، فشاشة الاستيراد من القائمة بتشرحه لما يفتحها بنفسه.
        assertEquals(CorpusImportPolicy.rejectionLine("no stamp"), CorpusImport.message)
    }

    /** 2026-12-13 (أمر main): الكتب جوّه الشجرة ⇒ صفر شاشة استيراد، والحزمة تسريع اختياري. */
    @Test fun contentInTheApkTreeMeansNoImportScreenEvenWithNoPack() {
        CorpusImport.contentVolumes = { 675 }
        CorpusImport.check(app)
        assertFalse("المحتوى موجود في الشجرة: مفيش شاشة استيراد", CorpusImport.needed)
        assertNull("ومن غير رسالة إزعاج", CorpusImport.message)
        assertTrue("والسبب مكتوب في السجل",
            ErrLog.snapshot().any { it.contains("content in the APK asset tree") })
    }

    /** باك مرفوض + شجرة فيها كتب: التطبيق يفتح على الكتب، والسبب يتسجل ويظهر في الشاشة الاختيارية بس. */
    @Test fun aRefusedPackDoesNotBlockTheAppWhenTheTreeHasContent() {
        corpus.writeBytes(ByteArray(1024) { 5 })
        CorpusImport.contentVolumes = { 675 }
        CorpusImport.check(app)
        assertFalse("الشجرة فيها المحتوى: مفيش شاشة إجبارية", CorpusImport.needed)
        assertEquals("والسبب مكتوب عشان يظهر في شاشة الاستيراد الاختيارية",
            CorpusImportPolicy.rejectionLine("no stamp"), CorpusImport.message)
    }
}
