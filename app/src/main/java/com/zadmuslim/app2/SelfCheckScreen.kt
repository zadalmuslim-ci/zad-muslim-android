package com.zadmuslim.app2

import com.zadmuslim.app2.ui.Pad

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings: one full check (30 cycles over six axes) and two ways to hand the report out.
 * All three work with no network: the app holds no INTERNET permission.
 */
@Composable
fun SelfCheckScreen() {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    // Read the shared state, not a remembered copy: a check finished on another screen must show up here.
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    // always the newest finished check, whichever screen or thread produced it
    fun report(): String = StatusReport.fullReport(SelfCheck.last)

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(Pad.s16).verticalScroll(rememberScrollState())) {
            Text("فحص شامل", style = MaterialTheme.typography.titleMedium)
            DataStore.userLine()?.let { Text(it, Modifier.testTag("repair_line")) }
            // 2026-12-10: تقرير الإصلاح الذاتي — أرقام من الإقلاع ده (خطوات، إصلاحات، فشل، شاشات معزولة).
            SelfHeal.line()?.let { Text(it, Modifier.testTag("selfheal_line")) }
            // 2026-12-10: المهام اللي بدأت ومخلصتش — من المسح عند الإقلاع، مش من تقدير.
            OpLedger.line()?.let { Text(it, Modifier.testTag("opleger_line")) }
            DataStore.deferredLine()?.let { Text(it, Modifier.testTag("deferred_line")) }
            // Never a silent degrade: if the device key is unavailable the user is told here, in one line, with what it means.
            if (KeyHolder.readOnly) Text(KeyHolder.why, Modifier.testTag("keys_readonly"))
        if (SafeMode.on) Text(SafeMode.line(), Modifier.testTag("safe_mode_line"))


            val r = SelfCheck.last
            if (r != null) {
                Text("الدورات الناجحة: ${r.passedCycles} من ${r.cycles}", Modifier.testTag("sc_cycles"))
                Text("الفحوص: ${r.contentChecks} • الفاشلة: ${r.contentFailed} • الزمن: ${r.ms} مللي ثانية", Modifier.testTag("sc_numbers"))
                // The environment checks cannot pass on a debug JVM (no release signature, no sealed keys, no device
                // speed). They are shown on their own line and never subtracted from the score the reader sees.
                if (r.envChecks > 0) Text("فحوص بيئة غير مقيسة هنا: ${r.envChecks} (توقيع · صلاحيات · سرعة) — لا تُحسب في النتيجة", Modifier.testTag("sc_env"))
                for (a in SelfCheck.AXES) {
                    val all = r.byName.filterKeys { SelfCheck.axisOf(it) == a }.values.sum()
                    val bad = r.failedByName.filterKeys { SelfCheck.axisOf(it) == a }.values.sum()
                    Text("$a: ${all - bad}/$all", Modifier.testTag("sc_axis_$a"))
                }
                r.firstFailures.forEach { ErrLog.log("CHECK", "failed: $it") }
                if (r.firstFailures.isNotEmpty()) Text("فشل: ${r.firstFailures.size} فحص — التفاصيل في السجل الداخلي", Modifier.testTag("sc_fail_line"))
            }

            Row(Modifier.padding(top = Pad.s8)) {
                ZadOutlinedButton(onClick = {
                    clip.setText(AnnotatedString(report())); note = "تم نسخ التقرير"
                }, Modifier.testTag("copy_report")) { Text("نسخ التقارير") }
                Spacer(Modifier.width(Pad.s8))
                ZadOutlinedButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report())
                    runCatching { ctx.startActivity(Intent.createChooser(send, "مشاركة التقرير")) }
                        .onFailure { note = "لا يوجد تطبيق للمشاركة" }
                }, Modifier.testTag("share_report")) { Text("مشاركة") }
            }

            // No cloud backup (allowBackup=false), so this is the only way settings and bookmarks travel to a new phone.
            // No new permission: the user picks the file, the app never sees a path it chose.
            // نسختان: بلا كلمة سر (تفتح على أي جهاز، ونصها مقروء) وبكلمة سر (حاوية مشفّرة).
            // النقل لجهاز تاني بيمشي في الحالتين؛ كلمة السر بتمنع أي حد يقرا الملف في السكة.
            var pendingExportPw by remember { mutableStateOf<String?>(null) }
            var askExportPw by remember { mutableStateOf(false) }
            var pwExport by remember { mutableStateOf("") }
            var askImportPw by remember { mutableStateOf(false) }
            var pwImport by remember { mutableStateOf("") }
            var pendingImport by remember { mutableStateOf<String?>(null) }
            val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                if (uri == null) note = "لم يتم اختيار ملف" else scope.launch {
                    val pw = pendingExportPw
                    val ok = withContext(Dispatchers.IO) { Guard.safe("bak-save", false) {
                        val body = if (pw == null) BackupIo.exportBody() else {
                            val c = pw.toCharArray()
                            try { BackupIo.exportBody(c) } finally { c.fill('\u0000') }
                        }
                        ctx.contentResolver.openOutputStream(uri)?.use { it.write(body.toByteArray()) }; true } }
                    note = when {
                        !ok -> "فشل التصدير"
                        pw == null -> "تم تصدير البيانات إلى الملف"
                        else -> "تم تصدير نسخة محمية بكلمة سر — بتتفتح بكلمة السر على أي جهاز"
                    }
                    pendingExportPw = null
                }
            }
            val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri == null) note = "لم يتم اختيار ملف" else scope.launch {
                    val text = withContext(Dispatchers.IO) { Guard.safe("bak-read", "") {
                        ctx.contentResolver.openInputStream(uri)?.let { i -> String(SafeRead.bytesOrNull(i, SafeRead.MAX_PACK) ?: ByteArray(0)) } ?: "" } }
                    when {
                        text.isBlank() -> note = "الملف مش بيتقرأ"
                        // ملف محمي بكلمة سر: بنسأل قبل ما نحاول نفتح
                        sealedBody(text) -> { pendingImport = text; pwImport = ""; askImportPw = true }
                        else -> note = withContext(Dispatchers.IO) { BackupIo.importBody(text, ctx) }
                    }
                }
            }
            Row(Modifier.padding(top = Pad.s8)) {
                ZadOutlinedButton(onClick = { pendingExportPw = null; save.launch("zad-backup.json") }, Modifier.testTag("export_settings")) { Text("تصدير الإعدادات") }
                Spacer(Modifier.width(Pad.s8))
                ZadOutlinedButton(onClick = { askExportPw = true }, Modifier.testTag("export_password")) { Text("نسخة محمية بكلمة سر") }
                Spacer(Modifier.width(Pad.s8))
                ZadOutlinedButton(onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, Modifier.testTag("import_settings")) { Text("استيراد الإعدادات") }
            }
            Text(
                "النسخة المحمية بكلمة سر هي اللي تنفع لو الملف هيمشي في مكان مش آمن — بتتفتح بكلمة السر على أي جهاز.",
                modifier = Modifier.padding(top = Pad.s4).testTag("backup_hint"),
                style = MaterialTheme.typography.bodySmall
            )

            if (askExportPw) {
                AlertDialog(
                    onDismissRequest = { askExportPw = false },
                    title = { Text("كلمة سر للنسخة") },
                    text = {
                        Column {
                            Text(
                                "النسخة دي بتتفتح بكلمة السر على أي جهاز. اختار كلمة سر طويلة تفتكرها — مش بنخزنها ولا بنقدر نرجّعها.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedTextField(
                                value = pwExport, onValueChange = { pwExport = it },
                                singleLine = true, label = { Text("كلمة السر") },
                                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                modifier = Modifier.padding(top = Pad.s8).testTag("pw_export_field")
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = pwExport.length >= 8,
                            onClick = { askExportPw = false; pendingExportPw = pwExport; save.launch("zad-backup-محمية.json") },
                            modifier = Modifier.testTag("pw_export_ok")
                        ) { Text(if (pwExport.length >= 8) "حفظ الملف" else "٨ حروف على الأقل") }
                    },
                    dismissButton = { TextButton(onClick = { askExportPw = false }) { Text("إلغاء") } }
                )
            }

            if (askImportPw) {
                AlertDialog(
                    onDismissRequest = { askImportPw = false; pendingImport = null },
                    title = { Text("الملف محمي بكلمة سر") },
                    text = {
                        Column {
                            Text("الملف اللي اخترته محمي بكلمة سر — اكتبها لاستيراده.", style = MaterialTheme.typography.bodySmall)
                            OutlinedTextField(
                                value = pwImport, onValueChange = { pwImport = it },
                                singleLine = true, label = { Text("كلمة السر") },
                                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                modifier = Modifier.padding(top = Pad.s8).testTag("pw_import_field")
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = pwImport.isNotEmpty(),
                            onClick = {
                                val text = pendingImport
                                if (text != null) {
                                    askImportPw = false
                                    val pass = pwImport
                                    scope.launch {
                                        val msg = withContext(Dispatchers.IO) { Guard.safe("bak-import-pw", "فشل الاستيراد") {
                                            val c = pass.toCharArray()
                                            try { withContext(Dispatchers.IO) { BackupIo.importBody(text, ctx, c) } } finally { c.fill('\u0000') } } }
                                        note = msg
                                        pendingImport = null
                                        pwImport = ""
                                    }
                                }
                            },
                            modifier = Modifier.testTag("pw_import_ok")
                        ) { Text("استيراد") }
                    },
                    dismissButton = { TextButton(onClick = { askImportPw = false; pendingImport = null }) { Text("إلغاء") } }
                )
            }

            // حالة القفل (patch2c): الحالة مقفولة لأن ملف العدّاد مش موجود أو مش سليم — بنقولها وبنعطي طريقين.
            // الاسترجاع **ما بيفتحش الحالة** غير لما الملف يكون مقروء فعلًا؛ إعادة التهيئة بتأكيد على ضغطتين.
            if (CryptoStore.locked) {
                Text(
                    "الحالة اتقفلت: ملف العدّاد مش موجود أو مش سليم. المحتوى موجود بس مقفول، ومواقيت الصلاة والإعدادات " +
                        "رجعت للافتراضي، وأي حفظ جديد مش هيتم.",
                    Modifier.padding(top = Pad.s8).testTag("state_locked"),
                    color = MaterialTheme.colorScheme.error
                )
                val restoreLocked = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri == null) note = "لم يتم اختيار ملف" else scope.launch {
                        val text = withContext(Dispatchers.IO) { Guard.safe("bak-read-locked", "") {
                            ctx.contentResolver.openInputStream(uri)?.let { i -> String(SafeRead.bytesOrNull(i, SafeRead.MAX_PACK) ?: ByteArray(0)) } ?: "" } }
                        when {
                            text.isBlank() -> note = "الملف مش مقروء — الحالة زي ما هي"
                            sealedBody(text) -> { pendingImport = text; pwImport = ""; askImportPw = true }
                            else -> {
                                val opened = CryptoStore.reinitLocked()
                                note = opened + " " + withContext(Dispatchers.IO) { BackupIo.importBody(text, ctx) }
                            }
                        }
                    }
                }
                var confirmReinit by remember { mutableStateOf(false) }
                Row(Modifier.padding(top = Pad.s8)) {
                    ZadOutlinedButton(onClick = {
                        restoreLocked.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                    }, Modifier.testTag("locked_restore")) { Text("استرجاع من نسخة احتياطية") }
                    Spacer(Modifier.width(Pad.s8))
                    ZadOutlinedButton(onClick = {
                        if (!confirmReinit) {
                            confirmReinit = true
                            note = "إعادة التهيئة بتفتح الحالة بلا حفظ جديد، والملفات القديمة بتتحفظ في سلة الحالة ومش بتتمسح. اضغط تاني للتأكيد."
                        } else { note = CryptoStore.reinitLocked(); confirmReinit = false }
                    }, Modifier.testTag("locked_reinit")) { Text(if (confirmReinit) "تأكيد إعادة التهيئة" else "إعادة تهيئة") }
                }
            }
            note?.let { Text(it, Modifier.testTag("sc_note")) }

            Text(StatusReport.text(), Modifier.testTag("status_report"))
            Text("سجل الأخطاء: ${synchronized(ErrLog.memory) { ErrLog.memory.size }} سطر", Modifier.testTag("sc_log"))
            Perf.last.entries.toList().takeLast(3).forEach { Text("${it.key}: ${it.value} مللي ثانية") }
        }
        // الإجراء الأساسي على الحافة السفلية: متاح والإبهام تحت، والتقرير بيتسكرول فوقه (G94).
        ZadBottomAction {
            ZadFilledButton(onClick = {
                busy = true; note = null
                scope.launch {
                    withContext(Dispatchers.IO) { Guard.safe("selfcheck", null) { SelfCheck.run(30, ctx) } }; busy = false
                }
            }, Modifier.testTag("run_check"), enabled = !busy) { Text(if (busy) "جارٍ الفحص…" else "ابدأ الفحص (٣٠ دورة)") }
        }
    }
}

/**
 * الملف المحمي بكلمة سر جسمه حاوية JSON فيها `"mode":"password"` (Backup.seal). بنكشفه من غير ما نحاول
 * نفتحه، عشان نسأل عن كلمة السر قبل أي محاولة فك.
 */
private fun sealedBody(text: String): Boolean {
    val body = text.substringAfter('\n', "").trimStart()
    return body.startsWith("{") && body.contains("\"mode\"") && body.contains("password")
}
