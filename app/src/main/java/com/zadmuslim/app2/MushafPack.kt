/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import zpk.ZpkReader
import java.io.File
import java.security.MessageDigest

/**
 * حزمة صفحات مصحف المدينة الملوّن (٦٠٤ صفحة WebP) — ملف واحد **برّه الـAPK**،
 * المستخدم بيستوردها مرة واحدة من ملف على الجهاز.
 *
 * الصيغة: ZPK1 v2 (غير مشفّرة)، فمحتاجة مفتاح: `ZpkReader.open(file, cacheBudget)` بس.
 * الحجم والبصمة تحت مقيسين على الملف النهائي؛ الاستيراد بيرفض أي ملف مايطابقهمش.
 */
object MushafPack {
    /** اسم الملف جوّه مجلد التطبيق. */
    const val FILE_NAME = "mushaf_pages.pack"

    /** 2026-12-11: نفس الحزمة لو البناء شحنها جوّه الأصول (`assets/mushaf_pages.pack`). */
    const val ASSET_NAME = "mushaf_pages.pack"

    /** فحص الحزمة المدمجة مرة واحدة للعملية: ٥٧ ميجا مش بتتهاش كل ما شاشة تفتح. */
    @Volatile private var bundledVerdict: Boolean? = null

    /** المسار الثابت لكل صفحة جوّه الباك — نفس الأسماء اللي اتبنى بيها الباك. */
    fun pagePath(page: Int): String = "mushaf/" + page.toString().padStart(3, '0') + ".webp"

    const val PAGES = 604
    const val EXPECTED_BYTES = 73_696_975L
    /** أقصى بايتات تتنسخ قبل الرفض: بايت زيادة عن المتوقع = مرفوض، والباقي ما بينسخش. */
    const val MAX_COPY_BYTES = EXPECTED_BYTES + 1
    const val EXPECTED_SHA256 =
        "a2d3bbb80a64e76b4a2f64ff6c4ffdbc33e5fbd1ebb8d6b440b172894212ad1a"

    fun file(ctx: Context): File = File(ctx.filesDir, FILE_NAME)

    /** الباك موجود وبالحجم الصح. البصمة بتتحقق وقت الاستيراد مش كل فتح (٧٣٫٧ ميجا كل مرة مش مقبول). */
    fun installed(ctx: Context): Boolean = file(ctx).let { it.isFile && it.length() == EXPECTED_BYTES }

    /**
     * 2026-12-11 (V4): حالة الحزمة على الجهاز — مش «الملف موجود؟» بس.
     * الشاشة بتعرض لكل حالة رسالة مصرية وزرار؛ و«موجود» ≠ «شغال».
     */
    sealed interface State {
        /** مفيش ملف مستورد أصلًا. */
        object Missing : State
        /** فيه ملف بالاسم بس مرفوض، والسبب جاهز للعرض. */
        class Rejected(val reason: String) : State
        /** الملف موجود، وبيفتح كـZPK، وفيه الصفحة الأولى والأخيرة. */
        object Ready : State
    }

    /**
     * 2026-12-11: الحزمة مدمجة مع التطبيق؟ الحجم **والبصمة** بنفس صرامة الاستيراد — «موجود» ≠ «سليم».
     * النتيجة بتتخزن للعملية كلها: ٥٧ ميجا هاش مش بيتكرر مع كل فتح شاشة.
     */
    fun bundled(ctx: Context): Boolean = bundledVerdict ?: synchronized(this) {
        bundledVerdict ?: run {
            val v = runCatching {
                val len = ctx.assets.openFd(ASSET_NAME).use { it.length }
                len == EXPECTED_BYTES && sha256(ctx.assets.open(ASSET_NAME)).equals(EXPECTED_SHA256, ignoreCase = true)
            }.getOrDefault(false)
            bundledVerdict = v
            v
        }
    }

    /**
     * 2026-12-11: الملف المحلي الصالح — إما المستورد، أو نسخة من الحزمة المدمجة بتتستخرج مرة واحدة.
     * `ZpkReader` بيقرا من ملف، فالمدمجة لازم تنزل لـ`filesDir` قبل الفتح. الاستخراج بنفس الحاجز
     * (`copyCapped`) ونفس التحقق (الحجم بعد النسخ) — والنسخة المدمجة اتفحصت بالبصمة في [bundled].
     */
    fun ensureLocal(ctx: Context): File? {
        val f = file(ctx)
        if (f.isFile && f.length() == EXPECTED_BYTES) return f
        if (!bundled(ctx)) return null
        val tmp = File(ctx.filesDir, FILE_NAME + ".incoming")
        val copied = runCatching {
            if (tmp.exists()) tmp.delete()
            ctx.assets.open(ASSET_NAME).use { i -> tmp.outputStream().use { o -> copyCapped(i, o) } }
        }.getOrNull() ?: return null
        if (copied > MAX_COPY_BYTES || tmp.length() != EXPECTED_BYTES) { tmp.delete(); return null }
        if (!installFile(tmp, f)) { tmp.delete(); return null }
        return f
    }

