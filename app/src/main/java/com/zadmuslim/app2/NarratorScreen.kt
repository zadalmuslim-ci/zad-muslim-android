/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import zadcore.IsnadGraph
import zadcore.NarratorCard
import zadcore.NarratorCards

/**
 * شاشة الراوي: بطاقة [NarratorCard] جاهزة، وتحتها أحاديثه من فهرس الرواة.
 *
 * كل كلام عربي هنا **جاي من البطاقة** (`dateLabel` · `datePhrase` · `sourceLine` · `hadithsLabel`) —
 * مفيش جملة مكتوبة في الكومپوزابل ومفيش خانة بتتسيب فاضية. النص الوحيد اللي مش من البطاقة هو زرار الرجوع.
 *
 * اللي مش هنا: الرسم. السلسلة بتترسم بـ[IsnadGraphView] من [IsnadGraph] في شاشة الحديث، لأن الرسم
 * بيخصّ سند حديث واحد؛ شاشة الراوي بتعرض أحاديثه مش سنده.
 */
@Composable
fun NarratorScreen(
    name: String,
    onBack: () -> Unit,
    onOpenHadith: (book: Int, row: Int) -> Unit,
) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var card by remember(name) { mutableStateOf<NarratorCard?>(null) }
    var rows by remember(name) { mutableStateOf<List<Pair<String, IntArray>>>(emptyList()) }

    LaunchedEffect(name) {
        card = withContext(Dispatchers.IO) { NarratorCardsApp.of(name) }
        rows = withContext(Dispatchers.IO) { NarratorCardsApp.hadithRows(name) }
    }

    val c = card
    LazyColumn(
        Modifier.fillMaxSize().testTag("narrator_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "back") {
            ZadTextButton(onBack, Modifier.testTag("narrator_back")) { Text("رجوع") }
        }
        item(key = "title") {
            ZadLargeTitle(c?.name ?: name, d, p, tag = "narrator_title")
        }
        if (c != null) {
            item(key = "date") {
                Text(
                    c.dateLabel,
                    style = ZadStyle(ZadIdentity.Role.TITLE, d),
                    modifier = Modifier.testTag("narrator_date"),
                )
            }
            val phrase = c.datePhrase
            if (phrase != null) {
                item(key = "phrase") {
                    Text(
                        phrase,
                        style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                        modifier = Modifier.testTag("narrator_date_phrase"),
                    )
                }
            }
            item(key = "source") {
                Text(
                    c.sourceLine,
                    style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                    modifier = Modifier.testTag("narrator_source"),
                )
            }
            item(key = "count") {
                Text(
                    c.hadithsLabel,
                    style = ZadStyle(ZadIdentity.Role.LABEL, d),
                    modifier = Modifier.testTag("narrator_count"),
                )
            }
            items(rows.size, key = { i -> "h" + i }) { i ->
                val book = rows[i].first
                val ref = rows[i].second
                ZadListRow(
                    d, p,
                    NarratorCards.hadithLabel(book, ref[2]),
                    book,
                    tag = "narrator_h_" + i,
                    showDivider = i != rows.size - 1,
                    onClick = { onOpenHadith(ref[0], ref[1]) },
                )
            }
        }
    }
}

/**
 * رسم السلسلة: دايرة لكل راوٍ وخط بين كل راوٍ واللي بعده، من [IsnadGraph] — نفس النموذج المقيس في
 * `IsnadGraphTest` (دمج بلا دورة، صفر اسم مش من النص). الاسم كما كتبه المصنف، ومفيش رتبة ولا حكم هنا.
 */
@Composable
fun IsnadGraphView(graph: IsnadGraph, d: ZadIdentity.Direction, p: ZadIdentity.Palette, tag: String) {
    Column(Modifier.testTag(tag)) {
        for (i in 0 until graph.nodeCount) {
            val n = graph.nodes[i]
            Text(
                "● " + n.name,
                style = ZadStyle(ZadIdentity.Role.LABEL, d),
                modifier = Modifier.testTag(tag + "_n_" + i),
            )
            if (i != graph.nodeCount - 1) {
                Text("│", style = ZadStyle(ZadIdentity.Role.CAPTION, d))
            }
        }
    }
}
