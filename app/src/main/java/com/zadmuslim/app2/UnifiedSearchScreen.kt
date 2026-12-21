/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.zad.search.LexicalSearch
import zadcore.search.SearchHit
import zadcore.search.SearchResult
import zadcore.search.Snippet

/**
 * بحث واحد في كل حاجة: كتب المكتبة (٣١٦ كتابًا) + محتوى التطبيق المشحون.
 *
 * التبويب الأول **بحث الكتب**: محرك [CorpusSearchIndex] بيرجّع الفقرة نفسها — اسم الكتاب، الجزء، رقم الفقرة،
 * ومقتطف حوالي أول كلمة مطابقة بتلوين. الضغط على نتيجة بيفتح الموضع: الفقرة كاملة بحروفها وتشكيلها في
 * سياقها (اللي قبلها واللي بعدها)، ومنه زرار «افتح في المكتبة».
 *
 * التبويب التاني هو البحث القديم في محتوى التطبيق ([ZadIndex]) زي ما كان — ما اتغيّرش، ومكانه جنب الجديد
 * عشان المستخدم ما يفقدش حاجة كان بيستخدمها.
 *
 * كل البحث والبناء على خيوط خلفية: الشاشة بترسم الحالة اللي وصلت (بجهّز/بدوّر/عدد النتايج)، ومفيش قراءة
 * ٣٠٠ ميجا ولا فك ضغط جزء على الـmain.
 */
