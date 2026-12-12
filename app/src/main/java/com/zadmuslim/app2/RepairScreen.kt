/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import com.zadmuslim.app2.ui.Pad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * شاشة «الإصلاح والإنعاش» — 2026-12-12 (طلب المالك: «بعد ما يعمل، إنعاش فورى»).
 *
 * **الوصلة الوحيدة اليدوية للإنعاش.** [Revive] كان مكتوب ومتست ومش بيتنادى من التطبيق خالص
 * (صفر مستهلك في `app/src/main` غير ملفه)، فالتقرير كان بيقول «الإنعاش جاهز» وهو مش موصول.
 * الشاشة دي بتنده الاتنين فعلًا: [RepairPass.run] بعدين [Revive.run].
 *
 * **الإنعاش ما بيعملش أوتوماتيك بعد الإيقاف.** الإيقاف = قف: اللي اتصلح اتصلح والباقي ما اتلمسش،
 * والزرار بيتحوّل لـ«كمّل الإنعاش» والمستخدم هو اللي يقرر.
 *
 * **مفيش رقم مؤلَّف:** [RepairPass.Progress] جايبه إجماليه من النداء نفسه، و[Revive.Step] **مفيش معاه
 * إجمالي**، فسطر الإنعاش بيقول «الخطوة ٣» وخلاص — مش «٣ من ٧».
 */
object RepairUi {

    /** الإصلاح المعزّز بيمشى ١٥٠ دورة. الصف العادى في الإعدادات بيمشى دورة واحدة — كل نداء بيقول رقمه. */
    const val ENHANCED_CYCLES = 150

    /** أسماء خطوات الإنعاش بالعربي. الخطوة اللي مش في الجدول بتتعرض باسمها زي ما جت، مش «خطوة». */
    private val STEP_AR = mapOf(
        "content" to "المحتوى",
        "derived" to "الملفات المشتقة",
        "prayer" to "المواقيت والمنبهات",
        "settings" to "الإعدادات",
        "cache" to "الكاش",
        "userdata" to "ملفات المستخدم",
        "ui" to "الواجهة",
    )

    fun stepLabel(name: String): String = STEP_AR[name] ?: name

    /**
     * سطر الأعداد بلغة المستخدم، مش لغة المهندس: «بيتفحص <عدد> ملف و<عدد> حزم».
     * الأرقام بتيجي من المصدر ([RepairPass.onDiskCount] و[RepairPass.inPlaceCount]) وقت العرض.
     */
    fun countsLine(onDisk: Int, inPlace: Int): String =
        "بيتفحص " + ar(onDisk) + " ملف و" + ar(inPlace) + " حزم"

    /** سطر التقدّم وقت الإنعاش: الخطوة رقم كذا — **بلا مقام**، لأن المحرك مش بيقول إجمالي. */
    fun reviveProgress(index: Int, stepName: String): String =
        "بينعش — الخطوة " + ar(index) + " · " + stepLabel(stepName)

    /** زرار الإنعاش: بعد الإيقاف بيبقى «كمّل الإنعاش». الإيقاف = قف، والإنعاش قرار المستخدم. */
    fun reviveLabel(repairStopped: Boolean): String = if (repairStopped) "كمّل الإنعاش" else "إنعاش"

    /** ملفات المستخدم اللي الإنعاش ممنوع يغيّرها: المخزن المشفّر + لوحة العدّادات. */
    /**
     * أسماء ملفات داخلية **مش بيانات مستخدم**: مانيفست HMAC (`data.sums`) وفهرس الصفحات المشتق
     * (`derived_pages.idx`). القاعدة في مكان واحد عشان تتقاس، مش تتكرر في كل مستدعي.
     */
    private val NOT_USER_STATE = setOf("data.sums", "derived_pages.idx")

    /** هل الاسم ده بيانات مستخدم؟ **الملف الداخلي مش بيانات مستخدم، حتى لو قاعد في نفس المجلد.** */
    fun isUserStateName(name: String): Boolean =
        name !in NOT_USER_STATE && !name.endsWith(".pack")

    fun userStateFiles(ctx: Context): List<File> {
        val files = ArrayList<File>()
        if (CryptoStore.ready) {
            CryptoStore.dir.listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.let { files.addAll(it) }
        }
        File(ctx.filesDir, "state.seq").takeIf { it.isFile }?.let { files.add(it) }
        return files.filter { isUserStateName(it.name) }
    }

    /** ملخص الإنعاش: كل خطوة باسمها ونتيجتها وملاحظتها. المستحيل بيتقال مستحيل، مش «فشل» مجهول. */
    fun reviveLine(r: Revive.Report): String {
        val okN = r.steps.count { it.ok }
        val sb = StringBuilder()
        sb.append("== الإنعاش ==").append('\n')
        sb.append("الخطوات: ").append(r.steps.size).append(" · نجحت: ").append(okN)
            .append(" · فشلت: ").append(r.steps.size - okN).append(" · الزمن: ").append(r.ms).append(" مللي ثانية").append('\n')
        for (s in r.steps) {
            sb.append(if (s.ok) "✓ " else "✗ ").append(stepLabel(s.name))
            if (s.note.isNotBlank()) sb.append(" — ").append(s.note)
            sb.append('\n')
        }
        return sb.toString()
    }

    /** التقرير اللي بيتنسخ: اللي اشتغل بس. قسم مالوش نتيجة ما بيتكتبش. */
    fun report(repair: RepairPass.Report?, revive: Revive.Report?): String = buildString {
        if (repair != null) append(repair.full())
        if (revive != null) append(reviveLine(revive))
    }
}

