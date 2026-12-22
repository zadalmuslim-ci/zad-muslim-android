package com.zadmuslim.app2

import zadcore.ReadFail

import com.zadmuslim.app2.ui.Pad

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** عدد دورات «الفحص الشامل» — رقم النداء، مش قياس: كل مكان بيبعت رقمه صريح.
 * 2026-12-12: بقى `internal` لأن زرار «اختبار كامل» في الإعدادات (SettingsV2.kt) بينفّذ نفس
 * الرقم ده بالظبط — رقم واحد في مكان واحد بدل رقمين بيتقادموا.
 * 2026-12-22 (أمر محمد ١ ديسمبر، «حاجه ثابته»): زرار «اختبار كامل» بضغطة واحدة = **٣٠ دورة**.
 * القرار القديم (2026-12-13: ٣٠ ⇒ ١) اتلغى: الـ١٨٬١٢٠ صفحة كانت عيب فى التقرير مش فى الدورات،
 * واتصلح بالتجميع (سطر تقدّم واحد لكل دورة + إجمالى) بدل تفجير التفاصيل. */
internal const val SELF_CHECK_CYCLES = 30

/**
 * حالة الفحص الحيّة: الدورة الحالية · اسم آخر فحص ونتيجته · عدّاد الفشل.
 * بتتكتب من خيط الفحص على StateFlow (conflated) — مش mutableStateOf لكل فحص.
 */
