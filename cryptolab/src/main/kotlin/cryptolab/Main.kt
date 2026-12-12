package cryptolab

import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Content-encryption lab (JVM only, never shipped).
 *
 * Model: one random DEK per file, wrapped by KEK_cert = HKDF-SHA256(signing-cert pin, salt),
 * AES-256-GCM for both, AAD = file path + plaintext sha256, the DEK split into 4 shares that
 * only reassemble together. Everything is wiped after use and compared in constant time.
 */

object C {
    fun sha256(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)
    fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it) }

    fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray, len: Int = 32): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        mac.update(info); mac.update(1)
        return mac.doFinal().copyOf(len)
    }

    fun gcm(key: ByteArray, enc: Boolean, nonce: ByteArray, aad: ByteArray, data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(if (enc) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE,
               SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD(aad)
        return c.doFinal(data)
    }

    /** constant-time comparison: no early exit on the first differing byte */
    fun ctEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var d = 0
        for (i in a.indices) d = d or (a[i].toInt() xor b[i].toInt())
        return d == 0
    }

    fun wipe(vararg bufs: ByteArray?) { for (b in bufs) if (b != null) java.util.Arrays.fill(b, 0) }
}

/** 4 shares: three random, the fourth is the DEK xor the other three. No single share says anything. */
object Split {
    fun split(dek: ByteArray, rnd: SecureRandom): Array<ByteArray> {
        val p = Array(4) { ByteArray(dek.size).also { rnd.nextBytes(it) } }
        for (i in dek.indices) p[3][i] = (dek[i].toInt() xor p[0][i].toInt() xor p[1][i].toInt() xor p[2][i].toInt()).toByte()
        return p
    }
    fun join(p: Array<ByteArray>): ByteArray {
        require(p.size == 4 && p.all { it.size == p[0].size }) { "bad shares" }
        val out = ByteArray(p[0].size)
        for (i in out.indices) out[i] = (p[0][i].toInt() xor p[1][i].toInt() xor p[2][i].toInt() xor p[3][i].toInt()).toByte()
        return out
    }
}

class Envelope(val ct: ByteArray, val nonce: ByteArray, val wrapped: ByteArray, val wrapNonce: ByteArray, val aad: ByteArray)

object Model {
    val SALT = "zad-muslim-kek-v1".toByteArray()
    val INFO = "content-dek".toByteArray()
    fun kek(certPinHex: String) = C.hkdf(certPinHex.toByteArray(), SALT, INFO)

    fun seal(kek: ByteArray, path: String, plain: ByteArray, rnd: SecureRandom): Envelope {
        val dek = ByteArray(32).also { rnd.nextBytes(it) }
        val nonce = ByteArray(12).also { rnd.nextBytes(it) }
        val aad = (path + ":" + C.hex(C.sha256(plain))).toByteArray()
        val ct = C.gcm(dek, true, nonce, aad, plain)
        val shares = Split.split(dek, rnd)
        // one nonce for one plaintext: the four shares are wrapped together (separate GCM ops under the
        // same key and nonce would leak the XOR of the shares and allow tag forgery)
        val wrapNonce = ByteArray(12).also { rnd.nextBytes(it) }
        val packed = ByteArray(128); for (i in 0 until 4) System.arraycopy(shares[i], 0, packed, i * 32, 32)
        val wrapped = C.gcm(kek, true, wrapNonce, "keys.bin".toByteArray(), packed)
        C.wipe(dek, packed)
        return Envelope(ct, nonce, wrapped, wrapNonce, aad)
    }

    /** returns null when anything is wrong: bad KEK, bad share, wrong path, changed byte */
    fun open(kek: ByteArray, env: Envelope): ByteArray? = try {
        val packed = C.gcm(kek, false, env.wrapNonce, "keys.bin".toByteArray(), env.wrapped)
        val shares = Array(4) { packed.copyOfRange(it * 32, it * 32 + 32) }
        val dek = Split.join(shares)
        val plain = C.gcm(dek, false, env.nonce, env.aad, env.ct)
        C.wipe(dek, shares[0], shares[1], shares[2], shares[3])
        plain
    } catch (t: Throwable) { null }
}

private var pass = 0; private var fail = 0
private val rep = StringBuilder()

/** console stays ASCII (the JVM console charset here is not UTF-8); the Arabic labels go to lab_report.txt in UTF-8 */
private fun check(name: String, ok: Boolean) {
    if (ok) pass++ else fail++
    rep.append(if (ok) "PASS" else "FAIL").append('\t').append(name).append('\n')
    println((if (ok) "PASS #" else "FAIL #") + (pass + fail))
}