@Composable
fun UnifiedSearchScreen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)
    var tab by remember { mutableIntStateOf(0) }
    var q by remember { mutableStateOf("") }

    // فهرس الكتب: بيبدأ مرة واحدة، وبيستنى نص فهرس المكتبة (١٩ ميجا) لو لسه بيتقرأ.
    LaunchedEffect(Unit) {
        // 2026-12-13: الفهرس خرج من الـAPK — مفيش نص بنستناه، فالحلقة اللي كانت بتدوّر ١٥ ثانية اتشالت.
        val js = Assets.oiIndexOrStart()
        withContext(Dispatchers.IO) { CorpusSearchIndex.ensure(Oi.load(Assets.oi), js) }
    }

    // 2026-12-20: الطبقة اللفظية فوق البحث القديم — الفهرس بيتبني مرة واحدة (`LexicalLayer.ensure`).
    // لو رجّعت نتايج تتعرض، ولو رجّعت صفر البحث القديم بيفضل زي ما هو.
    val lexCtx = androidx.compose.ui.platform.LocalContext.current
    var lexHits by remember { mutableStateOf<List<LexicalSearch.Hit>>(emptyList()) }
    var lexReady by remember { mutableStateOf(false) }
    var lexFault by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        lexReady = withContext(Dispatchers.IO) { LexicalLayer.ensure(lexCtx) }
        if (!lexReady) lexFault = LexicalLayer.faultReason()
    }

    // بحث الكتب
    var corpusResult by remember { mutableStateOf<SearchResult?>(null) }
    // 2026-12-11: فشل الاستعلام مش «مفيش نتايج». بيتخزن لوحده عشان الشاشة تقول «البحث مش شغال».
    var corpusFault by remember { mutableStateOf<String?>(null) }
    var corpusBusy by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<SearchHit?>(null) }
    var openLines by remember { mutableStateOf<List<String>?>(null) }
    // 2026-12-11 (مسحة): فشل قراءة نص الموضع كان بيتعرض «بقرأ…» للأبد — انتظار بلا نهاية مكان رسالة.
    var openFault by remember { mutableStateOf(false) }
    val indexState = CorpusSearchIndex.state
    LaunchedEffect(q, tab, indexState) {
        if (tab != 0) return@LaunchedEffect
        if (q.trim().length < 2 || indexState !is CorpusSearchIndex.State.Ready) {
            corpusResult = null; corpusBusy = false; return@LaunchedEffect
        }
        corpusBusy = true
        var threw: Throwable? = null
        corpusResult = withContext(Dispatchers.IO) {
            try {
                CorpusSearchIndex.search(q)
            } catch (e: Throwable) {
                // بحث بيرمي استثناء كان بيظهر «صفر نتيجة» — والفرق بين «مفيش نتايج» و«البحث وقع» هو كل حاجة.
                ErrLog.log("SEARCH", "corpus search threw: " + e.javaClass.simpleName)
                threw = e
                ReadFail.fail("search.corpus", q.take(40), e.javaClass.simpleName)
                null
            }
        }
        // 2026-12-14: `lastQueryFault` بيفضل null لو الاستثناء طلع **قبل** ما المحرك يسجّله،
        // فالشاشة كانت بتقول «مفيش نتيجة». الاستثناء نفسه بقى سببًا مسمّى.
        corpusFault = CorpusSearchIndex.lastQueryFault ?: threw?.let { it.javaClass.simpleName + (it.message?.let { m -> ": " + m.take(80) } ?: "") }
        corpusBusy = false
    }
    LaunchedEffect(q, tab, lexReady) {
        if (!lexReady || tab != 0 || q.trim().length < 2) { lexHits = emptyList(); return@LaunchedEffect }
        lexHits = withContext(Dispatchers.IO) { LexicalLayer.search(q) }
    }

    // نص الفصل بيتقرأ من الحزمة على خيط خلفي وقت فتح الموضع بس (فك ضغط جزء مش شغل الـmain).
    LaunchedEffect(open) {
        val h = open
        openFault = false
        openLines = if (h == null) null else withContext(Dispatchers.IO) {
            runCatching { CorpusSearchIndex.sectionLines(h.doc) }
                .onFailure { Faults.bad("search.position", Faults.MSG_BOOK, it) }
                .getOrNull()
        }
        openFault = h != null && openLines == null
    }

    // البحث القديم في محتوى التطبيق
    var ready by remember { mutableStateOf(false) }
    var appBusy by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<ZadIndex.Result>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    // 2026-12-11 (مسحة): نفس عيب تبويب الكتب اللي اتصلّح فوق — فشل البحث كان بيظهر «مفيش نتيجة».
    var appFault by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        var ensureFault: String? = null
        withContext(Dispatchers.IO) {
            runCatching { ZadIndex.ensure() }
                .onFailure {
                    // 2026-12-14: فشل تجهيز فهرس التطبيق كان بيخلّي كل بحث يرجّع «مفيش نتيجة».
                    ensureFault = ReadFail.fail("search.app", "ZadIndex.ensure", it.message ?: it.javaClass.simpleName)
                    ErrLog.log("search.index", "ensure failed: " + (it.message ?: it.javaClass.simpleName))
                }
        }
        if (ensureFault != null) appFault = ensureFault
        ready = true
    }
    LaunchedEffect(q, ready, tab) {
        if (tab != 1) return@LaunchedEffect
        if (!ready || q.trim().length < 2) { results = emptyList(); searched = false; appBusy = false; appFault = null; return@LaunchedEffect }
        appBusy = true
        val found = withContext(Dispatchers.IO) { runCatching { ZadIndex.search(q) } }
        appFault = found.exceptionOrNull()?.let { Faults.bad("search.app", Faults.MSG_SEARCH, it).reason }
        results = found.getOrDefault(emptyList())
        searched = true
        appBusy = false
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("unified_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        val hit = open
        if (hit != null) {
            positionView(hit, corpusResult?.terms ?: emptyList(), openLines, openFault, d, p, onBack = { open = null })
            return@LazyColumn
        }
        item(key = "t") {
            ZadLargeTitle(
                "بحث شامل", d, p, tag = "unified_title",
                // الأرقام من السجل نفسه: كل مصدر وكل شاشة بيتسجّلوا في مكان واحد، والشاشة دي بتقرا منه.
                sub = "${ar("${ZadIndex.labels().size}")} مصدر محتوى · ${ar("${ZadIndex.screenCount()}")} شاشة — كلهم في فهرس واحد",
            )
        }
        item(key = "tabs") { UnifiedTabs(tab) { tab = it } }
        item(key = "f") {
            OutlinedTextField(
                value = q,
                onValueChange = { q = it },
                singleLine = true,
                label = { Text(if (tab == 0) "اكتب كلمة أو جملة تدوّر بيها في الكتب" else "اكتب كلمة أو جزء من جملة") },
                modifier = Modifier
                    .zadFieldGlass()
                    .fillMaxWidth()
                    .padding(horizontal = dpx(ScreenTokens.PAD_18_DP), vertical = dpx(ZadIdentity.space(3)))
                    .testTag("unified_field"),
            )
        }
        if (tab == 0) {
            // الطبقة اللفظية: أقرب العناوين لكلام المستخدم (عامية → فصحى + تصحيح إملائي).
            if (lexHits.isNotEmpty()) {
                item(key = "lexh") {
                    Text(
                        "بحث لفظي — أقرب العناوين لكلامك:",
                        color = p.inkMuted,
                        fontSize = spx(ScreenTokens.SEARCH_LABEL_SP),
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(2)))
                            .testTag("unified_lexical"),
                    )
                }
                itemsIndexed(lexHits) { i, h ->
                    Text(
                        "• " + h.title.text + (if (h.title.book.isNotBlank()) " — " + h.title.book else ""),
                        color = p.ink,
                        fontSize = spx(ScreenTokens.SEARCH_LABEL_SP),
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(1)))
                            .testTag("unified_lex_row_$i"),
                    )
                }
            }
            if (lexFault != null) {
                item(key = "lexf") {
                    Text(
                        "الطبقة اللفظية مش شغالة: " + lexFault,
                        color = p.inkMuted,
                        fontSize = spx(ScreenTokens.SEARCH_LABEL_SP),
                        modifier = Modifier.fillMaxWidth().testTag("unified_lex_fault"),
                    )
                }
            }
            item(key = "cstatus") { CorpusStatus(q, corpusBusy, corpusResult, corpusFault, indexState, p) }
            // سؤال عددي: الكتب بتحكي مش بتعدّ — تتقال بدل نتيجة رقمية مضلّلة.
            if (q.trim().length >= 2 && CorpusSearchIndex.isCountQuestion(q)) {
                item(key = "ccount") {
                    Text(
                        "الكتب مش بتعدّ — السؤال ده محتاج رقم، والمتون بتحكي. دوّر على الباب أو الغزوة بالاسم.",
                        color = p.inkMuted,
                        fontSize = spx(ScreenTokens.SEARCH_LABEL_SP),
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(2)))
                            .testTag("unified_count_notice"),
                    )
                }
            }
            // مفيش باب بالعنوان ده: الحقيقة + أقرب ٣ أبواب باسمها، بدل أقرب حاجة متاحة تتقرا كإجابة.
            // 2026-12-12: `corpusResult` خاصية مفوَّضة (`by`)، فالكوتلن مش بيعمل smart cast عليها جوه الـif.
            // اللقطة المحلية دي بتخلّي النوع معروف بلا `!!` وبلا cast قسري.
            val crWeak = corpusResult
            if (q.trim().length >= 2 && crWeak != null && CorpusSearchIndex.weakTitle()) {
                item(key = "cweak") {
                    Text(
                        "مفيش باب بالعنوان ده في الكتب المتاحة. أقرب الأبواب: " +
                            crWeak.hits.take(3).joinToString(" · ") {
                                CorpusSearchIndex.hitBookName(it) + " — " + CorpusSearchIndex.hitTitle(it)
                            },
                        color = p.inkMuted,
                        fontSize = spx(ScreenTokens.SEARCH_LABEL_SP),
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(2)))
                            .testTag("unified_weak_title"),
                    )
                }
            }
            // كلمة في السؤال مش في الكتب: تتقال بالاسم، بدل ما البحث يكمّل بالباقي ويرجّع قسم معناه غلط.
            val unknown = if (q.trim().length >= 2 && corpusResult != null) CorpusSearchIndex.unknownTerms(q) else emptyList()
            if (unknown.isNotEmpty()) {
                item(key = "cunknown") {
                    Text(
                        "الكلمات دي مش في الكتب: " + unknown.joinToString(" · ") + " — جرّب بكلمة تانية",
                        color = p.inkMuted,
                        fontSize = spx(ScreenTokens.SEARCH_LABEL_SP),
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(2)))
                            .testTag("unified_unknown"),
                    )
                }
            }
            val r = corpusResult
            // 2026-12-13 (٥٤٪ من الأسئلة بس بتلاقي إجابة قوية): لو مفيش ولا نتيجة طابقت كل الكلمات،
            // الشاشة تقول كده، وتقترح ٣ كلمات من نص النتايج نفسها (فهرس، مش تخمين).
            val honesty = if (r != null && q.trim().length >= 2) SearchHonesty.judge(
                q, r.hits.map { it.matched }, r.terms.size, r.hits.map { it.snippet },
            ) else null
            val honestMsg = honesty?.message
            if (honestMsg != null) {
                val sug = honesty.suggestions
                item(key = "cstrong") {
                    Text(
                        honestMsg + if (sug.isEmpty()) "" else " — جرّب: " + sug.joinToString(" · "),
                        color = p.inkMuted,
                        fontSize = spx(ScreenTokens.SEARCH_LABEL_SP),
                        modifier = Modifier.fillMaxWidth()
                            .padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(2)))
                            .testTag("unified_no_strong"),
                    )
                }
            }
            if (r != null) {
                items(r.hits.size) { i ->
                    val h = r.hits[i]
                    CorpusHitCard(h, r, i, d, p) { open = h }
                }
            }
        } else {
            item(key = "status") {
                val total = results.sumOf { it.total }
                Text(
                    when {
                        !ready -> "بجهّز الفهرس…"
                        appBusy -> "بدوّر…"
                        q.trim().length < 2 -> "اكتب حرفين على الأقل"
                        appFault != null -> "البحث مش شغال — تعذّر تنفيذ الاستعلام. جرّب تاني، ولو فضل كده افتح التطبيق من جديد."
                        // 2026-12-13: «مفيش نتايج» لوحدها بتقفل الباب. الحقيقة + الخطوة اللي بعدها.
                        searched && total == 0 -> SearchHonesty.NO_STRONG +
                            " (دوّرت في ${ar("${ZadIndex.labels().size}")} مصدر)"
                        searched -> "${ar("$total")} نتيجة في ${ar("${results.size}")} مصدر" +
                            (if (Footnotes.dropped > 0) " · اتشال " + ar("${Footnotes.dropped}") + " نتيجة جوّه حواشي المحقق" else "")
                        else -> ""
                    },
                    color = p.inkMuted,
                    fontSize = spx(ScreenTokens.SEARCH_LABEL_SP),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(2))).testTag("unified_status"),
                )
            }
            var gi = 0
            for (r in results) {
                val g = gi++
                item(key = "src_$g") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = dpx(ScreenTokens.PAD_18_DP), vertical = dpx(ZadIdentity.space(3))),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(r.source, color = p.primary, fontSize = spx(ScreenTokens.SEARCH_RESULT_SP), modifier = Modifier.testTag("unified_src_$g"))
                        Text("  ·  ${Digits.num(r.total)} نتيجة", color = p.inkMuted, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)))
                        Spacer(Modifier.weight(1f))
                        Text(
                            "افتح القسم",
                            color = p.primary,
                            fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)),
                            modifier = Modifier
                                .testTag("unifiedSearch_route").zadClickable { Nav.go(r.route, 1) }
                                .padding(horizontal = dpx(ZadIdentity.space(2)), vertical = dpx(ZadIdentity.space(1)))
                                .testTag("unified_open_$g"),
                        )
                    }
                }
                val hits = r.hits
                items(hits.size) { i ->
                    val h = hits[i]
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = dpx(ZadIdentity.space(5)), vertical = dpx(ScreenTokens.PAD_5_DP))
                            .background(p.raised, zadShape(d, 18))
                            .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 18))
                            .testTag("unifiedSearch_hit").zadClickable { Nav.go(h.route, h.routeArg) }
                            .padding(horizontal = dpx(ScreenTokens.PAD_14_DP), vertical = dpx(ZadIdentity.space(4)))
                            .testTag("unified_hit_${g}_$i"),
                    ) {
                        if (h.title.isNotEmpty()) {
                            Text(h.title, color = p.primary, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)))
                            Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
                        }
                        Text(h.text, color = p.ink, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.BODY)), lineHeight = spx(ScreenTokens.SEARCH_BODY_LINE_SP), maxLines = 6)
                    }
                }
            }
        }
    }
}

