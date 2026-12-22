/*
 * زاد المسلم — © 2026
 * جميع الحقوق محفوظة لصاحب المشروع. الكود ده ملكه الشخصي، ومينسخش ولا يتوزع من غير إذنه.
 */
package com.zadmuslim.app2

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import java.io.File
import java.security.MessageDigest
import androidx.compose.runtime.snapshots.Snapshot

/**
 * One-file import of the OpenITI corpus (zad_corpus.pack) on first run.
 * Zero storage permissions: the user picks the file with the system file picker (SAF), which hands the app a readable
 * URI for that one file. The app copies it into its own folder, checks the sha256, and only then accepts it.
 */
object CorpusImport {
    /** sha256 of the corpus file the app expects (computed from the reference build, not typed by hand). */
    const val EXPECTED_SHA = "5f25f96c55ca442e40505dc72b9f13e9057cf5cea6495cbc91eb0105244a2c6c"
    const val BYTES = 298829127L
    /** عدد مداخل الحزمة — مقيس من الباك نفسه بـ`tools/gate_corpus_pin.py --tree` (٣٢٩ كتاب + ٦٢ فهرس).
     *  النص المعروض للمستخدم بياخده من هنا، مش رقم مكتوب بالإيد (كان ١٧٢٤ وهو مش رقم أي حزمة موجودة). */
    const val ENTRIES = 1007
    val name = Packs.CORPUS

    /** Touched before setContent so the snapshot states exist before the first snapshot is taken. Reading a
     *  state created after the snapshot is taken throws IllegalStateException (found by SelfRepairTest). */
    fun warmUp() { }

    var needed by mutableStateOf(false)
        internal set
    var busy by mutableStateOf(false)
        private set
    var progress by mutableStateOf(0f)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    fun sizeLine(): String = ar("%.1f".format(java.util.Locale.US, BYTES / 1_048_576.0)) + " ميجابايت (" +
        ar("%,d".format(java.util.Locale.US, BYTES)) + " بايت)"

    /**
     * هل المكتبة جاهزة؟
     * 2026-12-11 (V4): قبل كده الشرط كان `Packs.corpusReady || corpusFile(ctx).isFile` — و«الملف موجود» مش دليل
     * إنه بيفتح. لو الملف تلف أو اتغيّر، الباك بيتقفل (صح) والشاشة ما كانتش تظهر تانى (غلط)، فالمكتبة كلها
     * تختفى بلا سبب ظاهر. دلوقتى: الجاهزية هى `corpusReady`، ولو فيه ملف مرفوض الشاشة بترجع تظهر **ومعاها سبب**.
     * الفحص بيستعمل نفس `Packs.corpusVerdict` (نتيجته متخزنة من `Packs.init`، فمفيش هاش تانى لـ٣٣٩ ميجا).
     */
    fun check(ctx: Context) {
        if (Packs.corpusReady) { Snapshot.withMutableSnapshot { needed = false }; return }
        // المحتوى اللي في الشجرة كفاية: الحزمة تسريع اختياري (2026-12-13، أمر main).
        val inTree = Guard.safe("corpus-content", 0) { contentVolumes(ctx) }
        val f = Packs.corpusFile(ctx)
        if (!f.isFile) {
            if (inTree > 0) {
                // الشاشة متظهرش، والسبب مكتوب في السجل — مش تخطٍّ صامت.
                ErrLog.log("CORPUS", CorpusImportPolicy.treeContentLine(inTree))
                Snapshot.withMutableSnapshot { needed = false; message = null }
                return
            }
            // A user who went on without the corpus is not asked again on the next start.
            Snapshot.withMutableSnapshot { needed = !skipped; if (!skipped) message = null }
            return
        }
        val why = Guard.safe<String?>("corpus-verdict", "corpus unreadable") { Packs.corpusVerdict(ctx, f) }
        val line = if (why == null) CorpusImportPolicy.openFailedLine() else CorpusImportPolicy.rejectionLine(why)
        ErrLog.log("CORPUS", "imported corpus present but not open: " + (why ?: "verdict ok, open failed"))
        if (inTree > 0) {
            // الباك مرفوض والشجرة فيها الكتب: التطبيق يفتح عادي، والسبب يتسجل ويظهر في شاشة الاستيراد
            // لما المستخدم يفتحها من القائمة بنفسه — مش شاشة إجبارية قبل ما يقرأ حرف.
            ErrLog.log("CORPUS", CorpusImportPolicy.treeContentLine(inTree) + " (the imported pack was refused)")
            Snapshot.withMutableSnapshot { message = line; needed = false }
            return
        }
        Snapshot.withMutableSnapshot { message = line; needed = !skipped }
    }

    /** Tests only: عدّاد مجلدات الشجرة، عشان التست ما يعتمدش على أصول Robolectric. */
    internal var contentVolumes: (Context) -> Int = { Packs.contentVolumeCount(it) }

    /** Set when the user chose to go on without the corpus; the app then shows the count it can actually read. */
    var skipped by mutableStateOf(false)

