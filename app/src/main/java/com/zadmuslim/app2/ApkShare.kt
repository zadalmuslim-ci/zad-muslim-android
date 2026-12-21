/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale

/**
 * مشاركة البرنامج نفسه كملف APK — الزرار التالت في «الزراير التلاتة» (قرار الوكيل ١ ديسمبر ٢٠٢٦،
 * وأكّده ١٢ ديسمبر ١٦:٠٢: «الزرار اللي أنا قلت لك تعمله لي بتاع المشاركة اوعى تنساه في الإعدادات»).
 *
 * **الملف بيتقرا من مكانه، مفيش نسخة:** الـAPK المثبَّت ساكن في `/data/app/…/base.apk`، و`FileProvider`
 * مش بيخدم مسار برّه المسارات المعلنة. فالبديل هنا [ApkProvider] — مزوّد صغير بيقفل الملف ده
 * بـ`ParcelFileDescriptor` ويسلّمه للمستقبل وقت القراءة بس. النسخة القديمة كانت بتنسخ الـAPK في الكاش
 * قبل كل مشاركة (~١٨٨ ميجا كتابة كل ضغطة، وبايت ناقص لو التخزين خلص = ملف مكسور عند اللي بيستلم).
 *
 * **الملف اللي مش هيتسطّب ما بيتشيّرش:** [ApkShare.check] بيقيس أربع حاجات قبل أي مشاركة — الملف مقروء،
 * مش مقسّم (`splitSourceDirs` فاضي)، عليه بلوك توقيع v2/v3، وشهادته هي شهادة النسخة الرسمية. أي واحدة
 * تسقط ⇒ الزرار مقفول وسطر عربي بيقول السبب. الحماية الحقيقية من التعديل هي توقيع أندرويد نفسه: أي تغيير
 * في بايت واحد بيخلّي النظام يرفض التسطيب، مش إحنا.
 *
 * **الحجم معروف قبل الشير:** [ApkShare.facts] بيقرا الحجم الحقيقي للملف المثبَّت، و[ApkShare.adviceLines]
 * بيقول للمستخدم مين هيقبل الملف ومين لأ من حدود مقيسة ([ApkShareLimits])، مش من تقديرات.
 *
 * **صفر نص عربي في الكومپوزابل:** كل كلام المستخدم هنا في [ApkShareTexts].
 *
 * المصادر المقيسة (اتقرأت ٢٠٢٦-١٢-١٣):
 *  · واتساب — «How to send media, contacts, or location» (مركز مساعدة واتساب، تبويب أندرويد):
 *    «Document … up to 2 GB» · «For documents, the maximum file size allowed is 2 GB».
 *    (سقف الـ١٠٠ ميجا اللي كان مكتوب في الطلب قديم: واتساب رفعه لـ٢ جيجا في مايو ٢٠٢٢.)
 *  · جيميل — «File types blocked in Gmail» (دعم جوجل): `.apk` في قائمة الأنواع الممنوعة كـattachment،
 *    فالرفض **بالنوع** مش بالحجم.
 *  · تلجرام — «Telegram FAQ»: ملفات لحد ٢ جيجا لكل ملف، أو ٤ جيجا مع بريميوم.
 *  · بلوتوث · كويك شير · واي فاي دايركت · الكابل: مفيش سقف معلن من النظام.
 */
object ApkShareTexts {

    const val CHOOSER = "مشاركة التطبيق"
    const val SHARE_BUTTON = "مشاركة البرنامج (APK)"
    const val SAVE_BUTTON = "حفظ نسخة في التنزيلات"
    const val INSTALL_BUTTON = "تسطيب النسخة المحفوظة"
    const val PREPARING = "بجهّز ملف التطبيق…"
    const val OPENED = "اتفتحت قائمة المشاركة — اختار الطريقة اللي هتوصّل الملف"

    const val NO_FILE = "مش قادر أقرأ ملف التطبيق المثبَّت"
    const val NO_V2V3 = "التوقيع الحديث (v2/v3) مش سليم في الملف ده، وأندرويد بيرفض تسطيب أي APK اتغيّر فيه بايت — مش هشيّره"
    const val CERT_UNMEASURED = "مش قادر أتأكد من توقيع الملف، فمش هشيّره"
    const val CERT_MISMATCH = "توقيع الملف مش توقيع النسخة الرسمية — مش هشيّره"
    const val SPLIT = "النسخة دي مقسّمة على أكتر من ملف، والملف الواحد مش هيتسطّب لوحده"
    const val NO_RECEIVER = "مفيش تطبيق على الجهاز بيستقبل ملف APK"

