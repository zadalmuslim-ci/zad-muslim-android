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
    const val EXPECTED_SHA = "da2488b15b584ee48ae676dddbce383ee3b12ff5b10c7780c926529b3b4774e4"
    const val BYTES = 339_132_509L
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

    /** True when the corpus is already in place (imported earlier). */
    fun check(ctx: Context) {
        if (Packs.corpusReady || Packs.corpusFile(ctx).isFile) { Snapshot.withMutableSnapshot { needed = false }; return }
        // A user who went on without the corpus is not asked again on the next start.
        if (skipped) { Snapshot.withMutableSnapshot { needed = false }; return }
        Snapshot.withMutableSnapshot { needed = true }
    }

    /** Set when the user chose to go on without the corpus; the app then shows the count it can actually read. */
    var skipped by mutableStateOf(false)

    fun import(ctx: Context, uri: Uri) {
        if (busy) return
        Snapshot.withMutableSnapshot { busy = true; progress = 0f; message = null }
        Thread {
            val tmp = File(ctx.filesDir, "$name.part")
            try {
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
                val total = Guard.safe("size", 0L) { ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } } ?: 0L
                var done = 0L
                ctx.contentResolver.openInputStream(uri)?.use { i ->
                    tmp.outputStream().use { o ->
                        val buf = ByteArray(1 shl 16)
                        var n = i.read(buf)
                        while (n > 0) {
                            o.write(buf, 0, n); done += n
                            if (total > 0) Snapshot.withMutableSnapshot { progress = (done.toFloat() / total).coerceIn(0f, 0.99f) }
                            n = i.read(buf)
                        }
                    }
                } ?: run { Snapshot.withMutableSnapshot { message = "تعذّر قراءة الملف المختار"; busy = false }; return@safe }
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
                if (!tmp.renameTo(dst)) { tmp.copyTo(dst, overwrite = true); tmp.delete() }
                // V93: ختم الاستيراد. من غيره الباك المستورد ما بيفتحش (Packs.openImportedCorpus).
                Guard.safe("corpus-stamp", Unit) { Packs.corpusStamp(ctx).writeText(EXPECTED_SHA + " " + dst.length()) }
                Snapshot.withMutableSnapshot { progress = 1f }
                if (Packs.openCorpus(ctx)) Snapshot.withMutableSnapshot { needed = false; message = "تم استيراد ملف المحتوى والتحقق منه." } else Snapshot.withMutableSnapshot { message = "تم النسخ لكن تعذّر فتح الملف." }
            }
            } finally {
                // busy لازم يرجع في كل الحالات: أي استثناء كان بيسيب الشاشة معلّقة على «جارٍ الاستيراد».
                Snapshot.withMutableSnapshot { busy = false }
                // ولو الملف المؤقت فضل بعد فشل، بيتشال — مش نسيب ٣٣٩ ميجا يتامى.
                if (tmp.isFile && !Packs.corpusFile(ctx).isFile) tmp.delete()
            }
        }.apply { isDaemon = true }.start()
    }
}

@Composable
fun CorpusImportScreen() {
    val d = ZadIdentity.current

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) CorpusImport.import(ctx, uri) }
    Column(Modifier.fillMaxSize()) {
        Text("ملف المحتوى (كتب التراث)", style = ZadStyle(ZadIdentity.Role.HEADLINE, d))
        Text("التطبيق محتاج ملف واحد اسمه ${CorpusImport.name}، حجمه ${CorpusImport.sizeLine()}، فيه ${1724} ملف من كتب التراث.")
        Text("اضغط «استيراد» واختر الملف من التنزيلات. يُنسخ مرة واحدة في مجلد التطبيق، ومحتاجهوش تاني. لا يوجد أي صلاحية تخزين: التطبيق بيقرأ الملف اللي بتختاره بنفسك بس.")
        Text("يتحقق من بصمة الملف قبل القبول، فلو الملف ناقص أو متغيّر لن يُقبل.")
        if (CorpusImport.busy) {
            LinearProgressIndicator(progress = { CorpusImport.progress }, modifier = Modifier.fillMaxWidth().testTag("import_progress"))
            Text("جارٍ النسخ… ${(CorpusImport.progress * 100).toInt()}٪")
        }
        // المحتوى فوق والإجراء الأساسي على الحافة السفلية في مدى الإبهام (G94).
        Spacer(Modifier.weight(1f))
        CorpusImport.message?.let { Text(it, style = ZadStyle(ZadIdentity.Role.BODY, d)) }
        ZadTextButton(onClick = { CorpusImport.skipped = true; CorpusImport.needed = false /* safe-main: Compose click handler runs on the main thread */ }, modifier = Modifier.testTag("import_skip")) { Text("لاحقًا (التطبيق سيفتح بما داخل الـAPK)") }
        if (!CorpusImport.busy) {
            ZadBottomAction {
                ZadFilledButton(onClick = { pick.launch(arrayOf("*/*")) }, modifier = Modifier.testTag("import_button"), kind = HapticKind.COMMIT) { Text("استيراد") }
            }
        }
    }
}