    /** Tests only: the object keeps its state across tests in one JVM, so every test starts from a known screen state. */
    internal fun resetForTest() {
        contentVolumes = { Packs.contentVolumeCount(it) }
        Snapshot.withMutableSnapshot { needed = false; busy = false; progress = 0f; message = null; skipped = false }
    }

    fun import(ctx: Context, uri: Uri) {
        if (busy) return
        Snapshot.withMutableSnapshot { busy = true; progress = 0f; message = null }
        Thread {
            val tmp = File(ctx.filesDir, "$name.part")
            try {
            var finished = false
            Guard.safe("import", Unit) {
                // فحص مساحة قبل نسخ ٣٣٩ ميجا: من غير الفحص ده الجهاز ممكن يمتلي في نص النسخ،
                // والتطبيق يسيب ملف ناقص والمستخدم مش فاهم حصل إيه.
                val need = BYTES + 16L * 1024 * 1024
                val usable = tmp.parentFile?.usableSpace ?: 0L
                if (usable in 1 until need) {
                    Snapshot.withMutableSnapshot {
                        message = "المساحة مش كفاية: محتاج ${ar((need / 1_048_576).toString())} ميجابايت فاضية، " +
                            "والمتاح ${ar((usable / 1_048_576).toString())} ميجابايت. فضّي مساحة وجرّب تاني."
                    }
                    return@safe
                }
                // 2026-12-11 (V2): الختم بيتوقّع بمفتاح دائم. لو المفتاح مش دائم (كيستور فشل)، الملف هيتقبل
                // النهارده ويترفض بكره — فبنرفض من الأول برسالة بدل ما نضيّع ٣٣٩ ميجا نسخ.
                if (!KeyHolder.persistent) {
                    Snapshot.withMutableSnapshot {
                        message = "مفتاح الجهاز غير متاح، فالملف ما ينفعش يتحقق منه بعد الاستيراد. جرّب بعد إعادة تشغيل التطبيق."
                    }
                    return@safe
                }
                val total = Guard.safe("size", 0L) { ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } } ?: 0L
                var done = 0L
                var oversize = false
                ctx.contentResolver.openInputStream(uri)?.use { i ->
                    tmp.outputStream().use { o ->
                        val buf = ByteArray(1 shl 16)
                        var n = i.read(buf)
                        // 2026-12-11 (V3): سقف نسخ. الملف المختار ممكن يكون أى حاجة (فيديو ٣ جيجا)؛ قبل كده
                        // كنا بننسخه كله ونبصمه كله وبعدها نرفضه. بنقف أول ما نتعدى الحجم المتوقع بالظبط.
                        while (n > 0 && !CorpusImportPolicy.exceedsCap(done, n, BYTES)) {
                            o.write(buf, 0, n); done += n
                            if (total > 0) Snapshot.withMutableSnapshot { progress = (done.toFloat() / total).coerceIn(0f, 0.99f) }
                            n = i.read(buf)
                        }
                        if (n > 0) oversize = true
                    }
                } ?: run { Snapshot.withMutableSnapshot { message = "تعذّر قراءة الملف المختار"; busy = false }; return@safe }
                if (oversize) {
                    tmp.delete()
                    Snapshot.withMutableSnapshot { message = CorpusImportPolicy.oversizeLine(BYTES); busy = false }
                    return@safe
                }
                if (!CorpusImportPolicy.lengthMatches(done, BYTES)) {
                    tmp.delete()
                    Snapshot.withMutableSnapshot { message = CorpusImportPolicy.shortLine(done, BYTES); busy = false }
                    return@safe
                }
                val md = MessageDigest.getInstance("SHA-256")
                tmp.inputStream().use { i ->
                    val b = ByteArray(1 shl 16)
                    var n = i.read(b)
                    while (n > 0) { md.update(b, 0, n); n = i.read(b) }
                }
                val sha = md.digest().joinToString("") { "%02x".format(it) }
                if (sha != EXPECTED_SHA) {
                    tmp.delete()
                    message = "الملف المختار ليس ملف المحتوى المتوقع (الملف غير مطابق). حجمه ${ar((done / 1_048_576).toString())} ميجابايت."
                    Snapshot.withMutableSnapshot { busy = false }; return@safe
                }
                val dst = Packs.corpusFile(ctx)
                // V93: ختم الاستيراد. من غيره الباك المستورد ما بيفتحش (Packs.openImportedCorpus).
                // 2026-12-11 (V1/V2): الختم بقى موقّع بـHMAC بمفتاح الجهاز على (بصمة الملف، طوله)،
                // والفتح بيحسب بصمة الملف كامل ويتحقق. من غير توقيع، أى ملف بنفس الطول كان بيفتح.
                // 2026-12-11 (V3): الختم بيتكتب **قبل** النقل، وفشله بيمنع النقل. قبله كان النقل بيحصل
                // وكتابة الختم بتتبلع، فملف ٣٣٩ ميجا يستقر بلا ختم ويترفض على الإقلاع اللى بعده — مكتبة
                // تختفى والمستخدم مش عارف ليه. الطول ما بيتغيّرش بالنقل، فالختم صالح للمكان الجديد.
                val stamped = Guard.safe("corpus-stamp", false) {
                    val s = Packs.corpusStamp(ctx)
                    // 2026-12-11 (بوابة AtomicIoTest): كل كتابة فى الشجرة تمر من AtomicIo — الملف المؤقت + fsync + rename.
                    // ختم مقطوع (انقطاع فى نص الكتابة) = مصحف مقفول على الإقلاع اللى بعده، فالكتابة العادية مش كفاية.
                    AtomicIo.writeText(s, CorpusStamp.seal(sha, tmp.length(), KeyHolder.keys::hmac))
                    s.isFile && s.length() > 0
                }
                if (!stamped) {
                    tmp.delete()
                    Snapshot.withMutableSnapshot { message = "تعذّر تسجيل ختم التحقق بعد النسخ (مساحة أو صلاحية)، فالملف ما اتحفظش. فضّى مساحة وجرّب تاني."; busy = false }
                    return@safe
                }
                if (!tmp.renameTo(dst)) { tmp.copyTo(dst, overwrite = true); tmp.delete() }
                Packs.forgetCorpusVerdict()
                Snapshot.withMutableSnapshot { progress = 1f }
                if (Packs.openCorpus(ctx)) Snapshot.withMutableSnapshot { needed = false; message = "تم استيراد ملف المحتوى والتحقق منه."; finished = true } else Snapshot.withMutableSnapshot { message = "تم النسخ لكن تعذّر فتح الملف." }
            }
                // 2026-12-11 (V3): أى استثناء غير متوقع كان بيتبلع هنا: الشاشة ترجع لحالتها وكأن مفيش حاجة
                // حصلت. السجل بياخد التفاصيل، والمستخدم لازم ياخد سطر يقول إن العملية ما كمّلتش.
                if (!finished && message == null) Snapshot.withMutableSnapshot { message = CorpusImportPolicy.failedLine() }
            } finally {
                // busy لازم يرجع في كل الحالات: أي استثناء كان بيسيب الشاشة معلّقة على «جارٍ الاستيراد».
                Snapshot.withMutableSnapshot { busy = false }
                // ولو الملف المؤقت فضل بعد فشل، بيتشال — مش نسيب ٣٣٩ ميجا يتامى. (بعد نجاح النقل مش بيكون
                // موجود أصلًا، فالشرط القديم اللى كان بيشترط غياب الملف النهائى كان بيسيب المؤقت لما ملف قديم موجود.)
                if (tmp.isFile) tmp.delete()
            }
        }.apply { isDaemon = true }.start()
    }
}

