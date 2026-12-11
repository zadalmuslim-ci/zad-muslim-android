/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * الظرف اللى بيستخدمه المخزنين: iv(12) || ciphertext||tag، والاسم هو الـAAD.
 *
 * 2026-12-11: الـAAD هو اسم الملف، فبلوب منسوخ من `enc/viewmode` فوق `enc/lock.reader` ما بيفكّش —
 * قبل كده كان بيفكّ، ونسخة واحدة كفاية عشان تفتح القفل أو ترجّع حالة قديمة.
 * الكود ده javax.crypto صافى (بلا أندرويد) عشان الاقتران ده يتقاس على JVM عادى (SealTest).
 */
object Seal {
    const val IV = 12
    const val TAG_BITS = 128

    fun encrypt(key: SecretKey, plain: ByteArray, aad: String, iv: ByteArray): ByteArray {
        require(iv.size == IV) { "GCM nonce must be $IV bytes" }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        c.updateAAD(aad.toByteArray(Charsets.UTF_8))
        return iv + c.doFinal(plain)
    }

    /** null on any failure: wrong name, wrong key, flipped byte, truncated blob. Never throws. */
    fun decrypt(key: SecretKey, blob: ByteArray, aad: String): ByteArray? = try {
        if (blob.size < IV + 16) null else {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, blob.copyOf(IV)))
            c.updateAAD(aad.toByteArray(Charsets.UTF_8))
            c.doFinal(blob, IV, blob.size - IV)
        }
    } catch (_: Throwable) { null }
}
