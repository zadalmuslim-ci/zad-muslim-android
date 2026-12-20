/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.io.File
import java.security.MessageDigest

/**
 * النسخة الاحتياطية: ملف واحد فيه كل بيانات المستخدم، بيتصدّر ويتستورد على جهاز تاني.
 *
 * الشكل ثابت ومقروء:
 * ```
 * ZADMUSLIM-BACKUP 3
 * {"format":"zad-backup","version":4,"createdAt":"…","appVersion":"…","sections":{…}}
 * SHA256 <٦٤ حرف hex>
 * ```
 * ١. **إصدار صريح** في السطر الأول وجوه المحتوى: أي ملف من إصدار تاني بيتمسك برسالة، مش بيتقرا غلط.
 * ٢. **بصمة SHA-256** على بايتات سطر المحتوى بالظبط: الملف المقطوع أو المتعدّل بيترفض قبل أي لمس للحالة.
 * ٣. **القراءة كلها قبل أي كتابة**: [read] مش بيكتب حاجة، والدمج ([BackupMerge]) بيحصل بعد ما الملف يتقبل.
 * ٤. **مفيش مفتاح بيسافر**: [FORBIDDEN] بتتمسك على الملف كله.
 * ٥. **صفر صلاحيات**: المستخدم هو اللي بيختار الملف (ACTION_CREATE_DOCUMENT / ACTION_OPEN_DOCUMENT).
 * ٦. **طبقة كلمة سر اختيارية جاهزة**: لو المستخدم طلب، سطر المحتوى بيبقى حاوية AES-GCM بمفتاح PBKDF2،
 *    والبنية زي ما هي والبصمة بتحسب على الحاوية.
 */
object Backup {

    const val MAGIC = "ZADMUSLIM-BACKUP"
    const val FORMAT = "zad-backup"

    /** إصدار الصيغة. الملف اللي عليه رقم أكبر أو أصغر بيترفض برسالة صريحة. */
    const val VERSION = 4

    /** دورات PBKDF2 لطبقة كلمة السر. */
    const val KDF_ITER = 600_000

    /** أقصى حجم مقبول لملف نسخة احتياطية (الحالة صغيرة؛ الرقم ده سقف حماية مش حجم متوقع). */
    const val MAX_BYTES = 32 * 1024 * 1024

    /** حقول ممنوع تظهر في أي ملف نسخة احتياطية، أيًا كان اللي بيقوله. */
    val FORBIDDEN = listOf("keys", "key", "kek", "dek", "pin", "password", "cert", "secret", "hmac_key", "softkey")

    private val MAGIC_RE = Regex("^" + Regex.escape(MAGIC) + " ([0-9]{1,9})$")
    private val SHA_RE = Regex("^SHA256 ([0-9a-f]{64})$")

    /** نتيجة القراءة: حالة جاهزة للدمج، أو سبب رفض برسالة عربية. */
    sealed class Outcome {
        /** [migratedFrom] مش null لو الملف كان من إصدار أقدم واتقرا بالمسار المتساهل. */
        class Ok(
            val state: BackupState,
            val createdAt: String,
            val appVersion: String,
            val migratedFrom: Int? = null,
        ) : Outcome()
        class Rejected(val reason: String) : Outcome()
    }

    // ───────────── الكتابة ─────────────

    /** بيبني الملف كامل. [password] اختياري: من غيره الملف نص مقروء، وبيه حاوية مشفّرة. */
    fun export(
        state: BackupState,
        createdAt: String,
        appVersion: String,
        password: CharArray? = null,
    ): String {
        val payload = BJson.write(
            bObj(
                "format" to bStr(FORMAT),
                "version" to bInt(VERSION),
                "createdAt" to bStr(createdAt),
                "appVersion" to bStr(appVersion),
                "sections" to BackupStateCodec.encode(state),
            )
        )
        val body = if (password == null || password.isEmpty()) payload else seal(payload, password)
        val sha = sha256Hex(body.toByteArray(Charsets.UTF_8))
        return MAGIC + " " + VERSION + "\n" + body + "\nSHA256 " + sha + "\n"
    }

    // ───────────── القراءة ─────────────

    /** طول النص بالبايتات UTF-8 بلا تخصيص مصفوفة (السقف بيقيس بايتات مش حروف). */
    internal fun utf8Bytes(s: String): Long {
        var n = 0L
        var i = 0
        while (i < s.length) {
            val c = s[i]
            n += when {
                c.code < 0x80 -> 1
                c.code < 0x800 -> 2
                Character.isHighSurrogate(c) && i + 1 < s.length && Character.isLowSurrogate(s[i + 1]) -> { i++; 4 }
                else -> 3
            }
            i++
        }
        return n
    }