/** التبويبان: كتب المكتبة · محتوى التطبيق. نفس طابع تبويبات المكتبة (نص + خط تحت المختار). */
@Composable
private fun UnifiedTabs(tab: Int, onPick: (Int) -> Unit) {
    val accent = zadPalette().primary
    val ink = zadPalette().ink
    val labels = listOf("كتب المكتبة", "محتوى التطبيق")
    Row(Modifier.fillMaxWidth().padding(horizontal = dpx(ScreenTokens.PAD_18_DP)), horizontalArrangement = Arrangement.spacedBy(dpx(ZadIdentity.space(5)))) {
        labels.forEachIndexed { i, label ->
            Column(Modifier.testTag("unified_tab_$i")) {
                ZadTextButton({ onPick(i) }, Modifier.testTag("unified_tab_btn_$i")) {
                    Text(label, fontSize = Type.label, color = if (i == tab) accent else ink.copy(alpha = 0.70f))
                }
                Spacer(
                    Modifier.fillMaxWidth().height(if (i == tab) dpx(ZadIdentity.space(0)) else dpx(DesignTokens.HAIRLINE_DP))
                        .background(if (i == tab) accent else ink.copy(alpha = 0.12f))
                        .testTag("unified_tab_rule_$i")
                )
            }
        }
    }
}