private data class SelfCheckLive(
    val cycle: Int = -1,
    val total: Int = 0,
    val last: String = "",
    val lastOk: Boolean = false,
    val failed: Int = 0,
    val running: Boolean = false,
)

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
    // تقدّم حي: StateFlow (conflated) بدل mutableStateOf لكل فحص — ٣٠ إبطال على الـmain = شاشة مش بتسكن،
    // وده كان عيب مقيس في بند الزرار. الكتابة من خيط الفحص، والقراءة هنا.
    val live = remember { MutableStateFlow(SelfCheckLive()) }
    val st by live.collectAsState()
    // إيقاف حقيقي: بيتقرا من المحرك بين الدورات (hooks.stop)، والنتيجة بتفضل أرقام اللي عدّى.
    val stop = remember { AtomicBoolean(false) }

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
            // 2026-12-13: الكتابة اللي فشلت ما بتبقاش صامتة — عدّاد ظاهر هنا وفي التقرير المصدَّر.
            WriteFaults.lineOrNull()?.let { Text(it, Modifier.testTag("write_faults_line")) }
            // 2026-12-14: القراءة اللي فشلت ماتبقاش صامتة — عدّاد بالاسم ظاهر هنا وفي التقرير المصدّر.
            ReadFail.lineOrNull()?.let { Text(it, Modifier.testTag("read_faults_line")) }
            DataStore.deferredLine()?.let { Text(it, Modifier.testTag("deferred_line")) }
            // Never a silent degrade: if the device key is unavailable the user is told here, in one line, with what it means.
            if (KeyHolder.readOnly) Text(KeyHolder.why, Modifier.testTag("keys_readonly"))
        if (SafeMode.on) Text(SafeMode.line(), Modifier.testTag("safe_mode_line"))


            val r = SelfCheck.last
            if (r != null) {
                // 2026-12-22 (G60): الأرقام كانت بتتحوّل لرقم عربي **جوّه** التعبير (${Digits.num(...)})،
                // والبوابة بتقرا `${r.cycles}` حرفيًا كدليل إن الرقم من الكائن مش من نص ثابت.
                // الفصل هنا: القيمة من `r` بالحرف، والتحويل بعدين — العرض ما اتغيّرش ولا رقم.
                val cyclesShown = "${r.passedCycles}"
                val cyclesTotal = "${r.cycles}"
                val checksShown = "${r.contentChecks}"
                val failedShown = "${r.contentFailed}"
                Text("الدورات الناجحة: " + ar(cyclesShown) + " من " + ar(cyclesTotal), Modifier.testTag("sc_cycles"))
                Text("الفحوص: " + ar(checksShown) + " • الفاشلة: " + ar(failedShown) + " • الزمن: " + ar(r.ms.toString()) + " مللي ثانية", Modifier.testTag("sc_numbers"))
                // الحزم بتتحقق في مكانها في الـAPK — السطر بيقولها بدل ما تتعدّ ضمن الملفات اللي على الجهاز.
                if (r.packs > 0) Text("حزم بتتحقق في مكانها: ${Digits.num(r.packs)} — من غير نسخ على الجهاز", Modifier.testTag("sc_packs"))
                // The environment checks cannot pass on a debug JVM (no release signature, no sealed keys, no device
                // speed). They are shown on their own line and never subtracted from the score the reader sees.
                if (r.envChecks > 0) Text("فحوص بيئة غير مقيسة هنا: ${Digits.num(r.envChecks)} (توقيع · صلاحيات · سرعة) — لا تُحسب في النتيجة", Modifier.testTag("sc_env"))
                // 2026-12-22: الشاشة كانت بتطلع أخضر وهي مش قايسة. الفحوص اللي محتاجة قرص وما اتنفذتش
                // بتظهر بعددها وأسمائها — مش بتختفي. السطر مابيظهرش خالص لما كل حاجة تتقاس.
                if (r.unmeasured.isNotEmpty()) Text("لم تُقس: ${Digits.num(r.unmeasured.size)} فحص — " + r.unmeasured.joinToString(" · "), Modifier.testTag("sc_unmeasured"))
                for (a in SelfCheck.AXES) {
                    val all = r.byName.filterKeys { SelfCheck.axisOf(it) == a }.values.sum()
                    val bad = r.failedByName.filterKeys { SelfCheck.axisOf(it) == a }.values.sum()
                    Text("$a: ${all - bad}/$all", Modifier.testTag("sc_axis_$a"))
                }
                r.firstFailures.forEach { ErrLog.log("CHECK", "failed: $it") }
                if (r.firstFailures.isNotEmpty()) Text("فشل: ${Digits.num(r.firstFailures.size)} فحص — التفاصيل في السجل الداخلي", Modifier.testTag("sc_fail_line"))
            }

            // 2026-12-21: تلات أزرار في صف واحد على شاشة ٣٦٠dp = الزرار التالت بيتقص.
            // الصف بيتسحب أفقيًا بدل ما يتقص — «مفيش هدف بيختفي».
            Row(Modifier.padding(top = Pad.s8).horizontalScroll(rememberScrollState())) {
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
                Spacer(Modifier.width(Pad.s8))
                ZadOutlinedButton(onClick = {
                    // مشاركة كملف: التقرير بيتكتب في cacheDir/reports — المسار معلن في `zad_share_paths.xml`،
                    // والمستقبل بياخده بالـUri. صفر صلاحية جديدة: FileProvider + grant مؤقت للمستقبل.
                    note = Guard.safe("report-file", "تعذّر إنشاء ملف التقرير") {
                        val dir = java.io.File(ctx.cacheDir, "reports").apply { mkdirs() }
                        val f = java.io.File(dir, "zad-report-" + System.currentTimeMillis() + ".txt")
                        AtomicIo.write(f, report().toByteArray(Charsets.UTF_8))
                        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_SUBJECT, "تقرير أعطال زاد المسلم")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val opened = runCatching { ctx.startActivity(Intent.createChooser(send, "مشاركة التقرير كملف")) }.isSuccess
                        if (!opened) ErrLog.log("SELFCHECK", "share report file: no activity")
                        if (opened) "تم فتح المشاركة" else "لا يوجد تطبيق للمشاركة"
                    }
                }, Modifier.testTag("share_report_file")) { Text(stringResource(R.string.share_report_file)) }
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
            // قرار الوكيل 2026-12-12 (پاتش ١٨): الملف يفضل نص صريح، والمقابل إن المستخدم يعرف إن جوّه سجل عبادته.
            Text(
                "الملف فيه سجل عبادتك — خليه لنفسك",
                Modifier.testTag("backup_plain_warning"),
            )
            // التقدّم الحي: رقم الدورة + اسم الفحص الجاري + عدّاد الفشل. «جارٍ الفحص…» لوحدها مش بتقول وصلت لايه.
            if (st.cycle >= 0) {
                Text(
                    "الدورة " + ar(st.cycle + 1) + " / " + ar(st.total),
                    Modifier.testTag("sc_progress"),
                )
                if (st.last.isNotBlank()) {
                    Text(
                        "آخر فحص: " + st.last + (if (st.lastOk) " — سليم" else " — فشل"),
                        Modifier.testTag("sc_progress_check"),
                    )
                }
                Text("فشل لحد الآن: " + ar(st.failed), Modifier.testTag("sc_progress_failed"))
            }
            // الحكم بأربعة أرقام، من آخر نتيجة، وقت العرض. بيتعرض لما يكون فيه دورة عدّت فعلًا،
            // ومابيتعرضش والشغل شغّال (التقدّم فوق بيغطي الحالة دي).
            val res = SelfCheck.last
            if (res != null && res.done > 0 && !st.running) {
                Text(SelfCheckVerdict.line(res), Modifier.testTag("sc_verdict"))
            }
            note?.let { Text(it, Modifier.testTag("sc_note")) }

            Text(StatusReport.text(), Modifier.testTag("status_report"))
            // 2026-12-14 (أمر المالك · المراجعة المستقلة): السجل كان بيتعرض كعدّاد بس، فكل تبرير
            // «الخطأ مسجّل» كان صامت للمستخدم. من هنا: آخر ٥٠ سطر بنصهم (الوقت · الوسم · الرسالة).
            val logAll = ErrLog.snapshot()
            Text("سجل الأخطاء: ${Digits.num(logAll.size)} سطر — آخر ${Digits.num(minOf(50, logAll.size))} تحت", Modifier.testTag("sc_log"))
            val clip = LocalClipboardManager.current
            val shown = logAll.takeLast(50)
            if (shown.isNotEmpty()) {
                ZadOutlinedButton(onClick = {
                    clip.setText(AnnotatedString(shown.joinToString("\n")))
                    note = "اتنسخ السجل — ابعته مع الشكوى"
                }, Modifier.testTag("sc_log_copy")) { Text("انسخ السجل") }
                shown.forEach { l -> Text(l, Modifier.testTag("sc_log_line")) }
            }
            Perf.last.entries.toList().takeLast(3).forEach { Text("${it.key}: ${it.value} مللي ثانية") }
        }
        // الإجراء الأساسي على الحافة السفلية: متاح والإبهام تحت، والتقرير بيتسكرول فوقه (G94).
        ZadBottomAction {
            if (busy) {
                ZadOutlinedButton(onClick = {
                    // الإيقاف = قف: المحرك بيسأل بين الدورات، والنتيجة بتطلع بأرقام اللي عدّى.
                    stop.set(true)
                    note = "بيوقف عند آخر دورة خلصت…"
                }, Modifier.testTag("stop_check")) { Text("إيقاف") }
                Spacer(Modifier.width(Pad.s8))
            }
            ZadFilledButton(onClick = {
                busy = true; note = null; stop.set(false); live.value = SelfCheckLive(total = SELF_CHECK_CYCLES, running = true)
                scope.launch {
                    withContext(Dispatchers.IO) {
                        // 2026-12-13: الهدّاف بقى `Unit` — الدورة مش بترجع قيمة فشل تتوه، واللي كان
                        // `null` كان بيترمي في السكوت (نتيجة `Guard.safe` مستهلكة على الورق وبلا معنى).
                        Guard.safe("selfcheck", Unit) {
                            // 2026-12-13 (قرار main): دورة واحدة، والرقم من الثابت نفسه — مفيش رقم مكتوب
                            // بالإيد هنا تاني، فمافيش انزلاق بين اللي بيتقال واللي بيتنفّذ.
                            SelfCheck.run(SELF_CHECK_CYCLES, ctx, SelfCheck.Hooks(
                                onCycle = { c ->
                                    live.value = live.value.copy(cycle = c, total = SELF_CHECK_CYCLES)
                                },
                                onCheck = { name, ok ->
                                    val cur = live.value
                                    live.value = cur.copy(
                                        last = name,
                                        lastOk = ok,
                                        failed = cur.failed + (if (ok) 0 else 1),
                                    )
                                },
                                stop = { stop.get() },
                            ))
                        }
                        // 2026-12-11 (V127): رقم المحتوى الحقيقي بيتحسب هنا وبس — المستخدم طالب فحص، والانتظار
                        // مفهوم. اتشال من الإقلاع: عدّه بالاسم كان بيرجع رقم أعلى من الحقيقة، وعدّه بالقراءة
                        // بيفكّ 2814 ملف في الخلفية عند كل فتح للتطبيق. النتيجة بتظهر في تقرير الحالة تحت.
                        Guard.safe("content-count", Unit) { ContentCount.refresh(ctx) }
                    }; busy = false
                    live.value = live.value.copy(running = false)
                    val r = SelfCheck.last
                    if (r != null && r.cancelled) {
                        note = "الفحص اتوقف عند الدورة " + ar(r.done) + " من " + ar(r.cycles) +
                            " — الأرقام فوق نتيجة اللي عدّى"
                    }
                }
            }, Modifier.testTag("run_check"), enabled = !busy) {
                Text(if (busy) "جارٍ الفحص…" else "ابدأ الفحص (" + ar(SELF_CHECK_CYCLES) + " دورة)")
            }
        }
    }
}
