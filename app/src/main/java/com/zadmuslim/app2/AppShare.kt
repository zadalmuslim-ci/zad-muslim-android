/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * مشاركة التطبيق — حاجتين منفصلتين، والفرق بينهم مقصود:
 *  · **النص** ([shareText]): دعوة قصيرة + رابط التطبيق لو فيه رابط معلن.
 *  · **الملف** ([ApkShare]): الـAPK نفسه، عشان يتثبّت على تليفون تاني (بلوتوث · Nearby Share · SHAREIT…).
 *
 * الرابط ثابت واحد ([LINK]) بيتغيّر مع كل إصدار: مفيش رابط مبني جوّه الكود.
 * **ولو مفيش رابط معلن، النص بيقول البديل** ([NO_LINK]) بدل ما يبعت دعوة بلا أي طريقة للوصول للتطبيق.
 * (كان بيشارك الدعوة لوحدها: رسالة بتوعد بتطبيق ومفيش وراها حاجة — قرار ١٢ ديسمبر ٢٠٢٦.)
 *
 * **قبل ما الزرار يفتح الشير** الشاشة بتقول الحجم الحقيقي للملف وحكم كل قناة عليه ([ApkShare.adviceLines])،
 * ولو مفيش قناة قبلت الملف فيه مسار بديل: نسخة في التنزيلات، بتتقارن بصمتها بالأصل قبل ما تتحسب محفوظة.
 *
 * **صفر نص عربي مكتوب جوّه الكومپوزابل**: كل كلام الشاشة في [AppShareTexts].
 */
object AppShareTexts {
    const val TITLE = "شارك التطبيق"
    const val NO_LINK = "الرابط مش متظبط في هذه النسخة، فالنص بيتشارك ببديل واضح مش برابط غلط."
    const val FAILED = "مفيش تطبيق على الجهاز بيقدر يستقبل المشاركة."
    const val TEXT_BUTTON = "مشاركة النص"
    const val APK_BUTTON = "مشاركة البرنامج (APK)"
}

object AppShare {

    /** رابط التطبيق المعلن. فاضي = مفيش رابط منشور، والنص بيقول البديل ([NO_LINK]). */
    const val LINK = ""

    const val INVITE = "«زاد المسلم» — تطبيق إسلامي كامل يعمل بلا إنترنت: مصحف وتفسير وحديث وفقه وأذكار وحفظ، عربي بالكامل، بلا إعلانات وبلا حسابات."

    /** سطر البديل لما مفيش رابط معلن — مفيد للمستقبل، مش شرح لداخل التطبيق. */
    const val NO_LINK = "النسخة الكاملة بتتشارك كملف APK — لو عايزها قولّي وأبعتهالك."

    /** النص اللي بيتشارك فعلًا. دالة نقية عشان تتقاس على JVM. */
    fun shareText(link: String = LINK): String =
        if (link.isBlank()) INVITE + "\n" + NO_LINK else INVITE + "\n" + link

    /** هل فيه رابط معلن؟ الشاشة بتقولها بالنص بدل ما توعد برابط مش موجود. */
    fun hasLink(link: String = LINK): Boolean = link.isNotBlank()

    /** بيفتح قائمة مشاركة النظام للنص. `false` لو مفيش تطبيق بيستقبل — الشاشة بتقول للمستخدم مش بتقع. */
    fun share(ctx: Context, link: String = LINK): Boolean {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText(link))
        }
        return try {
            ctx.startActivity(Intent.createChooser(i, ApkShareTexts.CHOOSER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: android.content.ActivityNotFoundException) {
            // الشاشة بتقول «فشلت المشاركة» — والسبب (مفيش تطبيق / رفض أمني) بيتسجّل بدل ما يضيع.
            ErrLog.log("SHARE", "no activity for share: " + e.javaClass.simpleName)
            false
        } catch (e: SecurityException) {
            ErrLog.log("SHARE", "share blocked: " + e.javaClass.simpleName)
            false
        }
    }
}

/**
 * شاشة «شارك التطبيق»: حجم ملف البرنامج وحكم كل قناة عليه ظاهرين **قبل** الضغط، والنص اللي هيتشارك
 * ظاهر كمان، والزرارين في شريط الإجراء السفلي — في مدى الإبهام، وكل واحد بيقول نتيجته بسطر تحته.
 */