    const val SAVED = "اتحفظت النسخة، وبصمتها بعد الحفظ مطابقة للأصل"
    const val SAVE_FAILED = "الحفظ ما كمّلش — جرّب تاني"
    const val SAVE_MISMATCH = "النسخة المحفوظة بصمتها مش مطابقة، فاتشالت — جرّب تاني"
    const val INSTALL_FAILED = "مفيش تطبيق على الجهاز يفتح ملف التسطيب — افتحه من مجلد التنزيلات"

    /** سطر الحجم. مثال: «حجم الملف: ١٨٨٫٨ ميجا». */
    fun sizeLine(bytes: Long): String = "حجم الملف: " + ApkShare.sizeLabel(bytes)

    fun whatsappLine(bytes: Long): String =
        if (bytes <= ApkShareLimits.WHATSAPP_DOC_MAX) "واتساب: هيقبله كمستند (سقفه ٢ جيجا)"
        else "واتساب: مش هيقبل الحجم ده (سقفه ٢ جيجا للمستندات)"

    fun gmailLine(): String = "جيميل: بيرفض ملفات APK نفسها مهما كان حجمها — الرفض بالنوع مش بالحجم"

    fun telegramLine(bytes: Long): String =
        if (bytes <= ApkShareLimits.TELEGRAM_MAX) "تلجرام: هيقبله (سقفه ٢ جيجا، و٤ جيجا مع بريميوم)"
        else "تلجرام: مش هيقبل الحجم ده على الحساب العادي (٢ جيجا، و٤ جيجا مع بريميوم)"

    fun localLine(): String =
        "بلوتوث · كويك شير · واي فاي دايركت · الكابل: مفيش سقف من النظام، والملف بيتسطّب على طول"

    fun saveLine(name: String): String = "لو مفيش قناة قبلت الملف: احفظ نسخة باسم " + name + " في التنزيلات"
}

/** حدود القنوات المقيسة — أرقام بمصادرها في تعليق الملف، مش تقديرات. */
object ApkShareLimits {
    const val WHATSAPP_DOC_MAX: Long = 2L * 1024 * 1024 * 1024
    const val TELEGRAM_MAX: Long = 2L * 1024 * 1024 * 1024
    const val TELEGRAM_PREMIUM_MAX: Long = 4L * 1024 * 1024 * 1024
}

/** سبب منع المشاركة. [NONE] = مفيش مانع. */
enum class ApkBlock { NONE, NO_FILE, NOT_SIGNED, CERT_UNMEASURED, CERT_MISMATCH, SPLIT }

/** اللي اتقاس من الملف على الجهاز. `certSha256 = null` معناها «مش مقيس»، مش «سليم». */
data class ApkFacts(
    val path: String = "",
    val bytes: Long = 0L,
    val sha256: String = "",
    val splitCount: Int = 0,
    val certSha256: String? = null,
    val hasV2V3: Boolean = false,
)

/** قرار الزرار: يتشيّر ولا لأ، وليه، وبأي سطر للمستخدم. */
data class ApkDecision(val shareable: Boolean, val block: ApkBlock, val line: String)

/**
 * مشاركة البرنامج نفسه كملف APK.
 *
 * `prepare` بترجّع Uri مقروء للمستقبل أو سطر عربي بالسبب، و`open` بتفتح قائمة مشاركة النظام.
 */
object ApkShare {

    /** نوع الـAPK — بيفتح مستقبل الحزمة عند الطرف التاني (بلوتوث · Nearby Share · SHAREIT · تليجرام…). */
    const val MIME = "application/vnd.android.package-archive"

    /** سلطة المزوّد — لازم تطابق `android:authorities` في المانيفست. */
    const val AUTHORITY_SUFFIX = ".apkshare"

    /** نتيجة التجهيز: إما Uri مقروء للمستقبل، أو سطر عربي بالسبب. */
    sealed class Prep {
        class Ok(val uri: Uri, val bytes: Long = 0L) : Prep()
        class Fail(val why: String) : Prep()
    }

    /** اسم الملف المشارَك: امتداد `.apk` صريح والنسخة في الاسم. */
    fun fileName(versionName: String = BuildConfig.VERSION_NAME): String {
        val v = versionName.trim().ifBlank { "1" }
        val safe = v.map { if (it.isLetterOrDigit() || it == '.' || it == '_' || it == '-') it else '_' }.joinToString("")
        return "zad-almuslim-" + safe + ".apk"
    }

