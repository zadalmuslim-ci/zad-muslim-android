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
            // 2026-12-12: الإنعاش التلقائي بعد وقوع — المستخدم يشوف إنه اشتغل ونتيجته، مش يعرف من السجل.
            CrashRevive.lastLine()?.let { Text(it, Modifier.testTag("auto_revive_line")) }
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
                // الحزم بتتحقق في مكانها في الـAPK — السطر بيقولها بدل ما تتعدّ ضمن الملفات اللي على الجهاز.
                if (r.packs > 0) Text("حزم بتتحقق في مكانها: ${r.packs} — من غير نسخ على الجهاز", Modifier.testTag("sc_packs"))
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
                        .onFailure {
                            // المستخدم بيتبلّغ بالفعل؛ بنسجّل السبب عشان «لا يوجد تطبيق» تبقى مش تشخيصًا كاذبًا.
                            ErrLog.log("SELFCHECK", "share report failed: " + it.javaClass.simpleName)
                            note = "لا يوجد تطبيق للمشاركة"
                        }
                }, Modifier.testTag("share_report")) { Text("مشاركة") }
            }

            // No cloud backup (allowBackup=false), so this is the only way settings and bookmarks travel to a new phone.
            // No new permission: the user picks the file, the app never sees a path it chose.
            Row(Modifier.padding(top = Pad.s8)) {
                val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                    if (uri == null) note = "لم يتم اختيار ملف" else scope.launch {
                        val ok = withContext(Dispatchers.IO) { Guard.safe("bak-save", false) {
                            ctx.contentResolver.openOutputStream(uri)?.use { it.write(BackupIo.exportBody().toByteArray()) }; true } }
                        note = if (ok) "تم تصدير الإعدادات والعلامات إلى الملف" else "فشل التصدير"
                    }
                }
                val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri == null) note = "لم يتم اختيار ملف" else scope.launch {
                        val text = withContext(Dispatchers.IO) { Guard.safe("bak-read", "") {
                            ctx.contentResolver.openInputStream(uri)?.let { i -> String(SafeRead.bytesOrNull(i, SafeRead.MAX_PACK) ?: ByteArray(0)) } ?: "" } }
                        note = if (text.isBlank()) "الملف مش بيتقرأ" else BackupIo.importBody(text)
                    }
                }
                ZadOutlinedButton(onClick = { save.launch("zad-backup.json") }, Modifier.testTag("export_settings")) { Text("تصدير الإعدادات") }
                Spacer(Modifier.width(Pad.s8))
                ZadOutlinedButton(onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, Modifier.testTag("import_settings")) { Text("استيراد الإعدادات") }
            }
            // قرار المالك 2026-12-12: الملف يفضل نص صريح (ملف مشفّر بكلمة سر بينساها = ضياع الورد للأبد)،
            // والمقابل إن المستخدم لازم يعرف إن اللي جوّه سجل عبادته قبل ما يبعته لحد.
            Text(
                "الملف فيه سجل عبادتك — خليه لنفسك",
                Modifier.testTag("backup_plain_warning"),
            )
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
                    withContext(Dispatchers.IO) {
                        Guard.safe("selfcheck", null) { SelfCheck.run(30, ctx) }
                        // 2026-12-11 (V127): رقم المحتوى الحقيقي بيتحسب هنا وبس — المستخدم طالب فحص، والانتظار
                        // مفهوم. اتشال من الإقلاع: عدّه بالاسم كان بيرجع رقم أعلى من الحقيقة، وعدّه بالقراءة
                        // بيفكّ 2814 ملف في الخلفية عند كل فتح للتطبيق. النتيجة بتظهر في تقرير الحالة تحت.
                        Guard.safe("content-count", Unit) { ContentCount.refresh(ctx) }
                    }; busy = false
                }
            }, Modifier.testTag("run_check"), enabled = !busy) { Text(if (busy) "جارٍ الفحص…" else "ابدأ الفحص (٣٠ دورة)") }
        }
    }
}