@Composable
fun ShareAppScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var fail by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var facts by remember { mutableStateOf<ApkFacts?>(null) }
    var decision by remember { mutableStateOf<ApkDecision?>(null) }
    var apkLine by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var savedUri by remember { mutableStateOf<Uri?>(null) }

    // القياس الخفيف (بلا بصمة) عند فتح الشاشة: الحجم والتوقيع، عشان الكلام يبقى قدام المستخدم قبل الضغط.
    LaunchedEffect(Unit) {
        val r = withContext(Dispatchers.IO) { ApkShare.check(ctx) }
        facts = r.first
        decision = r.second
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ApkShare.MIME)) { target ->
        val f = facts
        if (target == null) {
            note = ApkShareTexts.SAVE_FAILED
        } else if (f == null || f.path.isBlank()) {
            note = ApkShareTexts.NO_FILE
        } else {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    val src = File(f.path)
                    ApkShare.saveCopy(ctx, target, src, ApkShare.sha256OfFile(src))
                }
                savedUri = if (ok) target else null
                note = if (ok) ApkShareTexts.SAVED else ApkShareTexts.SAVE_MISMATCH
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Pad.s16),
    ) {
        Text(
            AppShareTexts.TITLE,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s12).testTag("share_title"),
        )
        facts?.let { f ->
            ApkShare.adviceLines(f.bytes).forEachIndexed { i, line ->
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s3).testTag("share_apk_line_" + i),
                )
            }
            Text(
                ApkShareTexts.saveLine(ApkShare.fileName()),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s3).testTag("share_apk_save_line"),
            )
        }
        decision?.let { d ->
            Text(
                d.line,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s6).testTag("share_apk_state"),
            )
        }
        note?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s4).testTag("share_apk_note"),
            )
        }
        savedUri?.let { u ->
            ZadOutlinedButton(
                onClick = { if (!ApkShare.install(ctx, u)) note = ApkShareTexts.INSTALL_FAILED },
                modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s4).testTag("share_apk_install"),
            ) { Text(ApkShareTexts.INSTALL_BUTTON) }
        }
        Text(
            AppShare.shareText(),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s8).testTag("share_text"),
        )
        if (!AppShare.hasLink()) {
            Text(
                AppShareTexts.NO_LINK,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s6).testTag("share_no_link"),
            )
        }
        if (fail) {
            Text(
                AppShareTexts.FAILED,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s6).testTag("share_fail"),
            )
        }
        ZadBottomAction(Modifier.padding(bottom = dockReserve())) {
            ZadFilledButton(
                onClick = {
                    // القرار اتاخد عند فتح الشاشة؛ الـprepare بيعيد القياس بالبصمة قبل الشير.
                    if (!busy) {
                        busy = true
                        apkLine = ApkShareTexts.PREPARING
                        scope.launch {
                            val p = withContext(Dispatchers.IO) { ApkShare.prepare(ctx) }
                            busy = false
                            apkLine = when (p) {
                                is ApkShare.Prep.Ok -> ApkShare.open(ctx, p.uri) ?: ApkShareTexts.OPENED
                                is ApkShare.Prep.Fail -> p.why
                            }
                        }
                    }
                },
                modifier = Modifier.weight(1f).padding(vertical = Pad.s8).testTag("share_apk"),
                enabled = !busy && decision?.shareable == true,
                kind = HapticKind.COMMIT,
            ) { Text(if (busy) ApkShareTexts.PREPARING else AppShareTexts.APK_BUTTON) }
            Spacer(Modifier.width(Pad.s8))
            ZadOutlinedButton(
                onClick = { save.launch(ApkShare.fileName()) },
                modifier = Modifier.weight(1f).padding(vertical = Pad.s8).testTag("share_apk_save"),
                enabled = decision?.shareable == true,
            ) { Text(ApkShareTexts.SAVE_BUTTON) }
        }
        ZadBottomAction(Modifier.padding(bottom = Pad.s4)) {
            ZadOutlinedButton(
                onClick = { fail = !AppShare.share(ctx) },
                modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s4).testTag("share_go"),
            ) { Text(AppShareTexts.TEXT_BUTTON) }
        }
        apkLine?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s6).testTag("share_apk_result"),
            )
        }
    }
}
