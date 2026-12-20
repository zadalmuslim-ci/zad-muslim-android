/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import javax.crypto.spec.SecretKeySpec

/**
 * 2026-12-11 — الاقتران بالاسم (AAD) فى ظرف AES-256-GCM.
 * ده التست اللى كان بيفشل قبل التغيير: بلوب منسوخ من ملف لملف كان بيفك عادى، فنسخة واحدة من
 * `enc/viewmode` فوق `enc/lock.reader` كانت كفاية عشان تفتح القفل.
 */
class SealTest {
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
    private val iv = ByteArray(12) { (it * 7).toByte() }

    @Test fun theSameNameRoundTrips() {
        val blob = Seal.encrypt(key, "1".toByteArray(), "lock.reader", iv)
        assertArrayEquals("1".toByteArray(), Seal.decrypt(key, blob, "lock.reader"))
    }

    @Test fun aBlobCopiedToAnotherNameDoesNotOpen() {
        val blob = Seal.encrypt(key, "1".toByteArray(), "viewmode", iv)
        assertNull("اسم تانى ⇒ ما يفتحش", Seal.decrypt(key, blob, "lock.reader"))
        assertNotNull("اسمه هو ⇒ يفتح", Seal.decrypt(key, blob, "viewmode"))
    }

    @Test fun aFlippedByteDoesNotOpen() {
        val blob = Seal.encrypt(key, "1".toByteArray(), "state", iv)
        blob[blob.size - 1] = (blob[blob.size - 1].toInt() xor 1).toByte()
        assertNull(Seal.decrypt(key, blob, "state"))
    }

    @Test fun aTruncatedBlobDoesNotOpen() {
        val blob = Seal.encrypt(key, "1".toByteArray(), "state", iv)
        assertNull(Seal.decrypt(key, blob.copyOf(5), "state"))
        assertNull(Seal.decrypt(key, ByteArray(0), "state"))
    }

    @Test fun aLegacyBlobWrittenWithoutANameOnlyOpensWithoutOne() {
        // الترحيل: القديم اتكتب بلا AAD، فبيفك بـ"" وبس — وبعدها بيتكتب من جديد بالاسم.
        val legacy = Seal.encrypt(key, "1".toByteArray(), "", iv)
        assertNotNull(Seal.decrypt(key, legacy, ""))
        assertNull("القديم ما يفتحش باسم ملف", Seal.decrypt(key, legacy, "lock.reader"))
    }

    @Test fun aWrongKeyDoesNotOpen() {
        val other = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
        val blob = Seal.encrypt(key, "1".toByteArray(), "state", iv)
        assertNull(Seal.decrypt(other, blob, "state"))
    }
}