    /** الحجم بالعربي: «١٨٨٫٨ ميجا» · «١٫٢ جيجا». مش بنقرّب لفوق عشان الرقم ما يكبرش على الحقيقة. */
    fun sizeLabel(bytes: Long): String {
        val mb = 1024.0 * 1024.0
        val gb = mb * 1024.0
        val b = if (bytes < 0) 0L else bytes
        return if (b >= gb) dec(b / gb) + " جيجا" else dec(b / mb) + " ميجا"
    }

    private fun dec(v: Double): String {
        val s = String.format(Locale.US, "%.1f", v)
        val trimmed = if (s.endsWith(".0")) s.dropLast(2) else s
        return ar(trimmed).replace('.', '\u066B')
    }

    /** كل السطور اللي المستخدم بيقراها قبل الشير: الحجم، وبعدها كل قناة وحكمها. */
    fun adviceLines(bytes: Long): List<String> = listOf(
        ApkShareTexts.sizeLine(bytes),
        ApkShareTexts.whatsappLine(bytes),
        ApkShareTexts.gmailLine(),
        ApkShareTexts.telegramLine(bytes),
        ApkShareTexts.localLine(),
    )

    /** بصمة مختصرة للسجل الداخلي فقط (أول ٨ وآخر ٨). مش بتتعرض للمستخدم ولا للمستقبِل. */
    fun shortPrint(sha256: String): String {
        val s = sha256.trim().lowercase(Locale.US)
        if (s.length <= 16) return s
        return s.take(8) + "…" + s.takeLast(8)
    }

    /**
     * بوابة الأمان: الملف اللي مش هيتسطّب ما بيتشيّرش.
     * `expectedCert` فاضي = مفيش شهادة مثبتة (بناء تطوير)، وساعتها شرط التوقيع الحديث لوحده هو الحكم.
     */
    fun decide(f: ApkFacts, expectedCert: String = ""): ApkDecision {
        fun no(b: ApkBlock, line: String) = ApkDecision(false, b, line)
        if (f.path.isBlank() || f.bytes <= 0L) return no(ApkBlock.NO_FILE, ApkShareTexts.NO_FILE)
        if (f.splitCount > 0) return no(ApkBlock.SPLIT, ApkShareTexts.SPLIT)
        if (!f.hasV2V3) return no(ApkBlock.NOT_SIGNED, ApkShareTexts.NO_V2V3)
        val want = expectedCert.trim().lowercase(Locale.US)
        if (want.isNotEmpty()) {
            val got = f.certSha256?.trim()?.lowercase(Locale.US)
            if (got.isNullOrEmpty()) return no(ApkBlock.CERT_UNMEASURED, ApkShareTexts.CERT_UNMEASURED)
            if (got != want) return no(ApkBlock.CERT_MISMATCH, ApkShareTexts.CERT_MISMATCH)
        }
        return ApkDecision(true, ApkBlock.NONE, ApkShareTexts.OPENED)
    }

    /** sha256 للملف بتدفّق (٦٤ ك.ب كل مرة) — الذاكرة ثابتة مهما كبر الملف. */
    fun sha256OfFile(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return hexOf(md.digest())
    }

    /**
     * هل الملف فيه بلوك توقيع حديث (v2/v3)؟ البلوك بيقعد قبل الـcentral directory بالظبط، ومكانه بيتقرا
     * من مؤشر الـEOCD في آخر الملف. قراءة من مكانها على القرص، مش الملف كله في الذاكرة.
     */
    fun hasV2V3Signature(f: File): Boolean {
        if (!f.isFile || f.length() < 64) return false
        RandomAccessFile(f, "r").use { raf ->
            val len = raf.length()
            val tailLen = minOf(len, 128L * 1024L).toInt()
            val tail = ByteArray(tailLen)
            raf.seek(len - tailLen)
            raf.readFully(tail)
            var eocd = -1
            var i = tailLen - 22
            while (i >= 0) {
                if (tail[i] == 0x50.toByte() && tail[i + 1] == 0x4b.toByte() &&
                    tail[i + 2] == 0x05.toByte() && tail[i + 3] == 0x06.toByte()
                ) { eocd = i; break }
                i--
            }
            if (eocd < 0) return false
            val cdOffset = intAt(tail, eocd + 16).toLong() and 0xFFFFFFFFL
            val magicAt = cdOffset - 16
            if (magicAt < 32 || magicAt > len - 16) return false
            val buf = ByteArray(16)
            raf.seek(magicAt)
            raf.readFully(buf)
            return buf.contentEquals("APK Sig Block 42".toByteArray(Charsets.US_ASCII))
        }
    }