    /** بيقرا ويتحقق ويرجع الحالة. **مش بيكتب أي حاجة ومش بيلمس أي مخزن.** */
    fun read(text: String, password: CharArray? = null): Outcome {
        if (text.isEmpty()) return reject(BackupMessages.empty())
        // السقف بالبايتات UTF-8 مش بالحروف: العربي حرفين للبايت، فـ`text.length` كان بيسمح بضعف السقف.
        // `text.length` فحص رخيص أول (البايتات ≥ الحروف دايمًا) قبل حساب الطول الحقيقي.
        if (text.length > MAX_BYTES) return reject(BackupMessages.tooLarge(MAX_BYTES.toLong()))
        if (utf8Bytes(text) > MAX_BYTES) return reject(BackupMessages.tooLarge(MAX_BYTES.toLong()))

        val clean = normalize(text)
        if (clean.isBlank()) return reject(BackupMessages.empty())

        val lines = clean.split('\n')
        val magic = MAGIC_RE.matchEntire(lines[0].trim())
            ?: return reject(
                BackupMessages.notBackup(if (lines[0].trim().startsWith(MAGIC)) "سطر الإصدار مش بيتقرأ" else null)
            )
        val version = magic.groupValues[1].toIntOrNull()
            ?: return reject(BackupMessages.notBackup("رقم إصدار مش صالح"))

        if (version > VERSION) return reject(BackupMessages.newVersion(version, VERSION))
        if (version < 1) return reject(BackupMessages.oldVersion(version, VERSION))
        // ملف من إصدار أقدم بيتقرا: القسم اللي مش موجود بياخد الافتراضي (BackupStateCodec.decodeLenient).
        // بيانات المستخدم على جهاز قديم مش بتضيع عشان التطبيق اتحدّث.
        val migrating = version < VERSION

        if (lines.size < 3) return reject(BackupMessages.truncated())

        val last = lines[lines.size - 1].trim()
        val shaMatch = SHA_RE.matchEntire(last)
        if (shaMatch == null) {
            return reject(
                if (last.startsWith("SHA256")) BackupMessages.checksum() else BackupMessages.truncated()
            )
        }

        val body = lines.subList(1, lines.size - 1).joinToString("\n")
        val actual = sha256Hex(body.toByteArray(Charsets.UTF_8))
        if (!constantTimeEquals(actual, shaMatch.groupValues[1])) return reject(BackupMessages.checksum())

        val payload = openBody(body, password) ?: return reject(
            // `null` (جسم تالف) بيتعامل كأنه مقفول — والرسالة بتقول «محتاج كلمة سر» بدل ما تفتح جسم تالف كأنه نص.
            if (isSealed(body) != false) BackupMessages.needPassword() else BackupMessages.checksum()
        )
        if (payload.startsWith("__SEALED__")) return reject(payload.removePrefix("__SEALED__"))

        val obj = try {
            BJson.parse(payload).asObj()
        } catch (e: BJsonError) {
            ErrLog.log("backup.parse", "payload is not JSON: " + (e.message ?: e.javaClass.simpleName))
            null
        } ?: return reject(BackupMessages.badJson(null))

        if (obj.str("format") != FORMAT) return reject(BackupMessages.badJson("النوع مش " + FORMAT))
        if (obj.int("version") != version) return reject(BackupMessages.badJson("رقم الإصدار جوه المحتوى مش مطابق"))

        // المفاتيح الممنوعة: أي عمق، مش المستوى الأعلى بس — وقبل أي فك ترميز للأقسام.
        fun forbiddenIn(v: BVal, depth: Int = 0): String? {
            if (depth > 64) return null
            return when (v) {
                is BVal.Obj -> {
                    var hit: String? = null
                    for ((k, child) in v.fields) {
                        val name = k.lowercase()
                        if (FORBIDDEN.any { it == name }) { hit = name; break }
                        hit = forbiddenIn(child, depth + 1)
                        if (hit != null) break
                    }
                    hit
                }
                is BVal.Arr -> {
                    var hit: String? = null
                    for (c in v.items) { hit = forbiddenIn(c, depth + 1); if (hit != null) break }
                    hit
                }
                else -> null
            }
        }

        forbiddenIn(obj)?.let { return reject(BackupMessages.hasKeyField(it)) }

        val sections = obj.obj("sections") ?: return reject(BackupMessages.badJson("مفيش أقسام"))
        val state = if (migrating) {
            BackupStateCodec.decodeLenient(sections) ?: return reject(BackupMessages.badJson("قسم مش بيتقرأ"))
        } else {
            for (name in BackupSchema.SECTIONS) {
                if (!sections.has(name)) return reject(BackupMessages.missingSection(name))
            }
            BackupStateCodec.decode(sections) ?: return reject(BackupMessages.badJson("قسم مش بيتقرأ"))
        }

        return Outcome.Ok(
            state = state,
            createdAt = obj.str("createdAt") ?: "",
            appVersion = obj.str("appVersion") ?: "",
            migratedFrom = if (migrating) version else null,
        )
    }

    /** إشارات برّه ١..١١٤ بتتشال قبل ما تلمس الحالة — نفس قاعدة Store.init وStore.addBookmark. */
    fun saneBookmarks(ids: List<Int>): List<Int> = ids.filter { it in 1..114 }