@Composable
fun CorpusImportScreen() {
    val d = ZadIdentity.current

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) CorpusImport.import(ctx, uri) }
    // 2026-12-11: الشاشة دي كانت بتترسم **بلا أي هامش أفقي**، فالنص بيوصل لحافة الشاشة ويتقص
    // (مقيس بالصورة: x = 1077 من 1080 على pixel_5 · 440dpi). الهامش من التوكن، مش رقم مكتوب.
    Column(
        Modifier.fillMaxSize()
            .padding(horizontal = dpx(ZadIdentity.space(4)), vertical = dpx(ZadIdentity.space(2)))
            .testTag("corpus_import")
    ) {
        Text("ملف المحتوى (كتب التراث)", style = ZadStyle(ZadIdentity.Role.HEADLINE, d), softWrap = true)
        Text("التطبيق محتاج ملف واحد اسمه ${CorpusImport.name}، حجمه ${CorpusImport.sizeLine()}، فيه ${ar("%,d".format(java.util.Locale.US, CorpusImport.ENTRIES))} ملف من كتب التراث.", softWrap = true)
        Text("دوس «استيراد» واختار الملف من التنزيلات. بيتنسخ مرة واحدة في مجلد التطبيق، ومش هتحتاجه تاني. التطبيق مش محتاج أي صلاحية تخزين: بيقرأ الملف اللي بتختاره أنت بس.", softWrap = true)
        Text("يتحقق من بصمة الملف قبل القبول، فلو الملف ناقص أو متغيّر لن يُقبل.", softWrap = true)
        if (CorpusImport.busy) {
            LinearProgressIndicator(progress = { CorpusImport.progress }, modifier = Modifier.fillMaxWidth().testTag("import_progress"))
            Text("جارٍ النسخ… ${Digits.num((CorpusImport.progress * 100).toInt())}٪")
        }
        // المحتوى فوق والإجراء الأساسي على الحافة السفلية في مدى الإبهام (G94).
        Spacer(Modifier.weight(1f))
        CorpusImport.message?.let { Text(it, style = ZadStyle(ZadIdentity.Role.BODY, d)) }
        ZadTextButton(onClick = { CorpusImport.skipped = true; CorpusImport.needed = false /* safe-main: Compose click handler runs on the main thread */ }, modifier = Modifier.testTag("import_skip")) { Text("بعدين (التطبيق هيفتح باللي جوه الـAPK)") }
        if (!CorpusImport.busy) {
            ZadBottomAction {
                ZadFilledButton(onClick = { pick.launch(arrayOf("*/*")) }, modifier = Modifier.testTag("import_button"), kind = HapticKind.COMMIT) { Text("استيراد") }
            }
        }
    }
}