@Composable
fun RepairScreen() {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val main = remember { Handler(Looper.getMainLooper()) }

    var busy by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var repair by remember { mutableStateOf(RepairPass.last) }
    var revive by remember { mutableStateOf<Revive.Report?>(null) }
    // علامة الإيقاف بتتقري من خيط الشغل، فمش state: AtomicBoolean.
    val stop = remember { AtomicBoolean(false) }

    val stopped = repair?.stopped == true
    val report = RepairUi.report(repair, revive)

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(Pad.s16).verticalScroll(rememberScrollState())
        ) {
            Text("الإصلاح والإنعاش", style = MaterialTheme.typography.titleMedium)

            Text(
                "الإصلاح المعزّز بيمشى " + ar(RepairUi.ENHANCED_CYCLES) + " دورة على الملفات المشحونة، "
                    + "وبعدها الإنعاش بيراجع سبع خطوات ويتأكد إن ملفاتك ما اتغيّرتش.",
                Modifier.testTag("repair_intro"),
            )

            // الأعداد بتظهر بعد ما المستخدم يدوس «فحص» بس — قبل كده السطر بيدّي إحساس إن فيه حاجة
            // بتحصل من غير ما يعمل حاجة. والأرقام من المصدر وقت العرض، مش مكتوبة.
            repair?.let { r ->
                Text(
                    RepairUi.countsLine(RepairPass.onDiskCount, RepairPass.inPlaceCount),
                    Modifier.testTag("repair_counts"),
                )
                Text(r.line(), Modifier.testTag("repair_line"))
                Text("الفحوص: " + ar(r.checks) + " · الفاشلة: " + ar(r.failed), Modifier.testTag("repair_checks"))
            }

            phase?.let { Text(it, Modifier.testTag("repair_phase")) }

            revive?.let { r ->
                Text(RepairUi.reviveLine(r), Modifier.testTag("revive_report"))
            }

            note?.let { Text(it, Modifier.testTag("repair_note")) }
        }

        ZadBottomAction {
            if (busy) {
                ZadOutlinedButton(
                    onClick = {
                        // إيقاف حقيقي: المحرك بيسأل isCancelled بين الدورات، مش زر شكله إيقاف.
                        stop.set(true)
                        note = "بيوقف عند آخر دورة خلصت…"
                    },
                    Modifier.testTag("repair_stop"),
                ) { Text("إيقاف") }
            } else {
                ZadFilledButton(
                    onClick = {
                        busy = true; note = null; phase = null; stop.set(false); revive = null
                        scope.launch {
                            val r = withContext(Dispatchers.IO) {
                                RepairPass.run(
                                    cycles = RepairUi.ENHANCED_CYCLES,
                                    ctx = ctx,
                                    onProgress = { p ->
                                        main.post {
                                            phase = "إصلاح — دورة " + ar(p.cycle) + " من " + ar(p.total) +
                                                " · اتصلح " + ar(p.repaired)
                                        }
                                    },
                                    isCancelled = { stop.get() },
                                )
                            }
                            repair = r
                            phase = null
                            busy = false
                            if (r.stopped) note = "الإصلاح وقف — اللي اتصلح اتصلح، والباقي ما تلمسش"
                        }
                    },
                    Modifier.testTag("repair_run"),
                    enabled = !busy,
                ) { Text("إصلاح معزّز (" + ar(RepairUi.ENHANCED_CYCLES) + " دورة)") }

                Spacer(Modifier.width(Pad.s8))

                // 2026-12-12 (قاعدة آبل ٤): فعل بطل واحد. «إصلاح معزّز» هو الأساسي (ممتلئ)،
                // و«إنعاش» خطوة تانية اختيارية ⇒ ثانوي (محدّد). المنطق زي ما هو، الترتيب البصري بس.
                ZadOutlinedButton(
                    onClick = {
                        busy = true; note = null; phase = null
                        scope.launch {
                            val userData = RepairUi.userStateFiles(ctx)
                            val steps = intArrayOf(0)
                            val r = withContext(Dispatchers.IO) {
                                Revive.run(
                                    ctx = ctx,
                                    onProgress = { s ->
                                        steps[0] = steps[0] + 1
                                        val i = steps[0]
                                        main.post { phase = RepairUi.reviveProgress(i, s.name) }
                                    },
                                    // مفيش reload من هنا: إعادة تحميل المحتوى مسار MainActivity، والخطوة بتتحقق من الحالة القايمة.
                                    reload = null,
                                    userData = userData,
                                )
                            }
                            revive = r
                            phase = null
                            busy = false
                            val failed = r.failed.size
                            note = if (failed == 0) "الإنعاش خلص: كل الخطوات نجحت"
                            else "الإنعاش خلص وفيه " + ar(failed) + " خطوة ما نجحتش — التفاصيل تحت"
                        }
                    },
                    Modifier.testTag("revive_run"),
                    enabled = !busy,
                ) { Text(RepairUi.reviveLabel(stopped)) }
            }
        }

        Row(Modifier.padding(horizontal = Pad.s16, vertical = Pad.s8)) {
            ZadOutlinedButton(
                onClick = {
                    clip.setText(AnnotatedString(report))
                    note = "تم نسخ التقرير"
                },
                Modifier.testTag("repair_copy"),
                enabled = report.isNotBlank(),
            ) { Text("نسخ التقرير") }
        }
    }
}
