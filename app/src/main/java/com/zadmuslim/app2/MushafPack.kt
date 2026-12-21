/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.zadmuslim.content.Entry
import com.zadmuslim.content.Manifest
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

    /** مانيفست الحزمة: مولَّد من بايتاتها (`tools/mushaf_manifest.py`) وبوابة G126 بتمنع انحرافه. */
    const val MANIFEST_ASSET = "content_manifest.txt"

    /** سجل الإصلاح على الجهاز: مدخل · نوع العطل · اللي اتعمل · النتيجة. */
    const val REPAIR_LOG = "mushaf_repair.log"

    /** فحص الحزمة المدمجة مرة واحدة للعملية: ٥٧ ميجا مش بتتهاش كل ما شاشة تفتح. */
    @Volatile private var bundledVerdict: Boolean? = null

    /** المسار الثابت لكل صفحة جوّه الباك — نفس الأسماء اللي اتبنى بيها الباك. */
    fun pagePath(page: Int): String = "mushaf/" + page.toString().padStart(3, '0') + ".webp"

    const val PAGES = 604
    const val EXPECTED_BYTES = 44_495_963L
    /** أقصى بايتات تتنسخ قبل الرفض: بايت زيادة عن المتوقع = مرفوض، والباقي ما بينسخش. */
    const val MAX_COPY_BYTES = EXPECTED_BYTES + 1
    /** طول رأس ZPK (نفس ZpkReader.HEADER). */
    internal const val HEADER_BYTES = 40

    const val EXPECTED_SHA256 =
        "2a9feae29aceb1b166482660474ab79c9fb5f20e3941bf26cb34bde6af0405b8"

    fun file(ctx: Context): File = File(ctx.filesDir, FILE_NAME)

    /**
     * 2026-12-11 (AAD/الحجم مش دليل): «مثبَّت» = الحجم **والبصمة**. قبل كده كان الحجم لوحده،
     * وملف ٦٣ ميجا أصفار كان بيعدّي. الكلفة مش على المستخدم: الدالة مش في أي مسار واجهة،
     * والنتيجة متخزّنة بالبصمة (طول + آخر تعديل) فالهاش بيتحسب مرة واحدة لكل ملف.
     */
    fun installed(ctx: Context): Boolean = verified(ctx)

    /** فحص رخيص للرأس (٤٠ بايت، بلا هاش): التوقيع + الإصدار + CRC الرأس + اتساق العدّادات. */
    internal fun headerOk(f: File): Boolean = runCatching {
        if (!f.isFile || f.length() < HEADER_BYTES + 4) return false
        val hb = ByteArray(HEADER_BYTES)
        f.inputStream().use { ins -> var got = 0; while (got < HEADER_BYTES) { val n = ins.read(hb, got, HEADER_BYTES - got); if (n <= 0) return false; got += n } }
        val h = java.nio.ByteBuffer.wrap(hb).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        if (h.getInt(0) != 0x314B505A) return false                       // "ZPK1"
        val v = h.getInt(4); if (v != 2 && v != 3) return false
        val cs = h.getInt(8).toLong() and 0xffffffffL
        val cc = h.getInt(12).toLong() and 0xffffffffL
        val fc = h.getInt(16).toLong() and 0xffffffffL
        val total = h.getLong(28)
        if (cs < 4096 || cs > (16 shl 20)) return false
        if (total <= 0 || total > Int.MAX_VALUE.toLong()) return false
        if (cc != (total + cs - 1) / cs) return false
        if (fc < PAGES.toLong()) return false
        java.util.zip.CRC32().apply { update(hb, 0, HEADER_BYTES - 4) }.value.toInt() == h.getInt(HEADER_BYTES - 4)
    }.getOrElse { e ->
        // 2026-12-14: «الرأس مش سليم» و«الملف مش مقروء» حاجتين مختلفتين — السبب يتسجّل، والنتيجة تفضل fail-closed.
        ErrLog.log("MUSHAF", "header read failed: " + e.javaClass.simpleName)
        false
    }

    /** بصمة الملف المستورد، مخزّنة بمفتاح (الطول + آخر تعديل) عشان ما تتكررش مع كل رسمة. */
    @Volatile private var hashStamp: String? = null
    @Volatile private var hashVerdict: Boolean = false

    internal fun verified(ctx: Context): Boolean {
        val f = file(ctx)
        if (!f.isFile || f.length() != EXPECTED_BYTES) return false
        val stamp = f.length().toString() + ":" + f.lastModified()
        if (stamp == hashStamp) return hashVerdict
        val ok = try {
            sha256(f.inputStream()).equals(EXPECTED_SHA256, ignoreCase = true)
        } catch (e: Throwable) {
            // تعذّر حساب البصمة = «مش متحقق» (اتجاه آمن)، بس السبب بيتسجّل بدل ما يبان «الملف غلط».
            // 2026-12-14: ومش بيتخزّن. قبل كده خطأ قراءة عابر كان بيتحفظ كحكم «تالف» للعملية كلها،
            // فالتطبيق يطلب استيراد من المستخدم على حزمة سليمة لحد ما الملف يتغيّر.
            ErrLog.log("MUSHAF", "verify sha of pack failed: " + e.javaClass.simpleName)
            return false
        }
        hashStamp = stamp; hashVerdict = ok
        return ok
    }

    /**
     * 2026-12-11 (V4): حالة الحزمة على الجهاز — مش «الملف موجود؟» بس.
     * الشاشة بتعرض لكل حالة رسالة مصرية وزرار؛ و«موجود» ≠ «شغال».
     */
    /** سطر من سجل الإصلاح: المدخل · نوع العطل · اللي اتعمل · النتيجة. */
    data class RepairLine(val entry: String, val fault: String, val action: String, val result: String)

    /** آخر محاولات الإصلاح في هذه العملية — الشاشة بتعرضها، والسجل على القرص بيحتفظ بيها. */
    @Volatile var lastRepair: List<RepairLine> = emptyList()
        private set

    sealed interface State {
        /** مفيش ملف مستورد أصلًا. */
        object Missing : State
        /** فيه ملف بالاسم بس مرفوض، والسبب جاهز للعرض. */
        class Rejected(val reason: String) : State
        /** الملف موجود، وبصمته مطابقة للحزمة المعتمدة، وكل الـ٦٠٤ صفحة اتفكّت. */
        object Ready : State
        /**
         * 2026-12-11 (red team #3): الحالة بتتحسب على `Dispatchers.IO`، فالشاشة بتبدأ من هنا.
         * «بيفحص» حالة معلنة، مش `Missing` كدبة لحد ما الفحص يخلص.
         */
        object Checking : State
        /**
         * 2026-12-11 (أمر المالك: «الإصلاح الذاتي مش رسالة خطأ»): المدخل تلف **والإصلاح فشل**.
         * `attempts` هي محاولات الطبقة بالترتيب — الشاشة بتعرضها مع زرار «أصلح» يعيد المحاولة.
         */
        class Broken(val reason: String, val attempts: List<RepairLine>) : State
    }

    /**
     * 2026-12-11: الحزمة مدمجة مع التطبيق؟ الحجم **والبصمة** بنفس صرامة الاستيراد — «موجود» ≠ «سليم».
     * النتيجة بتتخزن للعملية كلها: ٥٧ ميجا هاش مش بيتكرر مع كل فتح شاشة.
     */
    fun bundled(ctx: Context): Boolean {
        bundledVerdict?.let { return it }
        synchronized(this) {
            bundledVerdict?.let { return it }
            val v = try {
                val len = ctx.assets.openFd(ASSET_NAME).use { it.length }
                len == EXPECTED_BYTES && sha256(AssetIo.open(ctx, ASSET_NAME)).equals(EXPECTED_SHA256, ignoreCase = true)
            } catch (e: Throwable) {
                // فشل الفتح من الـAPK كان بيبان «الحزمة مش مدمجة» ⇒ التطبيق يطلب استيراد من المستخدم بلا سبب.
                // 2026-12-14: ومش بيتخزّن. قبل كده كان بيتحفظ كحكم «مش مدمجة» للعملية كلها،
                // فحزمة مدمجة مع التطبيق تفضل مرفوضة لحد إعادة التشغيل — نفس عيب verified() القديم.
                ErrLog.log("MUSHAF", "bundled probe failed: " + e.javaClass.simpleName)
                return false
            }
            bundledVerdict = v
        }
        return bundledVerdict == true
    }

    /**
     * 2026-12-11 (V129): الباك المدمج بيتفتح من الـAPK **في مكانه** — صفر نسخ لـ`filesDir`.
     *
     * `ZpkReader` بياخد `FileChannel` + الطول + الإزاحة (`zpk/ZpkReader.kt:34`)، مش مسار ملف، و`Packs.openAsset`
     * بيفتح التلات باكات التانية من الأصول بنفس الطريقة (`Packs.kt:311-317`). الكومنت اللي كان هنا
     * («`ZpkReader` بيقرا من ملف، فالمدمجة لازم تنزل لـfilesDir») كان غلط، والنسخة كانت بتكلّف المستخدم
     * 44,495,963 بايت زيادة على القرص. البايتات دي متجرّدة (noCompress "pack" في `app/build.gradle.kts:390`)،
     * فـ`openFd` بيرجّع واصف جوّه الـAPK — والبصمة اتأكدت على الستريم في [bundled] قبل أي فتح.
     */
    /** سبب آخر فشل في فتح الحزمة المدمجة — بيتبني عليه نص الحالة اللي المستخدم بيشوفه. */
    @Volatile var lastOpenBundledFault: String? = null
        private set

    internal fun openBundled(ctx: Context, cacheBudget: Long = 8L shl 20): ZpkReader? = try {
        val afd = ctx.assets.openFd(ASSET_NAME)
        try {
            val ch = android.os.ParcelFileDescriptor.AutoCloseInputStream(
                android.os.ParcelFileDescriptor.dup(afd.fileDescriptor)
            ).channel
            ZpkReader(ch, afd.declaredLength, cacheBudget, afd.startOffset)
        } finally {
            afd.close()
        }
    } catch (e: Throwable) {
        // الرسالة اللي بيشوفها المستخدم «الحزمة المدمجة مش مقروءة» — والسبب الحقيقي بيتسجّل هنا.
        // 2026-12-14: وبقى بيوصل لنص الحالة كمان، مش السجل بس.
        lastOpenBundledFault = "MUSHAF_BUNDLED_OPEN: " + e.javaClass.simpleName
        ErrLog.log("MUSHAF", "openBundled failed: " + e.javaClass.simpleName)
        null
    }

    /** فحص مدخلات الحزمة المدمجة — مرة واحدة للعملية، زي `scanDone` للملف المستورد. */
    @Volatile private var bundledScanDone = false
    @Volatile private var bundledScanBad: MushafScan.Bad? = null

    /** فحص كل مدخلات الحزمة المدمجة على قارئ مؤقت (الـAPK مش ملف على القرص). `null` = سليمة. */
    private fun scanBundled(ctx: Context, entries: List<Entry>, cacheBudget: Long): MushafScan.Bad? {
        val probe = openBundled(ctx, cacheBudget)
            ?: return MushafScan.Bad(FILE_NAME, MushafScan.Fault.DECODE, "الحزمة المدمجة مش مقروءة")
        // فشل الفحص نفسه (استثناء) مش «سليمة»: `getOrNull` كانت بترجّع null = صفر عيوب = شهادة سلامة كدب.
        val bad = try {
            MushafScan.firstBad(probe, entries)
        } catch (e: Throwable) {
            ErrLog.log("MUSHAF", "bundled scan failed: " + e.javaClass.simpleName)
            MushafScan.Bad(FILE_NAME, MushafScan.Fault.DECODE, "فحص الحزمة المدمجة فشل: " + e.javaClass.simpleName)
        }
        runCatching { probe.close() }.onFailure { ErrLog.log("MUSHAF", "probe close failed: " + it.javaClass.simpleName) }
        return bad
    }

    /**
     * سطر حالة رخيص للـprobe وللشاشة: بيفحص وجود الملف وحجمه بس (stat، بلا فتح وبلا هاش).
     * null = مفيش ملف مستورد. السبب الكامل بيتحسب في [state] لما الشاشة تتفتح.
     */
    fun statusLine(ctx: Context): String? {
        val f = file(ctx)
        // 2026-12-11 (أمر المالك): مفيش حالة في الواجهة من غير رقم الصفحات — الرقم دليل إن الحزمة كاملة.
        val pages = ar(PAGES) + " صفحة"
        if (!f.isFile) return if (bundled(ctx)) "الحزمة مدمجة مع التطبيق — " + pages
            else "الحزمة مش موجودة — " + pages + " مش متاحة"
        if (f.length() != EXPECTED_BYTES) return "الحزمة مرفوضة: حجمها " +
            ar("%,d".format(java.util.Locale.US, f.length())) + " بايت بدل " + ar("%,d".format(java.util.Locale.US, EXPECTED_BYTES)) +
            " — " + pages + " مش مقروءة"
        // «مستوردة» ما تتقالش غير لما البصمة تطابق. الأصفار بتفشل في أول ٤ بايت من غير هاش.
        if (!headerOk(f)) return "الحزمة موجودة بس مش متأكدين منها — دوس استيراد (" + pages + ")"
        if (verified(ctx)) return "الحزمة مستوردة — " + pages
        return "الحزمة موجودة بس مش متأكدين منها — دوس استيراد (" + pages + ")"
    }

    /** آخر خيط اشتغل فيه الفحص — للتشخيص وللتست: لازم ما يكونش خيط الواجهة. */
    @Volatile var lastCheckThread: String? = null
        private set

    /** مدخلات `mushaf/…` من المانيفست المشحون — ٦٠٤ مدخلًا ببصمة لكل واحد. */
    @Volatile private var mushafEntries: List<Entry>? = null

    /** نتيجة فحص المدخلات، مخزّنة بمفتاح (الطول + آخر تعديل): الفحص بيتعمل مرة واحدة لكل ملف. */
    @Volatile private var scanStamp: String? = null
    @Volatile private var scanDone = false
    @Volatile private var scanBad: MushafScan.Bad? = null

    private fun sizeReason(got: Long): String =
        "حجمه " + ar("%,d".format(java.util.Locale.US, got)) + " بايت، والمطلوب " +
            ar("%,d".format(java.util.Locale.US, EXPECTED_BYTES)) + " بايت"

    /**
     * مانيفست الحزمة المشحون: كل مدخل تحت `mushaf/` ببصمته (٦٠٤ مدخلًا). مقروء من `content_manifest.txt`
     * اللي البناء بيولّده من الشجرة المرجعية — مفيش بصمة مكتوبة بالإيد هنا.
     */
    /**
     * 2026-12-11 (red team #1 · أمر المالك): الفحص الكامل **لكل مدخل** — الوجود + الفك + CRC الشانك والمدخل،
     * مش الصفحتين الطرفيتين. `null` = الحزمة سليمة. النتيجة متخزّنة، فالكلفة مرة واحدة لكل ملف.
     */
    internal fun manifest(ctx: Context): List<Entry> = mushafEntries ?: synchronized(this) {
        mushafEntries ?: run {
            // مانيفست مش مقروء ⇒ صفر مدخل ⇒ `firstBad` على صفر مدخل = «صفر عيوب» = شهادة سلامة كدب.
            val mine = try {
                AssetIo.open(ctx, MANIFEST_ASSET).use { i ->
                    Manifest.parse(i.readBytes().toString(Charsets.UTF_8))
                }
            } catch (e: Throwable) {
                ErrLog.log("MUSHAF", "manifest unreadable: " + e.javaClass.simpleName)
                emptyList()
            }.filter { it.path.startsWith("mushaf/") }
            // 2026-12-14: قراءة فاشلة ما تتخزّنش. صفر مدخل متخزّن كان بيخلّي كل فحص لاحق
            // يقول «مانيفست الحزمة مش في التطبيق» على حزمة سليمة، لحد إعادة تشغيل التطبيق.
            if (mine.isNotEmpty()) mushafEntries = mine
            mine
        }
    }

    internal fun deepScan(ctx: Context, f: File): MushafScan.Bad? {
        val stamp = f.length().toString() + ":" + f.lastModified()
        synchronized(this) { if (scanDone && stamp == scanStamp) return scanBad }
        val bad = scanBad(f, manifest(ctx))
        // 2026-12-14: حكم DECODE = «مقدرناش نقرا»، وهو الحكم اللي ممكن يكون عابرًا. تخزينه كان بيخلّي
        // فشل قراءة واحد يتحوّل لـ«الحزمة تالفة» لحد ما الملف يتغيّر. أحكام المحتوى (MISSING/SIZE/CRC)
        // حاسمة وبتتخزّن عادي، فالفحص الكامل مايتكررش على حزمة تالفة فعلًا.
        if (bad?.fault != MushafScan.Fault.DECODE) synchronized(this) { scanStamp = stamp; scanBad = bad; scanDone = true }
        return bad
    }

    private fun scanBad(f: File, entries: List<Entry>): MushafScan.Bad? {
        if (entries.isEmpty()) return MushafScan.Bad(FILE_NAME, MushafScan.Fault.MISSING, "مانيفست الحزمة مش في التطبيق")
        val r = runCatching { ZpkReader.open(f, 8L shl 20) }.getOrElse { e ->
            // 2026-12-14: الحكم بيوصل للشاشة، والسبب بيتسجّل كمان — الاتنين مش بديلين لبعض.
            ErrLog.log("MUSHAF", "scan open failed: " + e.javaClass.simpleName)
            return MushafScan.Bad(FILE_NAME, MushafScan.Fault.DECODE, e.javaClass.simpleName)
        }
        return r.use { z -> MushafScan.firstBad(z, entries) }
    }

    /** استيراد ناجح = الملف اتفكّ كله فوق؛ بنخزّن الحكم عشان الشاشة ما تدفعش تمن الفحص تاني. */
    private fun seedClean(f: File) {
        synchronized(this) {
            scanStamp = f.length().toString() + ":" + f.lastModified()
            scanBad = null
            scanDone = true
        }
    }

    /**
     * 2026-12-11 (red team #1 + #3 + #4): الحالة والقارئ في خطوة واحدة على `Dispatchers.IO`:
     * الحجم، ثم البصمة (sha256 للحزمة المعتمدة)، ثم فك **كل** الصفحات، وبعد كده **فتح واحد** للقارئ اللي
     * بيترجّع. قبل كده الحالة كانت بتتحسب جوّه الـcomposition على المين ثريد (ونسخ الباك المدمج ٤٢٫٤ م.ب كان
     * بيحصل هناك)، وكانت بتفتح الباك مرتين — مرة في `state` ومرة في `open` — وتقرا صفحتين بس.
     */
    suspend fun openReady(ctx: Context, cacheBudget: Long = 8L shl 20): Pair<State, ZpkReader?> =
        withContext(Dispatchers.IO) {
            lastCheckThread = Thread.currentThread().name
            readBarrier { inspect(ctx, cacheBudget, true) }
        }

    private fun inspect(ctx: Context, cacheBudget: Long, allowRepair: Boolean): Pair<State, ZpkReader?> {
        // 2026-12-11 (V129): مفيش ملف مستورد؟ الباك المدمج بيتقرا من الـAPK في مكانه — بلا نسخة على القرص.
        // البصمة (حجم + sha256) اتأكدت في [bundled] على ستريم الأصل، والفحص الكامل بيتعمل مرة واحدة هنا
        // على قارئ مؤقت، وبعدها بيتفتح قارئ جديد للاستخدام — نفس شكل مسار الملف المستورد بالحرف.
        val f = file(ctx)
        if (!f.isFile && bundled(ctx)) {
            val entries = manifest(ctx)
            if (entries.isEmpty()) return Pair(State.Rejected("مانيفست الحزمة مش في التطبيق"), null)
            val hadVerdict = bundledScanDone
            var bad = bundledScanBad
            if (!bundledScanDone) {
                val v = scanBundled(ctx, entries, cacheBudget)
                // 2026-12-14 (قاعدة «الحكم العابر مش حكم»): DECODE = «مقدرناش نقرا»، وده اللي ممكن يكون عابرًا.
                // قبل كده كان بيتخزّن، ففشل قراءة واحد كان بيخلّي كل فتح شاشة يقول «الحزمة تالفة»
                // لحد إعادة تشغيل التطبيق أو ضغط «أصلح». أحكام المحتوى (CRC/size/missing) لسه بتتخزّن.
                if (v?.fault != MushafScan.Fault.DECODE) { bundledScanBad = v; bundledScanDone = true }
                bad = v
            }
            if (bad != null) {
                // «أصلح» على المسار المدمج: مفيش نسخة على القرص تتصلح، والأصل هو بايتات الـAPK نفسها
                // (وبصمتها اتأكدت في [bundled]). اللي بيتعمل هو إعادة فحص واحدة — عطل قراية عابر بيتصلح
                // لوحده — والنتيجة بتتكتب في سجل الإصلاح عشان الشاشة تعرضها بدل ما الزرار يبان كأنه ساكت.
                if (allowRepair && hadVerdict) {
                    val again = scanBundled(ctx, entries, cacheBudget)
                    if (again?.fault != MushafScan.Fault.DECODE) { bundledScanBad = again; bundledScanDone = true }
                    note(ctx, again ?: bad, "إعادة فحص الحزمة المدمجة", if (again == null) "نجح" else "فشل")
                    if (again == null) {
                        val r = openBundled(ctx, cacheBudget)
                            ?: return Pair(State.Rejected("الحزمة المدمجة مش مقروءة (" + (lastOpenBundledFault ?: "سبب غير معروف") + ")"), null)
                        return Pair(State.Ready, r)
                    }
                    return Pair(State.Broken(repairReason(again, lastRepair), lastRepair), null)
                }
                return Pair(State.Broken(repairReason(bad, lastRepair), lastRepair), null)
            }
            val r = openBundled(ctx, cacheBudget)
                ?: return Pair(State.Rejected("الحزمة المدمجة مش مقروءة (" + (lastOpenBundledFault ?: "سبب غير معروف") + ")"), null)
            return Pair(State.Ready, r)
        }
        if (!f.isFile) return Pair(State.Missing, null)
        if (f.length() != EXPECTED_BYTES) return Pair(State.Rejected(sizeReason(f.length())), null)
        // بصمة البايتات = الحزمة المعتمدة بالحرف؛ أي بايت اتغيّر بيترفض قبل أي فك.
        if (!verified(ctx)) {
            return Pair(tryRepair(ctx, MushafScan.Bad(FILE_NAME, MushafScan.Fault.HASH, "بصمة الملف مش مطابقة"), cacheBudget, allowRepair), null)
        }
        val bad = deepScan(ctx, f)
        if (bad != null) return Pair(tryRepair(ctx, bad, cacheBudget, allowRepair), null)
        val r = runCatching { ZpkReader.open(f, cacheBudget) }.getOrElse { e ->
            return Pair(State.Rejected("مش باك ZPK سليم (" + e.javaClass.simpleName + ")"), null)
        }
        return Pair(State.Ready, r)
    }

    /**
     * 2026-12-11 (أمر المالك: «واجعلها تسلّم للمصلح الذاتي»): الترتيب بالحرف —
     * (أ) إعادة استخراج من الأصل المشحون لو الأصل نفسه مطابق لبصمته، (ب) إعادة النسخ من `.prev` لو موجود
     * وسليم، (ج) إعلان المدخل تالف برسالة عربية وزرار «أصلح». كل خطوة بتتكتب في السجل.
     */
    private fun tryRepair(ctx: Context, bad: MushafScan.Bad, cacheBudget: Long, allowRepair: Boolean): State {
        if (!allowRepair) return State.Broken(repairReason(bad, lastRepair), lastRepair)
        val before = lastRepair.size
        // (أ) الأصل المشحون
        if (bundled(ctx)) {
            // 2026-12-14: النتيجة بقت تقول ليه فشلت، مش «فشل» بس.
            val why = try {
                reinstallFromAsset(ctx)
            } catch (e: Throwable) {
                ErrLog.log("MUSHAF", "reinstall from asset threw: " + e.javaClass.simpleName)
                "MUSHAF_REINSTALL_THREW: " + e.javaClass.simpleName
            }
            note(ctx, bad, "إعادة استخراج من الأصل المشحون", why ?: "نجح")
            if (why == null) return inspect(ctx, cacheBudget, false).first
        } else {
            note(ctx, bad, "إعادة استخراج من الأصل المشحون", "الأصل المشحون نفسه مش مطابق لبصمته — اتجاهل")
        }
        // (ب) النسخة اللي التبديل سابها
        val prev = File(ctx.filesDir, FILE_NAME + ".prev")
        if (prev.isFile && prev.length() == EXPECTED_BYTES && sha256(prev).equals(EXPECTED_SHA256, ignoreCase = true)) {
            val ok = installFile(prev, file(ctx))
            note(ctx, bad, "إعادة النسخ من .prev", if (ok) "نجح" else "فشل")
            if (ok) {
                synchronized(this) { scanDone = false }
                return inspect(ctx, cacheBudget, false).first
            }
        } else {
            note(ctx, bad, "إعادة النسخ من .prev", if (prev.isFile) "النسخة الاحتياطية نفسها مش سليمة" else "مفيش نسخة احتياطية")
        }
        // (ج) إعلان صريح
        return State.Broken(repairReason(bad, lastRepair.drop(before)), lastRepair)
    }

    /** للتست: بديل مصدر الأصل المشحون. `null` = الأصول الحقيقية. */
    internal var assetForTest: (() -> java.io.InputStream?)? = null

    /** إعادة الاستخراج من الأصل المشحون بكل الحواجز: سقف النسخ، الحجم، البصمة، والتبديل الذرّي. */
    /**
     * النتيجة: `null` = نجح، غير كده = سبب مسمّى بيتحط في سجل الإصلاح والشاشة بتعرضه.
     *  2026-12-14: كانت `Boolean`، وخمسة مسارات فشل كانوا بيرجّعوا `false` بلا سبب:
     *  الأصل مش مفتوح · النسخ عدّى السقف · الحجم غلط · البصمة مش مطابقة · التبديل رفض.
     */
    internal fun reinstallFromAsset(ctx: Context): String? {
        val tmp = File(ctx.filesDir, FILE_NAME + ".incoming")
        if (tmp.exists()) tmp.delete()
        val open: () -> java.io.InputStream? = assetForTest ?: { AssetIo.open(ctx, ASSET_NAME) }
        val copied = try {
            open()?.use { i -> tmp.outputStream().use { o -> copyCapped(i, o) } }
        } catch (e: Throwable) {
            // فشل النسخ بسببه — قبل كده كان null واحد معناه «فشل» بلا أي أثر.
            ErrLog.log("MUSHAF", "copy from asset failed: " + e.javaClass.simpleName)
            null
        } ?: run { tmp.delete(); return "MUSHAF_ASSET_UNREADABLE: " + ASSET_NAME }
        if (copied > MAX_COPY_BYTES) { tmp.delete(); return "MUSHAF_COPY_OVER_CAP: " + copied + " > " + MAX_COPY_BYTES }
        if (tmp.length() != EXPECTED_BYTES) { tmp.delete(); return "MUSHAF_SIZE_MISMATCH: " + tmp.length() + " != " + EXPECTED_BYTES }
        if (!sha256(tmp).equals(EXPECTED_SHA256, ignoreCase = true)) { tmp.delete(); return "MUSHAF_SHA_MISMATCH: " + ASSET_NAME }
        val ok = installFile(tmp, file(ctx))
        if (!ok) tmp.delete()
        synchronized(this) { scanDone = false }
        return if (ok) null else "MUSHAF_SWAP_REFUSED: " + FILE_NAME
    }

    /** سطر واحد في السجل: في الذاكرة للشاشة، وعلى القرص للإثبات. */
    private fun note(ctx: Context, bad: MushafScan.Bad, action: String, result: String) =
        note(ctx, bad.path, MushafScan.faultName(bad.fault) + " (" + bad.detail + ")", action, result)

    /** سطر في السجل لعملية مستخدم بلا مدخل محدد (استيراد · مسح). 2026-12-14. */
    private fun note(ctx: Context, entry: String, fault: String, action: String, result: String) {
        val line = RepairLine(entry, fault, action, result)
        synchronized(this) { lastRepair = lastRepair + line }
        runCatching {
            val log = File(ctx.filesDir, REPAIR_LOG)
            trimRepairLogIfNeeded(log)
            AtomicIo.append(log, (
                java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).format(java.util.Date()) +
                    "\t" + line.entry + "\t" + line.fault + "\t" + line.action + "\t" + line.result + "\n"
                ).toByteArray(Charsets.UTF_8))
        }.onFailure { ErrLog.log("mushaf.repair", "repair log not written: " + (it.message ?: it.javaClass.simpleName)) }
    }

    /**
     * 2026-12-14: القَصّ كان `log.delete()` — سجل الإصلاح كان **بيتمسح كله** عند ٦٤ ك.ب، يعني بيختفي
     * بالظبط وقت كتر الإصلاح، وده أسوأ وقت يختفي فيه. بقى يحتفظ بالذيل (٣٢ ك.ب) بنفس أداة `ErrLog`.
     */
    internal fun trimRepairLogIfNeeded(log: File, maxBytes: Long = 64L * 1024, keepBytes: Long = 32L * 1024) {
        if (!log.isFile || log.length() <= maxBytes) return
        val tail = java.io.RandomAccessFile(log, "r").use { raf ->
            val len = raf.length()
            val start = (len - keepBytes).coerceAtLeast(0L)
            raf.seek(start)
            ByteArray((len - start).toInt()).also { raf.readFully(it) }
        }
        AtomicIo.write(log, ErrLog.utf8Tail(tail, keepBytes))
    }

    private fun repairReason(bad: MushafScan.Bad, attempts: List<RepairLine>): String =
        "المدخل «" + bad.path + "» " + MushafScan.faultName(bad.fault).lowercase() + " (" + bad.detail + ")" +
            if (attempts.isEmpty()) "" else " — آخر محاولة: " + attempts.last().action + ": " + attempts.last().result

    /** الحالة لوحدها (الشاشة): بتفتح، بتفحص، وبتقفل. القارئ المفتوح بيرجع من [openReady]. */
    suspend fun state(ctx: Context): State = openReady(ctx).let { (st, r) -> r?.close(); st }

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
            val ok = try {
                ZpkReader.open(tmp, 1L shl 20)
            } catch (e: Throwable) {
                ErrLog.log("MUSHAF", "import probe failed: " + e.javaClass.simpleName)
                tmp.delete()
                error("الملف مش باك ZPK سليم (" + e.javaClass.simpleName + ")")
            }
            // 2026-12-11 (red team #1): الاستيراد بيفك **كل** الصفحات قبل القبول، مش الطرفيتين.
            ok.use { r ->
                val bad = MushafScan.firstBad(r, manifest(ctx))
                if (bad != null) {
                    tmp.delete()
                    error(MushafScan.faultName(bad.fault) + " في «" + bad.path + "»: " + bad.detail)
                }
            }
            val dest = File(dir, FILE_NAME)
            if (!installFile(tmp, dest)) error("مش قادر أثبّت الملف في مجلد التطبيق")
            seedClean(dest)
            dest
        }.onFailure { e ->
            // 2026-12-14: فشل الاستيراد كان بيتعرض على الشاشة بس، وسجل الإصلاح مايعرفش عنه حاجة.
            // دلوقتي السبب بيتكتب في RepairLine (اللي الشاشة بتعرضه) وفي السجل على القرص.
            note(ctx, "الحزمة المستوردة", "استيراد", "استيراد ملف المستخدم",
                "مرفوض: " + (e.message ?: e.javaClass.simpleName))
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

    /**
     * 2026-12-11 (red team #5 + #7) · 2026-12-14: بيمسح الحزمة **وكل مخلفاتها** — `.prev` و`.incoming`.
     * إعادة الاستخراج بتكتب `FILE_NAME + ".incoming"` (٤٤٬٤٩٥٬٩٦٣ بايت)، وقبل كده `remove()` كانت بتسيبه
     * يتيم على القرص بعد «احذف الحزمة».
     *
     * 2026-12-14: `Boolean` كان بيقول «المسح ما نجحش» بلا اسم الملف اللي فضل، والمستخدم مايعرفش يعمل إيه.
     * بترجّع **أسماء** الملفات اللي فضلت: قايمة فاضية = نضيف.
     * النص اللي المستخدم بيشوفه بيتصاغ في الشاشة، مش هنا — طبقة البيانات ما بتكتبش كلام مستخدم.
     */
    fun remove(ctx: Context): List<String> {
        val dir = ctx.filesDir
        val stuck = ArrayList<String>()
        for (n in listOf(FILE_NAME + ".prev", FILE_NAME + ".incoming", FILE_NAME)) {
            val f = File(dir, n)
            if (f.exists() && !f.delete()) stuck.add(n)
        }
        synchronized(this) { scanDone = false; scanStamp = null; scanBad = null }
        if (stuck.isNotEmpty()) note(ctx, "الحزمة", "مسح", "مسح الحزمة من الجهاز", "فشل: فضل " + stuck.joinToString(" · "))
        return stuck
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
        val b = try {
            reader.readAll(MushafPack.pagePath(page))
        } catch (e: Throwable) {
            // الشاشة بتقول «الصفحة مش متاحة» — والسبب (صفحة ناقصة من الباك؟ فك فشل؟) بيتسجّل هنا.
            ErrLog.log("MUSHAF", "page " + page + " read failed: " + e.javaClass.simpleName)
            null
        } ?: return null
        window[page] = b
        return b
    }

    /** 2026-12-11 (red team #4): ZpkReader holds a FileChannel. */
    override fun close() { runCatching { reader.close() } }
}