    private fun intAt(b: ByteArray, at: Int): Int =
        (b[at].toInt() and 0xff) or ((b[at + 1].toInt() and 0xff) shl 8) or
            ((b[at + 2].toInt() and 0xff) shl 16) or ((b[at + 3].toInt() and 0xff) shl 24)

    /** الشهادة المتوقعة: نسخة الـCI ليها مفتاح مؤقت وبصمته محقونة وقت البناء؛ غير كده توقيع الإصدار.
     *  2026-12-13 (خطأ كومبايل من رن 0743b194): الاسم الصح هو [SignatureGuard] مش `Security` — ده الكائن
     *  اللي بيتحقق من التوقيع وقت التشغيل (actual/certOf/decide/verify)، والثابت جوّاه
     *  (Security.kt:123) هو نفسه [CertPolicy.EXPECTED_CERT_SHA256] حرف بحرف: مصدر واحد مش نسختين. */
    fun expectedCert(ctx: Context): String =
        if (BuildConfig.CI_CERT_SHA.isNotEmpty()) BuildConfig.CI_CERT_SHA else SignatureGuard.EXPECTED_CERT_SHA256

    /** ملف الـAPK المركّب على الجهاز. `null` لو مش مقروء (مسار غايب أو ملف فاضي). */
    fun sourceApk(ctx: Context): File? {
        val f = try {
            File(ctx.applicationInfo.sourceDir)
        } catch (e: Throwable) {
            null
        }
        return if (f != null && f.isFile && f.length() > 0L) f else null
    }

    /** كل الحقائق اللي الزرار بيبني عليها قراره. `hash = false` للعرض السريع (بلا بصمة). */
    fun facts(ctx: Context, hash: Boolean = false): ApkFacts {
        val ai = ctx.applicationInfo
        val f = sourceApk(ctx) ?: return ApkFacts()
        val bytes = Guard.safe("apk-share-len", 0L) { f.length() }
        val sha = if (hash && bytes > 0L) Guard.safe("apk-share-sha", "") { sha256OfFile(f) } else ""
        val cert = Guard.safe("apk-share-cert", null as String?) { signingCertSha(ctx) }
        val v2 = Guard.safe("apk-share-v2", false) { hasV2V3Signature(f) }
        return ApkFacts(f.path, bytes, sha, ai.splitSourceDirs?.size ?: 0, cert, v2)
    }

    /** القرار الجاهز للشاشة: الحقائق + الحكم. */
    fun check(ctx: Context): Pair<ApkFacts, ApkDecision> {
        val f = facts(ctx)
        val d = decide(f, expectedCert(ctx))
        ErrLog.log(
            "APKSHARE",
            "check block=" + d.block.name + " bytes=" + f.bytes + " v2v3=" + f.hasV2V3 + " splits=" + f.splitCount,
        )
        return f to d
    }

