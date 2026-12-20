/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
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

    /**
     * سبب فشل الفتح: «بلوب مبتور» غير «اتلعب فيه أو المفتاح/AAD غلط» غير «المزوّد مش متاح».
     * قبل كده كان الكل `null` واحد، فالتلف والتلاعب كانوا بيبانوا كـ«مفيش بيانات».
     */
    enum class Fault { NONE, TOO_SHORT, TAG_MISMATCH, UNAVAILABLE }

    /** نتيجة الفتح: النص أو السبب. `why` فني بس — بيتسجل، وما بيتعرضش للمستخدم. */
    class Open(val plain: ByteArray?, val fault: Fault, val why: String) {
        val ok: Boolean get() = plain != null
    }

    /** يفتح الظرف ويرجّع السبب مع النتيجة — مش `null` صامت. */
    fun open(key: SecretKey, blob: ByteArray, aad: String): Open {
        if (blob.size < IV + 16) return Open(null, Fault.TOO_SHORT, "blob=" + blob.size + " < " + (IV + 16))
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, blob.copyOf(IV)))
            c.updateAAD(aad.toByteArray(Charsets.UTF_8))
            Open(c.doFinal(blob, IV, blob.size - IV), Fault.NONE, "")
        } catch (e: javax.crypto.AEADBadTagException) {
            Open(null, Fault.TAG_MISMATCH, e.javaClass.simpleName)
        } catch (e: java.security.GeneralSecurityException) {
            Open(null, Fault.TAG_MISMATCH, e.javaClass.simpleName)
        } catch (e: Throwable) {
            Open(null, Fault.UNAVAILABLE, e.javaClass.simpleName)
        }
    }

    /** توافق للخلف بنفس العقد القديم (`null` عند أي فشل). أي مستدعي محتاج يفرّق يستخدم [open]. */
    fun decrypt(key: SecretKey, blob: ByteArray, aad: String): ByteArray? = open(key, blob, aad).plain
}
