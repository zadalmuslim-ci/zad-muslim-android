/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad

/**
 * وضع قارئ للمكفوفين: نفس [Speaker] اللي القارئ بيستخدمه (`ReaderTools.kt`)، لكن الشاشة
 * بتقرأ **بالتتابع** آية بعد آية، والتنقّل زرارين كبيرين: السابق/التالي.
 *
 * مفيش صلاحيات جديدة ومفيش شبكة: المحرك هو محرك النظام (TTS)، ولو مش متاح الشاشة بتقول السبب
 * بالنص ([Speaker.reason]) بدل ما تسكت.
 *
 * المكفوف محتاج يعرف هو فين: العنوان بيقول اسم السورة ورقم الآية الجاهزة، ومربوط بـ`testTag`
 * عشان التست يقيسه — مش صوت بس.
 */
object BlindReaderData {

    /** السورة اللي هتتقرأ: فهرس آمن جوه قائمة المصحف. */
    fun index(size: Int, i: Int): Int = if (size <= 0) 0 else i.coerceIn(0, size - 1)

    /** وصف المقروء: «سورة البقرة · ٢٨٦ آية». */
    fun label(name: String, verses: Int): String = "سورة " + name + " · " + ar(verses) + " آية"

    /** الآية اللي هيبدأ منها: من أول السورة، أو من آية محددة. */
    fun from(ayah: Int, verses: Int): Int = if (verses <= 0) 0 else (ayah - 1).coerceIn(0, verses - 1)
}

@Composable
fun BlindReaderScreen() {
    val ctx = LocalContext.current
    val surahs = Data.quran
    var idx by remember { mutableIntStateOf(BlindReaderData.index(surahs.size, 0)) }
    var started by remember { mutableIntStateOf(-1) }
    val speaker = remember { Speaker(ctx) }
    DisposableEffect(Unit) { onDispose { speaker.release() } }
    val s = surahs.getOrNull(idx)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Pad.s16),
    ) {
        Text(
            "القراءة المتتابعة",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s12).testTag("blind_title"),
        )
        Text(
            if (s == null) "المصحف مش محمّل" else BlindReaderData.label(s.name, s.verses.size),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s6).testTag("blind_surah"),
        )
        Row(Modifier.fillMaxWidth()) {
            ZadTextButton({ idx = BlindReaderData.index(surahs.size, idx - 1); started = -1 }, modifier = Modifier.testTag("blind_prev")) { Text("السابق") }
            Spacer(Modifier.height(Pad.s4))
            ZadTextButton({ idx = BlindReaderData.index(surahs.size, idx + 1); started = -1 }, modifier = Modifier.testTag("blind_next")) { Text("التالي") }
        }
        ZadBottomAction(Modifier.padding(bottom = dockReserve())) {
            ZadFilledButton(
                {
                    if (s != null) {
                        started = idx
                        speaker.startParagraphs(s.verses, 0)
                    }
                },
                Modifier.fillMaxWidth().padding(vertical = Pad.s8).testTag("blind_play"),
            ) { Text("اقرأ بالتتابع من أول السورة") }
        }
        ZadTextButton({ speaker.stop(); started = -1 }, modifier = Modifier.testTag("blind_stop")) { Text("إيقاف") }
        Text(
            when {
                speaker.reason.isNotBlank() -> speaker.reason
                speaker.state == Speaker.State.SPEAKING -> "بيقرأ دلوقتي"
                started >= 0 -> "متوقف — اضغط «اقرأ بالتتابع» تاني"
                else -> "جاهز"
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s8).testTag("blind_state"),
        )
        if (s != null) {
            Text(
                s.verses.firstOrNull() ?: "",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s8).testTag("blind_first_verse"),
            )
        }
    }
}
