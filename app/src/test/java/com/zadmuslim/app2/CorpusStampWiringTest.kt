/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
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
 * 2026-12-11 (V1/V2): التوصيل الحقيقى لختم المصحف المستورد.
 * القرار الصافى مقيس على JVM فى CorpusStampTest؛ هنا الملفات ومفتاح الجهاز والمسار اللى `openImportedCorpus`
 * بينادى عليه. التلات حالات: ملف بنفس الطول بمحتوى تانى · ختم بلا توقيع · ملف مطابق.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 28, 30, 33, 34])
class CorpusStampWiringTest {
    private lateinit var app: Context
    private lateinit var corpus: File
    private lateinit var stamp: File

    @Before fun up() {
        app = RuntimeEnvironment.getApplication()
        KeyHolder.init(app); CryptoStore.init(app); SafeMode.reset()
        corpus = Packs.corpusFile(app); stamp = Packs.corpusStamp(app)
        corpus.delete(); stamp.delete()
        Packs.forgetCorpusVerdict(); Packs.error = null
        Packs.corpusReady = false
    }

    @After fun down() {
        corpus.delete(); stamp.delete()
        Packs.forgetCorpusVerdict(); Packs.error = null
        Packs.corpusReady = false
        Packs.corpusPin = CorpusImport.EXPECTED_SHA
    }

    private fun sha(b: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @Test fun aSameLengthSwapIsRefusedByTheHash() {
        val original = ByteArray(4096) { 1 }
        corpus.writeBytes(original)
        // ختم سليم: توقيع صحيح، مربوط بالـpin وبالطول — بالظبط اللى الاستيراد بيكتبه.
        stamp.writeText(CorpusStamp.seal(CorpusImport.EXPECTED_SHA, original.size.toLong(), KeyHolder.keys::hmac))
        // المحتوى بقى ملف تانى بنفس الطول.
        corpus.writeBytes(ByteArray(4096) { 2 })
        Packs.forgetCorpusVerdict()
        assertEquals("hash does not match the stamp", Packs.corpusVerdict(app, corpus))
        assertFalse("ما يفتحش", Packs.openCorpus(app))
    }

    @Test fun anUnsignedStampIsRefused() {
        val body = ByteArray(1024) { 3 }
        corpus.writeBytes(body)
        stamp.writeText(CorpusImport.EXPECTED_SHA + " " + body.size)   // الشكل القديم: بلا توقيع
        Packs.forgetCorpusVerdict()
        assertEquals("stamp not signed by this device", Packs.corpusVerdict(app, corpus))
    }

    @Test fun aStampSignedByAnotherKeyIsRefused() {
        val body = ByteArray(1024) { 5 }
        corpus.writeBytes(body)
        val otherKey = ByteArray(32) { 9 }
        val other = { d: ByteArray -> javax.crypto.Mac.getInstance("HmacSHA256")
            .also { it.init(javax.crypto.spec.SecretKeySpec(otherKey, "HmacSHA256")) }.doFinal(d) }
        stamp.writeText(CorpusStamp.seal(sha(body), body.size.toLong(), other))
        Packs.forgetCorpusVerdict()
        assertEquals("stamp not signed by this device", Packs.corpusVerdict(app, corpus))
    }

    @Test fun aMatchingFileGetsPastTheGuard() {
        val body = ByteArray(1024) { 4 }
        corpus.writeBytes(body)
        Packs.corpusPin = sha(body)
        stamp.writeText(CorpusStamp.seal(sha(body), body.size.toLong(), KeyHolder.keys::hmac))
        Packs.forgetCorpusVerdict()
        assertNull("الملف مش باك حقيقى، فالفشل بعد كده جاى من القارئ مش من الفحص", Packs.corpusVerdict(app, corpus))
    }

    @Test fun aMissingStampIsRefused() {
        corpus.writeBytes(ByteArray(64) { 6 })
        Packs.forgetCorpusVerdict()
        assertEquals("no stamp", Packs.corpusVerdict(app, corpus))
    }

    @Test fun theLegacyStampStillOpensWhenTheWholeFileMatchesThePin() {
        // من استورد قبل التحديث: ختم قديم بلا توقيع. بيتقبل مرة واحدة لما البصمة الكاملة تطابق الـpin.
        val body = ByteArray(512) { 7 }
        corpus.writeBytes(body)
        Packs.corpusPin = sha(body)
        stamp.writeText(sha(body) + " " + body.size)
        Packs.forgetCorpusVerdict()
        assertNull("الترقية بتقبل الختم القديم لما البصمة الكاملة تطابق", Packs.corpusVerdict(app, corpus))
    }

    @Test fun theLegacyStampIsRefusedWhenTheFileDoesNotMatch() {
        corpus.writeBytes(ByteArray(512) { 8 })
        stamp.writeText(CorpusImport.EXPECTED_SHA + " 512")
        Packs.forgetCorpusVerdict()
        assertTrue(Packs.corpusVerdict(app, corpus)!!.startsWith("stamp not signed"))
    }
}