    /**
     * كتابة ذرّية: ملف مؤقت في نفس المجلد ثم rename. لو أي حاجة فشلت الملف القديم زي ما هو.
     * (AtomicIo هو اللي بيعمل المؤقت والـfsync والـrename، وما بنكتبش هنا مباشرة.)
     */
    fun writeAtomically(target: File, body: String): Boolean = try {
        AtomicIo.writeText(target, body)
        true
    } catch (e: Throwable) {
        ErrLog.log("BAK", "atomic write failed: " + e.javaClass.simpleName)
        false
    }

    // ───────────── طبقة كلمة السر (جاهزة، والبنية ما بتتغيّرش) ─────────────

    /**
     * حاوية مقفولة = كائن JSON فيه mode="password" و ct. الشكل هو الحكم، مش وجود كلمة في نص.
     * تلات حالات: `true` مقفول · `false` مش مقفول · `null` **مش عارف** (الجسم مش JSON صالح).
     * `null` بيتعامل كأنه مقفول: `false` على جسم تالف معناها «افتحه»، وده بيودّي لقراءة جسم مقفول كأنه نص.
     */
    private fun isSealed(body: String): Boolean? {
        val o = try {
            BJson.parse(body).asObj()
        } catch (e: BJsonError) {
            ErrLog.log("BAK", "seal state unknown, treated as sealed: " + e.javaClass.simpleName)
            return null
        } ?: return null
        return o.fields["mode"]?.asStr() == "password" && o.fields["ct"]?.asStr() != null
    }

    /** أي حقل ممنوع في أي عمق — جوه sections كمان، مش المستوى الأعلى بس. */
    private fun seal(payload: String, password: CharArray): String {
        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
        val key = javax.crypto.spec.SecretKeySpec(deriveKey(password, salt, KDF_ITER), "AES")
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(payload.toByteArray(Charsets.UTF_8))
        return BJson.write(
            bObj(
                "mode" to bStr("password"),
                "kdf" to bObj(
                    "algo" to bStr("PBKDF2WithHmacSHA256"),
                    "iter" to bInt(KDF_ITER),
                    "salt" to bStr(b64(salt)),
                ),
                "iv" to bStr(b64(iv)),
                "ct" to bStr(b64(ct)),
            )
        )
    }

    /**
     * بيرجع نص المحتوى، أو نص بيبدأ بـ`__SEALED__` ووراه سبب الرفض (عشان [read] يفرّق بين
     * «محتاج كلمة سر» و«كلمة السر غلط»)، أو null لو الجسم مش مفهوم.
     */
    private fun openBody(body: String, password: CharArray?): String? {
        if (isSealed(body) == false) return body
        if (password == null || password.isEmpty()) return "__SEALED__" + BackupMessages.needPassword()
        val head = try {
            BJson.parse(body).asObj()
        } catch (e: BJsonError) {
            ErrLog.log("backup.open", "sealed body head is not JSON: " + (e.message ?: e.javaClass.simpleName))
            null
        } ?: return null
        fun damaged(): String = "__SEALED__" + BackupMessages.damaged()
        if (head.str("mode") != "password") return damaged()
        val kdf = head.obj("kdf") ?: return damaged()
        if (kdf.str("algo") != "PBKDF2WithHmacSHA256") return damaged()
        val iter = kdf.int("iter") ?: return damaged()
        if (iter < KDF_ITER || iter > 4_000_000) return damaged()
        val salt = unb64(kdf.str("salt") ?: return damaged()) ?: return damaged()
        val iv = unb64(head.str("iv") ?: return damaged()) ?: return damaged()
        val ct = unb64(head.str("ct") ?: return damaged()) ?: return damaged()
        return try {
            val key = javax.crypto.spec.SecretKeySpec(deriveKey(password, salt, iter), "AES")
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: Throwable) {
            // GCM ما بيفرّقش «كلمة سر غلط» عن «المشفّر اتغيّر»: الاتنين tag mismatch. السبب بيتسجل، والرسالة بتقول الاتنين.
            ErrLog.log("BAK", "sealed body open failed: " + e.javaClass.simpleName)
            "__SEALED__" + BackupMessages.wrongPassword()
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray =
        javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(javax.crypto.spec.PBEKeySpec(password, salt, iterations, 256)).encoded

    // عبر B64 (Security seam) — android.util.Base64 على الجهاز، وjava.util.Base64 في التستات.
    private fun b64(b: ByteArray): String = B64.enc(b)

    /** base64 مش سليم = تلف في القسم، مش «مفيش بيانات». بيرجّع null والمستدعي بيسمّي القسم التالف. */
    private fun unb64(s: String): ByteArray? = try {
        B64.dec(s)
    } catch (e: Throwable) {
        ErrLog.log("BAK", "bad base64 field: " + e.javaClass.simpleName)
        null
    }

    // ───────────── أدوات ─────────────

    private fun reject(reason: String): Outcome = Outcome.Rejected(reason)

    private fun normalize(text: String): String {
        val noBom = if (text.startsWith("\uFEFF")) text.substring(1) else text
        return noBom.replace("\r\n", "\n").replace('\r', '\n').trimEnd('\n')
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            sb.append("0123456789abcdef"[v ushr 4]).append("0123456789abcdef"[v and 0x0F])
        }
        return sb.toString()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }
}