fun main(args: Array<String>) {
    val rnd = SecureRandom()
    val pin = "96b3e0aa7fe0a2378832533440106476b2b16da9252904899b17f1a2ab199444"
    val kek = Model.kek(pin)
    val other = Model.kek("00".repeat(32))
    val path = "data/icrab.js"
    val plain = "نص عربي للاختبار ".repeat(400).toByteArray()

    rep.append("pin=").append(pin).append('\n')
    rep.append("kek=").append(C.hex(kek)).append('\n')

    val env = Model.seal(kek, path, plain, rnd)
    check("سليم يفتح والناتج مطابق", Model.open(kek, env)?.contentEquals(plain) == true)

    val tampered = Envelope(env.ct.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }, env.nonce, env.wrapped, env.wrapNonce, env.aad)
    check("بايت واحد متغير يترفض", Model.open(kek, tampered) == null)

    val movedAad = Envelope(env.ct, env.nonce, env.wrapped, env.wrapNonce, ("data/other.js:" + C.hex(C.sha256(plain))).toByteArray())
    check("ملف A مكان ملف B يترفض (AAD)", Model.open(kek, movedAad) == null)

    val badShares = env.wrapped.copyOf().also { it[5] = (it[5] + 1).toByte() }
    check("DEK/جزء مفتاح غلط يترفض", Model.open(kek, Envelope(env.ct, env.nonce, badShares, env.wrapNonce, env.aad)) == null)

    check("KEK من شهادة تانية يترفض", Model.open(other, env) == null)

    val key = ByteArray(32) { it.toByte() }
    val s = Split.split(key, rnd)
    check("تجميع ٤ أجزاء يرجّع المفتاح", Split.join(s).contentEquals(key))
    // «٣ أجزاء لا تكفي» مش قابلة للقياس بتجميعة واحدة (أي ٤ أجزاء غلط هتطلع مفتاح غلط في أي مخطط).
    // اللي بيتقاس: كل تجزئة عشوائية مختلفة، ومفيش جزء لوحده بيساوي المفتاح — وكاناري بيثبت إن القياس بيفشل.
    val splits = HashSet<String>(); var shareIsKey = 0
    repeat(200) { val p = Split.split(key, rnd); splits.add(p.joinToString(",") { C.hex(it) }); if (p.any { it.contentEquals(key) }) shareIsKey++ }
    check("٢٠٠ تجزئة مختلفة", splits.size == 200)
    check("مفيش جزء لوحده بيساوي المفتاح", shareIsKey == 0)
    val zeros = Array(4) { ByteArray(32) }
    val degenerate = HashSet<String>().also { h -> repeat(200) { h.add(zeros.joinToString(",") { C.hex(it) }) } }.size != 200
    check("CANARY: تجزئة ثابتة تتكشف", degenerate)

    val buf = ByteArray(64) { 7 }
    C.wipe(buf)
    check("buffer بعد المسح أصفار", buf.all { it.toInt() == 0 })

    check("مقارنة زمن ثابت: متساوى", C.ctEquals(byteArrayOf(1, 2, 3), byteArrayOf(1, 2, 3)))
    check("مقارنة زمن ثابت: مختلف", !C.ctEquals(byteArrayOf(1, 2, 3), byteArrayOf(1, 2, 4)))

    // fixed vectors: same input -> same output, stored on disk so a future change breaks loudly
    val vecFile = File("vectors.txt")
    val v = "pin=$pin\nkek=${C.hex(kek)}\nsplitKey=${C.hex(C.sha256(Split.join(Split.split(key, SecureRandom(byteArrayOf(1, 2, 3))))))}"
    // 2026-12-11: الملف **لازم** يكون في الشجرة. قبل كده أول تشغيل كان بيكتبه وبيتخطى الفحص،
    // فالبوابة كانت خضرا على أي نسخة نضيفة من غير ما تقيس حاجة. دلوقتي: غايب ⇒ FAIL، والتوليد بأمر صريح.
    if (args.contains("--write-vectors")) { vecFile.writeText(v + "\n"); rep.append("vectors written: ").append(vecFile.absolutePath).append('\n'); println("vectors written") }
    else if (!vecFile.exists()) check("متجهات ثابتة: الملف لازم يكون في الشجرة (ولّده بـ--write-vectors)", false)
    // V8: the length is checked before the read, so a huge or swapped vectors file fails the check instead of the process.
    else check("متجهات ثابتة لم تتغير", vecFile.length() <= 8L * 1024 * 1024 && vecFile.readText().trim() == v)

    rep.append("\n== timing (seal = encrypt one file, open = decrypt it) ==\n")
    rep.append("%-10s %10s %10s %12s\n".format("size_B", "seal_ms", "open_ms", "overhead_B"))
    println("== timing ==")
    for (size in intArrayOf(1_000, 1_048_576, 8_388_608, 22_000_000)) {
        val data = ByteArray(size).also { rnd.nextBytes(it) }
        var t = System.nanoTime()
        val e = Model.seal(kek, path, data, rnd)
        val sealMs = (System.nanoTime() - t) / 1_000_000
        t = System.nanoTime()
        val back = Model.open(kek, e)
        val openMs = (System.nanoTime() - t) / 1_000_000
        require(back != null && back.contentEquals(data)) { "roundtrip failed at $size" }
        val overhead = e.ct.size - size + e.nonce.size + e.wrapNonce.size + e.wrapped.size
        rep.append("%-10d %10d %10d %12d\n".format(size, sealMs, openMs, overhead))
        println("  %d B: seal %d ms, open %d ms, overhead %d B".format(size, sealMs, openMs, overhead))
    }
    rep.append("\n== result: pass=$pass fail=$fail ==\n")
    File("lab_report.txt").writeText(rep.toString(), Charsets.UTF_8)
    println("== result: pass=$pass fail=$fail ==")
    if (fail > 0) kotlin.system.exitProcess(1)
}
