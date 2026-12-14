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
    onOpenHadith: ((bookId: String, row: Int) -> Unit)? = null,
    // نقطة حقن للتست: الشاشة بتقرا الصفوف من هنا بدل الأصول، فالسبب الفاضي بيتست بلا فهرس مكسور.
    rowsSource: (String) -> List<NarratorCardsApp.Row> = NarratorCardsApp::hadithRows,
) {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var card by remember(name) { mutableStateOf<NarratorCard?>(null) }
    var rows by remember(name) { mutableStateOf<List<NarratorCardsApp.Row>>(emptyList()) }
    // 2026-12-14 (أمر المالك): سبب القايمة الفاضية بيتعرض، مش يتكتب في مكان مستخبي.
    var emptyReason by remember(name) { mutableStateOf<String?>(null) }

    LaunchedEffect(name) {
        card = withContext(Dispatchers.IO) { NarratorCardsApp.of(name) }
        rows = withContext(Dispatchers.IO) { rowsSource(name) }
        emptyReason = NarratorCardsApp.lastFailure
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
            // نفس نص البروب بالحرف: الشاشة والبروب بيقروا [NarratorCards.NO_NAME] مش نسختين.
            ZadLargeTitle(c?.name ?: if (name.isBlank()) NarratorCards.NO_NAME else name, d, p, tag = "narrator_title")
        }
        // القايمة فاضية لسبب معلن: السطر بيظهر فوقها بدل ما الشاشة تبان «الراوي مالهوش أحاديث».
        val reason = emptyReason
        if (rows.isEmpty() && reason != null) {
            item(key = "empty_reason") {
                Text(
                    reason,
                    style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                    modifier = Modifier.testTag("narrator_empty_reason"),
                )
            }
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
            // الفهرس بيغطي كتب أكتر من اللي التطبيق بيشحن لها قارئ. الصف اللي كتابه مش في النسخة
            // بيتعرض بالنص «غير متوفر في النسخة» وبلا ضغط — باب بيوعد ومش بيفتح أسوأ من مفيش باب.
            items(rows.size, key = { i -> "h" + i }) { i ->
                val r = rows[i]
                val open = onOpenHadith
                ZadListRow(
                    d, p,
                    NarratorCards.hadithLabel(r.label, r.num),
                    if (r.bookId.isEmpty()) NarratorCards.NOT_SHIPPED else null,
                    tag = "narrator_h_" + i,
                    showDivider = i != rows.size - 1,
                    // الضغط بس لما يكون فيه كتاب مشحون **و** فيه معالج: صفر `!!` (G8).
                    onClick = if (open != null && r.bookId.isNotEmpty()) ({ open(r.bookId, r.row) }) else null,
                )
            }
        }
    }
}

/**
 * رسم السلسلة: عقدة لكل راوٍ وخط بين كل عقدة واللي بعدها، من [IsnadGraph] — نفس النموذج المقيس في
 * `IsnadGraphTest` (دمج بلا دورة، صفر اسم مش من النص). الاسم وصيغة الأداء زي ما المصنف كتبهم،
 * ومفيش رتبة ولا حكم هنا.
 *
 * الضغط على عقدة بيفتح حالها من [Rijal] (أو السطر الصريح إن مفيش ترجمة)، والزرار اللي تحتها
 * بيفتح شاشة الراوي بالاسم ده نفسه. الرسم ده هو اللي بيرسم سلسلة السند في شاشة الحديث.
 */
@Composable
fun IsnadGraphView(
    graph: IsnadGraph,
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    tag: String,
    open: Int,
    onNode: (Int) -> Unit,
    onOpenCard: (String) -> Unit,
) {
    Column(Modifier.testTag(tag)) {
        for (i in 0 until graph.nodeCount) {
            val n = graph.nodes[i]
            ZadListRow(
                d, p,
                ar("${i + 1}") + ". " + n.name,
                n.via,
                tag = tag + "_n_" + i,
                showDivider = i != graph.nodeCount - 1,
                onClick = { onNode(i) },
            )
            if (open == i) {
                Text(
                    Rijal.lineFor(n.name),
                    style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                    modifier = Modifier.testTag(tag + "_n_" + i + "_state"),
                )
                ZadTextButton({ onOpenCard(n.name) }, Modifier.testTag(tag + "_n_" + i + "_card")) {
                    Text("بطاقة الراوي")
                }
            }
            if (i != graph.nodeCount - 1) {
                Text(
                    "│",
                    style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                    modifier = Modifier.testTag(tag + "_edge_" + i),
                )
            }
        }
    }
}