/** سطر حالة فهرس الكتب: بجهّز كام كتاب / الفهرس جاهز بكام فقرة / مفيش تطابق / تطابق جزئي. */
@Composable
private fun CorpusStatus(q: String, busy: Boolean, r: SearchResult?, fault: String?, st: CorpusSearchIndex.State, p: ZadIdentity.Palette) {
    // 2026-12-11: تلات حالات منفصلة — لقيت / مفيش نتايج فعلًا / البحث مش شغال. التالتة كانت بتتعرض كقايمة فاضية.
    val qs = CorpusSearchIndex.queryState(fault, r?.total)
    val line = when {
        st is CorpusSearchIndex.State.Idle || st is CorpusSearchIndex.State.Building || st is CorpusSearchIndex.State.Failed ->
            CorpusSearchIndex.statusLine()
        busy -> "بدوّر…"
        q.trim().length < 2 -> "اكتب حرفين على الأقل · " + CorpusSearchIndex.statusLine()
        qs == CorpusSearchIndex.QueryState.BROKEN -> "النتايج ناقصة — البحث ماتنفّذش. دوس تاني، ولو فضل كده افتح التطبيق من جديد."
        r == null -> CorpusSearchIndex.statusLine()
        r.total == 0 -> "مفيش فقرة فيها " + r.terms.joinToString(" ")
        r.partial -> "مفيش فقرة فيها كل الكلمات. أقرب ${ar("${r.hits.size}")} نتيجة" +
            (if (r.missing.isEmpty()) "" else " · مش موجودة: " + r.missing.joinToString("، ")) +
            " · ${ar("${r.ms}")} مللي ثانية"
        else -> "${ar("${r.total}")} فقرة · ${ar("${r.ms}")} مللي ثانية"
    }
    // 2026-12-12: النتايج اللي جاية من المحرك البديل أضعف (top-3 ٨/٣٩ مقابل ٣٣/٣٩ للفهرس).
    // المستخدم لازم يعرف إنه بياخدها — إنذار صغير تحت السطر، مش مسار مخفي ولا شاشة فاضية.
    val weak = if (CorpusSearchIndex.source == "scan" &&
        (qs == CorpusSearchIndex.QueryState.HITS || qs == CorpusSearchIndex.QueryState.EMPTY)
    ) " · نتايج أضعف: فهرس البحث المشحون مش متاح، بندوّر في كل كتاب" else ""
    Column(Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(6)), vertical = dpx(ZadIdentity.space(2)))) {
        Text(line + weak, color = p.inkMuted, fontSize = spx(ScreenTokens.SEARCH_LABEL_SP), modifier = Modifier.testTag("unified_corpus_status"))
        if (st is CorpusSearchIndex.State.Ready && st.capped) {
            Text(
                "الفهرس وقف عند سقف الذاكرة (${ar("${st.books}")} من ${ar("${st.total}")} كتابًا) — البحث بيغطي اللي اتفهرس.",
                color = p.inkMuted, fontSize = spx(ScreenTokens.SEARCH_HINT_SP), modifier = Modifier.testTag("unified_corpus_capped"),
            )
        }
    }
}