    /** بصمة الشهادة اللي الملف موقّع بيها. `null` = مش مقيس (مش «سليم»). */
    private fun signingCertSha(ctx: Context): String? {
        val pm = ctx.packageManager
        val info = pm.getPackageArchiveInfo(ctx.applicationInfo.sourceDir, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: return null
        val si = info.signingInfo ?: return null
        val signers = si.apkContentsSigners ?: return null
        if (signers.size != 1) return null
        return sha256Hex(signers[0].toByteArray())
    }

    /** Uri الملف من المزوّد. المسار هو اللي بيوصل للمستقبِل كاسم ملف، فلازم ينتهي بـ`.apk`. */
    fun uriOf(ctx: Context, name: String = fileName()): Uri =
        Uri.Builder().scheme("content").authority(ctx.packageName + AUTHORITY_SUFFIX).appendPath(name).build()

    /**
     * المرحلة التقيلة: القياس والقرار. مفيش نسخ للملف — القراءة بتحصل وقت ما المستقبل يطلبها.
     * بتتنفّذ على خيط خلفي عند اللي بينادي (البصمة بتقرا الملف كله لما `hash = true`).
     */
    fun prepare(ctx: Context): Prep {
        val f = facts(ctx, hash = true)
        val d = decide(f, expectedCert(ctx))
        if (!d.shareable) return Prep.Fail(d.line)
        return Prep.Ok(uriOf(ctx), f.bytes)
    }

    /**
     * الـIntent نفسه — دالة نقية بلا Context عشان تتقاس على JVM: النوع، والملف، والإذن.
     *
     * `clipData` مش تزيين: تليجرام وبعض مستقبلين أندرويد ١١+ بيقروا الـUri من الـclip مش من الـextra،
     * ومن غيرها بيوصلهم ملف مش مقروء (أو رسالة فاضية).
     */
    fun sendIntent(uri: Uri, name: String = fileName()): Intent = Intent(Intent.ACTION_SEND).apply {
        type = MIME
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TITLE, name)
        clipData = ClipData.newRawUri(name, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** المرحلة الخفيفة: قائمة مشاركة النظام. بترجّع `null` لو نجحت، أو سطر عربي بالسبب. */
    fun open(ctx: Context, uri: Uri, name: String = fileName()): String? = try {
        ctx.startActivity(
            Intent.createChooser(sendIntent(uri, name), ApkShareTexts.CHOOSER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        null
    } catch (e: Throwable) {
        ErrLog.log("APKSHARE", "no receiver: " + e.javaClass.simpleName)
        ApkShareTexts.NO_RECEIVER
    }

    /**
     * المسار البديل: نسخة في التنزيلات بـSAF لما مفيش قناة قبلت الملف.
     * النسخ بتدفّق، والبصمة بتتحسب وهو بينسخ، وبعد الخلاص بتتقارن ببصمة الأصل: مش مطابقة ⇒ النسخة
     * بتتشال والسطر بيقول السبب. مفيش نسخة ناقصة بتفضل على الجهاز.
     */
    fun saveCopy(ctx: Context, target: Uri, source: File, sourceSha: String): Boolean {
        var written = false
        val sha = try {
            val md = MessageDigest.getInstance("SHA-256")
            ctx.contentResolver.openOutputStream(target)?.use { out ->
                source.inputStream().use { ins ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        md.update(buf, 0, n)
                    }
                }
                out.flush()
                written = true
            } ?: return false
            hexOf(md.digest())
        } catch (e: Throwable) {
            ErrLog.log("APKSHARE", "save failed: " + e.javaClass.simpleName)
            return false
        }
        if (!written) return false
        if (sourceSha.isNotEmpty() && !sha.equals(sourceSha, ignoreCase = true)) {
            Guard.safe("apk-share-delete", Unit) {
                android.provider.DocumentsContract.deleteDocument(ctx.contentResolver, target)
            }
            ErrLog.log("APKSHARE", "saved copy mismatch: " + shortPrint(sha))
            return false
        }
        ErrLog.log("APKSHARE", "saved copy ok sha=" + shortPrint(sha))
        return true
    }

    /** يفتح ملف التسطيب المحفوظ في مثبّت أندرويد مباشرة. */
    fun install(ctx: Context, uri: Uri): Boolean = try {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, MIME)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    } catch (e: Throwable) {
        ErrLog.log("APKSHARE", "install open failed: " + e.javaClass.simpleName)
        false
    }
}

/**
 * المزوّد اللي بيدي الملف للمستقبِل من القرص مباشرة.
 * `exported=false` + `grantUriPermissions=true` في المانيفست: مفيش وصول دائم لأي تطبيق، والgrant بيمشي
 * مع الـintent بس. `openFile` بيفتح `ParcelFileDescriptor` على ملف البرنامج المثبَّت — صفر نسخ وصفر رام.
 */
class ApkProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = ApkShare.MIME

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("apk provider is read-only: " + mode)
        val ctx = context ?: throw FileNotFoundException("no context")
        val f = File(ctx.applicationInfo.sourceDir ?: "")
        if (!f.isFile) throw FileNotFoundException("apk missing: " + f.path)
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val ctx = context ?: return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME), 0)
        val f = File(ctx.applicationInfo.sourceDir ?: "")
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val c = MatrixCursor(cols, 1)
        val row = c.newRow()
        for (col in cols) when (col) {
            OpenableColumns.DISPLAY_NAME ->
                row.add(uri.lastPathSegment ?: ApkShare.fileName())
            OpenableColumns.SIZE -> row.add(if (f.isFile) f.length() else 0L)
            else -> row.add(null)
        }
        return c
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("apk provider is read-only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("apk provider is read-only")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("apk provider is read-only")
}