    /**
     * سطر حالة رخيص للـprobe وللشاشة: بيفحص وجود الملف وحجمه بس (stat، بلا فتح وبلا هاش).
     * null = مفيش ملف مستورد. السبب الكامل بيتحسب في [state] لما الشاشة تتفتح.
     */
    fun statusLine(ctx: Context): String? {
        val f = file(ctx)
        if (!f.isFile) return if (bundled(ctx)) "الحزمة مدمجة مع التطبيق" else null
        if (f.length() != EXPECTED_BYTES) return "الحزمة مرفوضة: حجمها " +
            ar("%,d".format(java.util.Locale.US, f.length())) + " بايت بدل " + ar("%,d".format(java.util.Locale.US, EXPECTED_BYTES))
        return "الحزمة مستوردة"
    }

    /** يقرا الحالة فعليًا: الحجم، ثم فتح الباك، ثم وجود الصفحتين الطرفيتين. */
    fun state(ctx: Context): State {
        // 2026-12-11: المدمجة بتتستخرج هنا مرة واحدة، وبعدها كل حاجة زي المستوردة بالحرف.
        val f = ensureLocal(ctx) ?: file(ctx)
        if (!f.isFile) return State.Missing
        if (f.length() != EXPECTED_BYTES) {
            return State.Rejected(
                "حجمه " + ar("%,d".format(java.util.Locale.US, f.length())) +
                    " بايت، والمطلوب " + ar("%,d".format(java.util.Locale.US, EXPECTED_BYTES)) + " بايت"
            )
        }
        val r = open(ctx) ?: return State.Rejected("مش باك ZPK سليم")
        r.use { z ->
            if (!z.has(pagePath(1)) || !z.has(pagePath(PAGES))) {
                return State.Rejected("مش فيه الصفحات من ١ لـ" + ar(PAGES))
            }
        }
        return State.Ready
    }