/** نتيجة واحدة: الكتاب والجزء ورقم الفقرة، والمقتطف بتلوين الكلمات المطابقة. */
@Composable
private fun CorpusHitCard(
    h: SearchHit,
    r: SearchResult,
    i: Int,
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    onClick: () -> Unit,
) {
    val book = CorpusSearchIndex.bookName(h.book)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = dpx(ZadIdentity.space(5)), vertical = dpx(ScreenTokens.PAD_5_DP))
            .background(p.raised, zadShape(d, 18))
            .border(dpx(DesignTokens.HAIRLINE_DP), p.border, zadShape(d, 18))
            .zadClickable(onClick = onClick)
            .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat()))
            .padding(horizontal = dpx(ScreenTokens.PAD_14_DP), vertical = dpx(ZadIdentity.space(4)))
            .testTag("unified_corpus_hit_$i"),
    ) {
        Text(
            // 2026-12-13: نتيجة طابقت بعض الكلمات مش إجابة — بتتسمّى «قريب» في الواجهة.
            (if (h.matched < r.terms.size) "قريب · " else "") +
            "$book · الجزء ${ar("${h.volume}")} · الفقرة ${ar("${h.line + 1}")}" +
                if (r.partial) " · ${ar("${h.matched}")} من ${ar("${r.terms.size}")} كلمة" else "",
            color = p.primary, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)),
            modifier = Modifier.testTag("unified_corpus_src_$i"),
        )
        Spacer(Modifier.height(dpx(ZadIdentity.space(1))))
        Text(
            highlighted(h.snippet, h.ranges, p.primary, p.ink),
            color = p.ink, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.BODY)), lineHeight = spx(ScreenTokens.SEARCH_HADITH_LINE_SP),
            modifier = Modifier.testTag("unified_corpus_text_$i"),
        )
    }
}

