/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.zadmuslim.app2.ui.Pad

/**
 * A boolean the toolbar toggles, with the setter that owns it.
 *
 * The four mutual-exclusion rules (map/note/dual, paper/ink) lived twice — once in
 * `ContentScreen.kt` and once in `ReaderSurface.kt` — so a fix to one of them had to be made twice.
 * They live here now, once, and the screens only supply state and a setter.
 */
class ToolToggle(val on: Boolean, val set: (Boolean) -> Unit)

/**
 * شريط أدوات القارئ: صفّان + سطر السبب + بطاقة الاقتباس + البحث + سطر العدد.
 *
 * واحد للشاشتين: شاشة الأرشيف (`ContentScreen`) وشاشة الكتاب (`BookReaderSurface`). اللي بيختلف
 * بينهم بقى وسائط: البادئة `tag`، ولون الحبر، ومسافة الصف الأول، وحشو البحث، ونص العنوان والعدد،
 * والزر الزايد (`extra`) اللي شاشة الأرشيف بتحطّه (صفحات). الشكل نفسه ما اتغيّرش: نفس التاجات،
 * نفس المسافات، نفس الترتيب.
 */
@Composable
fun ReaderToolbar(
    tag: String,
    tint: Color,
    quote: ToolToggle,
    map: ToolToggle,
    note: ToolToggle,
    dual: ToolToggle,
    ruler: ToolToggle,
    paper: ToolToggle,
    ink: ToolToggle,
    lock: ToolToggle,
    speaking: Boolean,
    onSpeak: () -> Unit,
    reason: String,
    quoteText: String,
    quoteSource: String,
    query: String,
    onQuery: (String) -> Unit,
    searchLabel: String,
    searchPad: Dp,
    countLine: String,
    extra: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Pad.s6),
        horizontalArrangement = Arrangement.spacedBy(Pad.s3),
    ) {
        ZadTextButton(onClick = { quote.set(!quote.on) }, modifier = Modifier.testTag(tag + "_quote")) {
            Text("اقتباس", color = tint, fontSize = Type.body)
        }
        ZadTextButton(onClick = {
            val next = !map.on; map.set(next); if (next) { note.set(false); dual.set(false) }
        }, modifier = Modifier.testTag(tag + "_map")) {
            Text("خريطة", color = tint, fontSize = Type.body)
        }
        ZadTextButton(onClick = {
            val next = !note.on; note.set(next); if (next) { map.set(false); dual.set(false) }
        }, modifier = Modifier.testTag(tag + "_note")) {
            Text("ملاحظة", color = tint, fontSize = Type.body)
        }
        ZadTextButton(onClick = {
            val next = !dual.on; dual.set(next); if (next) { map.set(false); note.set(false) }
        }, modifier = Modifier.testTag(tag + "_dual")) {
            Text("مزدوج", color = tint, fontSize = Type.body)
        }
        ZadTextButton(onClick = { ruler.set(!ruler.on) }, modifier = Modifier.testTag(tag + "_ruler")) {
            Text("مسطرة", color = tint, fontSize = Type.body)
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Pad.s6),
        horizontalArrangement = Arrangement.spacedBy(Pad.s3),
    ) {
        ZadTextButton(onClick = onSpeak, modifier = Modifier.testTag(tag + "_listen")) {
            Text(if (speaking) "إيقاف" else "استمع", color = tint, fontSize = Type.body)
        }
        ZadTextButton(onClick = {
            val next = !paper.on; paper.set(next); if (next) ink.set(false)
        }, modifier = Modifier.testTag(tag + "_paper")) {
            Text("ورق", color = tint, fontSize = Type.body)
        }
        ZadTextButton(onClick = {
            val next = !ink.on; ink.set(next); if (next) paper.set(false)
        }, modifier = Modifier.testTag(tag + "_ink")) {
            Text("حبر", color = tint, fontSize = Type.body)
        }
        // 2026-12-12 (`READER-PAPERTONE-UNWIRED`): لون الورق (كريمي · برشمان · ليلي) بقى له زرار هنا،
        // فبيظهر في قارئ الكتاب وفي الأرشيف مع بعض — الاتنين بيرسموا نفس الشريط. الضغطة بتكتب مش بتقرا بس.
        ZadTextButton(onClick = {
            val all = PaperTone.ALL
            val i = all.indexOf(PaperTone.current)
            PaperTone.set(all[(i + 1) % all.size])
        }, modifier = Modifier.testTag(tag + "_tone")) {
            Text(PaperTone.current.label, color = tint, fontSize = Type.body)
        }
        ZadTextButton(onClick = { lock.set(!lock.on) }, modifier = Modifier.testTag(tag + "_lock")) {
            Text(if (lock.on) "قفل" else "مفتوح", color = tint, fontSize = Type.body)
        }
        extra?.invoke()
    }
    if (reason.isNotEmpty()) {
        Text(reason, color = tint, fontSize = Type.caption,
            modifier = Modifier.padding(horizontal = Pad.s12).testTag(tag + "_listen_reason"))
    }
    if (quote.on) {
        QuoteCardView(
            quote = quoteText, source = quoteSource,
            modifier = Modifier.padding(horizontal = Pad.s12).testTag(tag + "_quote_card")
        )
    }
    OutlinedTextField(
        textStyle = AppFont.fieldTextStyle(),
        value = query,
        onValueChange = onQuery,
        label = { Text(searchLabel) },
        singleLine = true,
        modifier = Modifier.zadFieldGlass().fillMaxWidth().padding(horizontal = searchPad).testTag(tag + "_search")
    )
    Text(countLine, color = tint, fontSize = Type.caption,
        modifier = Modifier.padding(horizontal = Pad.s12, vertical = Pad.s4).testTag(tag + "_count"))
}