    /** نفس البصمة بس من مجرى — الحزمة المدمجة مش ملف على القرص. */
    fun sha256(input: java.io.InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        input.use { ins ->
            val buf = ByteArray(1 shl 20)
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins ->
            val buf = ByteArray(1 shl 20)
            while (true) {
                val n = ins.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** يفتح الباك للقراءة، أو null لو مش موجود/تالف — الشاشة بتعرض نص بديل بدل ما تقع. */
    fun open(ctx: Context): ZpkReader? = readBarrier {
        val f = ensureLocal(ctx) ?: return@readBarrier null
        runCatching { ZpkReader.open(f, 8L shl 20) }.getOrNull()
    }

    /**
     * استيراد: ينسخ الملف المختار لمجلد التطبيق، ويتأكد من الحجم والبصمة **قبل** ما يقبله.
     * النسخ لمكان مؤقت الأول، والقبول rename ذرّي — فمفيش باك نصف منسوخ بيلزم التطبيق.
     */
    suspend fun import(ctx: Context, uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = ctx.filesDir
            val tmp = File(dir, FILE_NAME + ".incoming")
            if (tmp.exists()) tmp.delete()
            val ins = ctx.contentResolver.openInputStream(uri)
                ?: error("مش قادر أفتح الملف اللي اخترته")
            // حاجز النسخ: السقف بيتطبّق على البايتات وهي بتتنسخ، مش بعد ما الملف كله ياخد مساحة القرص.
            val copied = ins.use { input -> tmp.outputStream().use { out -> copyCapped(input, out) } }
            if (copied > MAX_COPY_BYTES) {
                tmp.delete()
                error("الملف أكبر من الحد المسموح (أكثر من " +
                    ar("%,d".format(java.util.Locale.US, MAX_COPY_BYTES)) + " بايت)")
            }
            val size = tmp.length()
            if (size != EXPECTED_BYTES) {
                tmp.delete()
                error("حجم الملف ${size} بايت، والمتوقع $EXPECTED_BYTES")
            }
            val digest = sha256(tmp)
            if (!digest.equals(EXPECTED_SHA256, ignoreCase = true)) {
                tmp.delete()
                error("بصمة الملف مش مطابقة")
            }
            // فتح تجريبي قبل القبول: باك سليم البصمة بس مش مقروء = مرفوض.
            val probe = runCatching { ZpkReader.open(tmp, 1L shl 20) }
            val ok = probe.getOrNull()
            if (ok == null) {
                tmp.delete()
                error("الملف مش باك ZPK سليم")
            }
            ok.use { r ->
                val first = pagePath(1)
                if (!r.has(first) || !r.has(pagePath(PAGES))) {
                    tmp.delete()
                    error("الباك مش فيه صفحات ١..$PAGES")
                }
            }
            val dest = File(dir, FILE_NAME)
            if (!installFile(tmp, dest)) error("مش قادر أثبّت الملف في مجلد التطبيق")
            dest
        }
    }

    /**
     * 2026-12-11 (red team #5): install used to delete the old pack before the rename.
     * 2026-12-11 (red team #9): **حاجز النسخ**. الحاجز على حاجتين:
     *  (أ) سقف بايتات على النسخ نفسه — [copyCapped] بيوقّف عند [MAX_COPY_BYTES] بدل ما ينسخ ملف ١٠ جيجا
     *      على القرص وبعدين يرفضه بالحجم.
     *  (ب) قفل قراءة/كتابة حول التبديل: القارئ اللي بيدخل [readBarrier] مش بيشوف لحظة يكون فيها الملف غايب.
     *      والتبديل نفسه `ATOMIC_MOVE` (rename واحد بيستبدل الهدف) فمفيش نافذة «مفيش ملف».
     */
    internal fun installFile(tmp: File, dest: File, expectedBytes: Long = EXPECTED_BYTES): Boolean {
        if (!tmp.isFile || tmp.length() != expectedBytes) return false
        swap.writeLock().lock()
        try {
            return try {
                java.nio.file.Files.move(
                    tmp.toPath(), dest.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
                )
                true
            } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
                val prev = File(dest.parentFile, dest.name + ".prev")
                if (prev.exists()) prev.delete()
                val hadOld = dest.exists()
                if (hadOld && !dest.renameTo(prev)) return false
                if (!tmp.renameTo(dest)) {
                    if (hadOld) prev.renameTo(dest)
                    return false
                }
                if (prev.exists()) prev.delete()
                true
            }
        } finally {
            swap.writeLock().unlock()
        }
    }

    /** قفل التبديل: كتابة واحدة، قراءات كتير. أي قارئ بيدخل من هنا مش بيشوف نصّ-تبديل. */
    private val swap = java.util.concurrent.locks.ReentrantReadWriteLock()

    /** يقرا جوه حاجز القراءة (مش بيتقطع في نص تبديل). */
    internal fun <T> readBarrier(f: () -> T): T {
        swap.readLock().lock()
        try {
            return f()
        } finally {
            swap.readLock().unlock()
        }
    }

    /** نسخ بسقف: بيرجع العدد المنسوخ، وبيوقف أول ما يعدّي السقف (والمنادي بيمسح المؤقت). */
    internal fun copyCapped(input: java.io.InputStream, out: java.io.OutputStream, max: Long = MAX_COPY_BYTES): Long {
        val buf = ByteArray(1 shl 20)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            if (total + n > max) return total + n
            out.write(buf, 0, n)
            total += n
        }
        return total
    }

    fun remove(ctx: Context): Boolean {
        File(ctx.filesDir, FILE_NAME + ".prev").delete()
        return file(ctx).let { it.exists() && it.delete() }
    }
}

/** مصدر صفحات بيقرا من الباك المفتوح. الصفحة التالفة بترجع null والشاشة بتعرض نص بديل. */
class PackPageSource(private val reader: ZpkReader) : MushafPageSource {
    override val pageCount: Int = MushafPack.PAGES

    private val window = object : LinkedHashMap<Int, ByteArray>(4, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Int, ByteArray>?): Boolean = size > 3
    }

    @Synchronized
    override fun pageBytes(page: Int): ByteArray? {
        window[page]?.let { return it }
        val b = runCatching { reader.readAll(MushafPack.pagePath(page)) }.getOrNull() ?: return null
        window[page] = b
        return b
    }

    /** 2026-12-11 (red team #4): ZpkReader holds a FileChannel. */
    override fun close() { runCatching { reader.close() } }
}