/** نص واحد مع تلوين الكلمات المطابقة (المدى محسوب على النص المعروض نفسه). */
private fun highlighted(text: String, ranges: List<IntRange>, accent: Color, ink: Color): AnnotatedString =
    buildAnnotatedString {
        var at = 0
        for (rg in ranges) {
            val a = rg.first.coerceIn(0, text.length)
            val b = (rg.last + 1).coerceIn(a, text.length)
            if (a < at) continue
            if (a > at) append(text.substring(at, a))
            withStyle(SpanStyle(background = accent.copy(alpha = 0.22f), color = ink, fontWeight = FontWeight.Medium)) {
                append(text.substring(a, b))
            }
            at = b
        }
        if (at < text.length) append(text.substring(at))
    }

/**
 * الموضع: الفقرة اللي النتيجة جت منها كاملة، واللي قبلها واللي بعدها باهتين، عشان المستخدم يشوف الكلام في سياقه
 * قبل ما يقرر يفتح الكتاب. الزرار بيودّي على المكتبة (الكتاب نفسه)، والرجوع بيرجّع النتايج زي ما كانت.
 *
 * [lines] هي سطور الفصل زي ما القارئ بيعرضها، وبتتقرأ بره الـcomposition على خيط خلفي.
 */
private fun LazyListScope.positionView(
    h: SearchHit,
    terms: List<String>,
    lines: List<String>?,
    fault: Boolean,
    d: ZadIdentity.Direction,
    p: ZadIdentity.Palette,
    onBack: () -> Unit,
) {
    item(key = "pos_head") {
        Column(Modifier.fillMaxWidth().padding(horizontal = dpx(ScreenTokens.PAD_18_DP), vertical = dpx(ScreenTokens.PAD_10_DP))) {
            ZadTextButton(onBack, Modifier.testTag("unified_pos_back")) { Text("رجوع للنتائج") }
            Text(
                CorpusSearchIndex.bookName(h.book) + " · الجزء " + ar("${h.volume}") + " · الفقرة " + ar("${h.line + 1}"),
                color = p.primary, fontSize = spx(ScreenTokens.SEARCH_LABEL_SP), modifier = Modifier.testTag("unified_pos_title"),
            )
        }
    }
    if (lines == null) {
        item(key = "pos_missing") {
            Text(
                if (fault) "تعذّر قراءة نص الموضع — جرّب تفتح الكتاب من المكتبة" else "بقرأ نص الموضع من الحزمة…",
                color = p.inkMuted,
                modifier = Modifier.padding(dpx(ZadIdentity.space(6)))
                    .testTag(if (fault) "unified_pos_fault" else "unified_pos_missing"),
            )
        }
        return
    }
    val at = h.line.coerceIn(0, (lines.size - 1).coerceAtLeast(0))
    val from = (at - 2).coerceAtLeast(0)
    val to = (at + 2).coerceAtMost(lines.size - 1)
    items(to - from + 1) { k ->
        val i = from + k
        val isTarget = i == at
        // المدى بيتحسب على السطر كامل (مدايات المقتطف محسوبة على المقتطف، مش على السطر).
        val marks = if (isTarget) Snippet.ranges(lines[i], terms) else emptyList()
        Column(Modifier.fillMaxWidth().padding(horizontal = dpx(ZadIdentity.space(5)), vertical = dpx(ZadIdentity.space(2)))) {
            Text(
                if (isTarget) highlighted(lines[i], marks, p.primary, p.ink) else AnnotatedString(lines[i]),
                color = if (isTarget) p.ink else p.inkMuted.copy(alpha = 0.75f),
                fontSize = if (isTarget) spx(ScreenTokens.SEARCH_TARGET_SP) else spx(ScreenTokens.SEARCH_RESULT_SP),
                lineHeight = spx(ScreenTokens.SEARCH_BODY_LINE_SP),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isTarget) p.raised else p.surface, zadShape(d, 16))
                    .border(dpx(DesignTokens.HAIRLINE_DP), if (isTarget) p.border else p.surface, zadShape(d, 16))
                    .padding(horizontal = dpx(ScreenTokens.PAD_14_DP), vertical = dpx(ScreenTokens.PAD_10_DP))
                    .testTag(if (isTarget) "unified_pos_text" else "unified_pos_ctx_$k"),
            )
        }
    }
    item(key = "pos_open") {
        Row(Modifier.fillMaxWidth().padding(horizontal = dpx(ScreenTokens.PAD_18_DP), vertical = dpx(ScreenTokens.PAD_14_DP))) {
            ZadTextButton({ Nav.go("library", 1) }, Modifier.testTag("unified_pos_library")) {
                Text("افتح في المكتبة", color = p.primary)
            }
        }
    }
}
