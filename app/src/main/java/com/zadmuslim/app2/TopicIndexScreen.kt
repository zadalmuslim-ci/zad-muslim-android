/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * ترتيب المواضع بالمصحف: سورة ثم آية. الدالة دي بتتنادى من `UiTest` بالاسم، فهي جزء من العقد
 * ومالهاش بديل داخل الشاشة.
 */
fun inMushafOrder(hits: List<TopicIndex.Hit>): List<TopicIndex.Hit> =
    hits.sortedWith(compareBy({ surahNumberOf(it.book) }, { it.index }))

/**
 * رقم السورة من اسمها (١..١١٤)، أو ٠ لو الاسم مش من أسماء السور المشحونة.
 * المصدر: نفس جدول السور اللي الفهرس اتبنى بيه ([TopicIndex.surahName]) — مفيش جدول تاني في التطبيق.
 */
fun surahNumberOf(surahName: String): Int {
    for (i in 0 until 200) {
        val n = TopicIndex.surahName(i)
        if (n == "?") return 0
        if (n == surahName) return i + 1
    }
    return 0
}

/**
 * الفهرس الموضوعي — موضوع (١) → نتيجة في مجموعتها (٢) → النص (٣).
 *
 * **٣ مجموعات منفصلة بعدّاد، والفصل في التخطيط مش باللون:** كل مجموعة عنوانها وعدّادها في سطر،
 * وتحتها صفوفها. مفيش لون بيفرّق بين آية وحديث وباب — الترتيب والمسافة والعنوان هما الفصل.
 *
 * العدّادات من `Results` (العدد الكلي مش المعروض). ومواضع الآيات بتتعرض **بالترتيب المصحفي**
 * ([inMushafOrder]) مش بترتيب الدرجة.
 */
@Composable
fun TopicIndexScreen(dark: Boolean, fonts: SkinCFonts, title: String, hint: String) {
    val p = SkinC.pal(dark)
    var q by remember { mutableStateOf("") }
    // V45: النتيجة كانت بتترمي - load() بترجع false وبنكمل لـsearch على موديل فاضي، فالمستخدم
    // بيشوف «مفيش نتيجة» وهو ده مش صحيح: الفهرس ما اتقراش أصلًا. بنقرا fault() ونعرض السبب.
    val loaded = remember { if (TopicIndex.isLoaded()) true else TopicIndex.load() }
    val fault = if (loaded) null else TopicIndex.fault()
    // ٢٠٢٦-١٢-١٢: كتالوج المكتبة لترجمة مفاتيح الأبواب لأسماء، وفهرسه لفتح كتب المجموعات.
    // `oiIndexOrStart()` مش `Assets.oiIndex` المباشر: قراءة الفهرس من الـcomposition بلوكد شاشة المكتبة (Books.kt:277).
    val lib = remember { Oi.load(Assets.oi) }
    val oiJs = remember { Assets.oiIndexOrStart() }
    val results = remember(q, loaded, lib, oiJs) {
        // مكتبة لسه ما اتحمّلتش ⇒ الفلتر كان هيشيل كل الأبواب. بنسيب `search` زي ما هو بدل ما نخبّي نتيجة.
        if (!loaded || q.isBlank()) null
        else if (lib == null) TopicIndex.search(q)
        else TopicIndex.searchReadable(q, lib, oiJs)
    }
    // ٢٠٢٦-١٢-١٢: الموضوعات المختارة بيد بتتحط **فوق** نتايج الكلمات المفتاحية، ومعلّمة إنها مختارة.
    // السبب من `CuratedTopics`: فهرس الكلمات بيرجّع «آمنة بنت وهب» ⇒ «الايمان/الطعام»، و«الشرك» عنده
    // الشرِك في المال مش في العقيدة. ده تصنيف ديني غلط، مش نتيجة أقل صلة — فالفصل في التخطيط
    // بعنوان وشارة «مختار بيد»، ومش مدموج بصمت مع نتايج الكلمات.
    val curated = remember(q) { if (q.isBlank()) CuratedTopics.Found(emptyList(), emptyList()) else CuratedTopics.found(q) }
    // ط٣ مخفية لحد ما المستخدم يضغط «وسّع البحث» — والحالة بترجع مقفولة مع كل استعلام جديد.
    var wide by remember(q) { mutableStateOf(false) }
    // العقد: كل شاشة بتحمل تاج معرّفها. المعرّف المعتمد `topics` (Screens.kt:271) — عليه بيعتمد
    // `UiTest` بعد `openHomeScreen("topics")`.
    Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = SkinC.S.gutter).testTag("topics")) {
        Spacer(Modifier.height(SkinC.S.g16))
        Text(title, style = SkinC.style(SkinC.Role.TITLE, p.ink, fonts), maxLines = 1)
        Spacer(Modifier.height(SkinC.S.g4))
        Text(
            Digits.num(TopicIndex.topicCount()) + " موضوع",
            style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
            maxLines = 1,
            modifier = Modifier.testTag("topic_status"),
        )
        Spacer(Modifier.height(SkinC.S.g8))
        OutlinedTextField(
            value = q,
            onValueChange = { q = it },
            singleLine = true,
            label = { Text(hint) },
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("topic_field"),
        )
        Spacer(Modifier.height(SkinC.S.g8))
        val r = results
        if (fault != null) {
            // حالة الخطأ معلنة بالسبب، مش شاشة فاضية بتقول «مفيش نتيجة».
            Spacer(Modifier.height(SkinC.S.g16))
            Text(
                "الفهرس ما اتقراش: " + fault,
                style = SkinC.style(SkinC.Role.BODY, p.inkSoft, fonts),
                modifier = Modifier.testTag("topic_fault"),
            )
        } else if (r == null) {
            Spacer(Modifier.height(SkinC.S.g16))
        } else if (r.empty && curated.empty) {
            Spacer(Modifier.height(SkinC.S.g16))
            Column(Modifier.fillMaxWidth().padding(top = SkinC.S.g16)) {
                Text(
                    "مفيش نتايج للموضوع ده",
                    style = SkinC.style(SkinC.Role.BODY, p.inkSoft, fonts),
                    modifier = Modifier.testTag("topic_none"),
                )
                // أقرب ٣ عناوين بالتطبيع — الشاشة الفاضية ما تسيبش المستخدم تايه.
                val near = TopicIndex.nearest(q, 3)
                if (near.isNotEmpty()) {
                    Text(
                        "يمكن تقصد:",
                        style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
                        modifier = Modifier.padding(top = SkinC.S.g8).testTag("topic_near_head"),
                    )
                    near.forEachIndexed { i, name ->
                        // الاقتراح بيتدوس عليه فيبحث عنه على طول.
                        Text(
                            name,
                            style = SkinC.style(SkinC.Role.BODY, p.ink, fonts),
                            modifier = Modifier.padding(top = SkinC.S.g4)
                                .zadClickable { q = name }
                                .testTag("topic_near_$i"),
                        )
                    }
                }
            }
        } else {
            // الآيات: **ترتيب مصحفي بحت**، الطبقات ما بتحكمش فيها (قرار المالك 2026-12-11: آية بعد آية
            // بترتيب غير المصحف غلط). الطبقات بتحكم الأبواب والأحاديث بس.
            val ayat = inMushafOrder(r.ayat.filter { it.tier != 0 })
            // عدّاد المخفي = المواضع اللي هتظهر فعلًا لو اتفتح wide: الأبواب والأحاديث بس.
            // الآيات بتتعرض دايمًا بترتيب مصحفي، فما بتدخلش العدّاد (كان بيعدّها ⇒ المستخدم يدوس ومفيش جديد).
            val hiddenThird = r.hiddenThirdTier(0) + r.hiddenThirdTier(1)
            // ٩ موضوعات كل مواضعهم ط٣ (المقيس: كيفيه · ولايه · فضايل · سوال · استيذان · المومن · الملايكه ·
            // الفرايض · الجنايز): من غير الفتح التلقائي المستخدم يشوف عنوان مجموعة وفراغ تحته.
            val visibleRows = r.tierCount(0, 1) + r.tierCount(0, 2) + r.tierCount(1, 1) + r.tierCount(1, 2)
            val wideNow = wide || visibleRows == 0
            val ahadithRows = tiered(r.ahadith, wideNow)
            val abwabRows = tiered(r.abwab, wideNow)
            LazyColumn(Modifier.fillMaxSize().testTag("topic_results")) {
                // المختار بيد أولًا — قبل أي عدّاد أو مجموعة كلمات مفتاحية.
                if (!curated.empty) {
                    item(key = "curated_head") { CuratedHead(curated.rows.size + curated.missing.size, p, fonts) }
                    items(curated.rows.size) { i ->
                        val row = curated.rows[i]
                        Column(Modifier.fillMaxWidth().testTag("topic_curated_" + i)) {
                            Text(
                                row.topic,
                                style = SkinC.style(SkinC.Role.LABEL, p.ink, fonts), maxLines = 2,
                                modifier = Modifier.testTag("topic_curated_topic_" + i),
                            )
                            Text(
                                row.book + " · " + row.sectionTitle,
                                style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 2,
                                modifier = Modifier.testTag("topic_curated_src_" + i),
                            )
                            Text(
                                row.snippet,
                                style = SkinC.style(SkinC.Role.BODY, p.inkSoft, fonts), maxLines = 3,
                                modifier = Modifier.testTag("topic_curated_text_" + i),
                            )
                            SkinC.Hairline(p)
                        }
                    }
                    // موضوع مختار مفيش له قسم مقروء: بيظهر بسببه، مش بيتشال.
                    items(curated.missing.size) { i ->
                        val m = curated.missing[i]
                        Text(
                            m.topic + " — " + m.why,
                            style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 3,
                            modifier = Modifier.padding(top = SkinC.S.g4).testTag("topic_curated_missing_" + i),
                        )
                    }
                }
                // أرقام الملف المقيسة مرة واحدة فوق — مفيش رقم دقة بلا سند في الكود.
                item(key = "counts") {
                    Text(
                        Digits.num(TopicIndex.topicCount()) + " موضوعًا · " + Digits.num(TopicIndex.postings()) + " موضعًا",
                        style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 1,
                        modifier = Modifier.padding(top = SkinC.S.g8).testTag("topic_counts"),
                    )
                }
                // الغياب بيتقال: الأبواب اللي اتشالت لأن كتابها مش مشحون بتتعدّ للمستخدم، ما تختفيش.
                if (r.droppedAbwab > 0) item(key = "dropped") {
                    Text(
                        Digits.num(r.droppedAbwab) + " بابًا في كتب مش مشحونة — مش معروضة",
                        style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 2,
                        modifier = Modifier.padding(top = SkinC.S.g4).testTag("topic_dropped"),
                    )
                }
                if (r.ayatCount > 0) item(key = "g_ayat") {
                    GroupHead("آيات", ayat.size, r.ayatCount, 0, r.tierCount(2, 1), r.tierCount(2, 2), p, fonts, "ayat")
                }
                items(ayat.size) { i ->
                    val h = ayat[i]
                    Column(Modifier.fillMaxWidth().testTag("topic_ayah_$i")) {
                        Text(
                            h.book,
                            style = SkinC.style(SkinC.Role.BODY, p.ink, fonts),
                            maxLines = 1,
                            modifier = Modifier.testTag("topic_ayah_src_$i"),
                        )
                        // رقم الآية من `ayahNumber` = raw % 1000 + 1. الفهرس v15.7 مخزّن **٠-based**:
                        // المقيس على الملف أصغر raw = ٠ وفيه ٤ مواضع بـraw = ٠، فالتعليق القديم («١-based ومفيش صفر»)
                        // كان بيوصف ملف أقدم — لو حد «صلّح» الكود على كلامه كان زحزح كل أرقام الآيات واحد.
                        Text(
                            Digits.num(h.index),
                            style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
                            maxLines = 1,
                            modifier = Modifier.testTag("topic_ayah_num_$i"),
                        )
                    }
                    SkinC.Hairline(p)
                }
                // 2026-12-11: الفهرس الجديد كله آيات (١٤٤٧ موضع كلهم نوع «آية»)، فمجموعة فاضية ما تتعرضش
                // بعنوان وعدّاد صفر — الشاشة ما تفترضش وجود أنواع مش موجودة في الملف.
                if (r.ahadithCount > 0) item(key = "g_hadith") {
                    GroupHead("أحاديث", ahadithRows.size, r.ahadithCount, r.hiddenThirdTier(1), r.tierCount(1, 1), r.tierCount(1, 2), p, fonts, "ahadith")
                }
                items(ahadithRows.size) { i ->
                    val h = ahadithRows[i]
                    // ٢٠٢٦-١٢-١٢: كان بيعرض مفتاح الكتاب الخام (`bukhari`) — الاسم من كتالوج كتب الحديث.
                    val hadName = TakhrijIndex.READABLE.firstOrNull { it.id == h.book }?.label ?: "—"
                    Text(
                        // رقم الحديث في مجموعته ١-based في الفهرس ⇒ يتعرض زي ما هو.
                        hadName + " · " + Digits.num(h.index),
                        style = SkinC.style(SkinC.Role.BODY, p.ink, fonts), maxLines = 2,
                        modifier = Modifier.testTag("topic_hadith_$i"),
                    )
                    SkinC.Hairline(p)
                }
                if (r.abwabCount > 0) item(key = "g_abwab") {
                    GroupHead("أبواب", abwabRows.size, r.abwabCount, r.hiddenThirdTier(0), r.tierCount(0, 1), r.tierCount(0, 2), p, fonts, "abwab")
                }
                items(abwabRows.size) { i ->
                    val h = abwabRows[i]
                    // ٢٠٢٦-١٢-١٢: كان بيعرض مفتاح المكتبة الخام (`z144`) — الاسم من الكتالوج، ومفتاح مش موجود ⇒ «—».
                    val babName = TopicIndex.bookName(h.book, lib)
                    Text(
                        // فهرس القسم في الكتاب ٠-based ⇒ +1 للعرض.
                        babName + " · " + Digits.num(h.index + 1),
                        style = SkinC.style(SkinC.Role.BODY, p.ink, fonts), maxLines = 2,
                        modifier = Modifier.testTag("topic_bab_$i"),
                    )
                    SkinC.Hairline(p)
                }
                if (hiddenThird > 0 && !wideNow) item(key = "more") {
                    Column(Modifier.fillMaxWidth().padding(top = SkinC.S.g16).testTag("topic_more_wrap")) {
                        ZadTextButton({ wide = true }, Modifier.testTag("topic_more")) { Text("وسّع البحث") }
                        Text(
                            "نتايج أقل صلة · " + Digits.num(hiddenThird),
                            style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 1,
                            modifier = Modifier.testTag("topic_more_hint"),
                        )
                    }
                }
                if (hiddenThird > 0 && wideNow) item(key = "more_on") {
                    Text(
                        "النتايج الأقل صلة معروضة · " + Digits.num(hiddenThird),
                        style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 1,
                        modifier = Modifier.padding(top = SkinC.S.g16).testTag("topic_more_on"),
                    )
                }
                item(key = "tail") { Spacer(Modifier.height(SkinC.S.g24)) }
            }
        }
    }
}

/**
 * عنوان «مختار بيد» + شرح إن ده مش نتيجة كلمات مفتاحية.
 * العدّاد = الصفوف + المواضيع اللي مالهاش قسم مقروء، عشان الرقم يطابق اللي تحت العنوان بالظبط.
 */
@Composable
private fun CuratedHead(count: Int, p: SkinC.Pal, fonts: SkinCFonts) {
    Column(Modifier.fillMaxWidth().padding(top = SkinC.S.g8).testTag("topic_curated_head")) {
        Text(
            "مختار بيد · " + Digits.num(count),
            style = SkinC.style(SkinC.Role.TITLE, p.ink, fonts), maxLines = 1,
        )
        Text(
            "قسم مُشار إليه بيد من فهرس المكتبة — مش نتيجة كلمات مفتاحية",
            style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 2,
            modifier = Modifier.testTag("topic_curated_note"),
        )
    }
}

/** عنوان مجموعة + عدّادها + شارة الطبقات في سطرين — الفصل بالتخطيط مش باللون. */
@Composable
private fun GroupHead(
    label: String, shown: Int, total: Int, hidden: Int, tier1: Int, tier2: Int,
    p: SkinC.Pal, fonts: SkinCFonts, tag: String,
) {
    Column(Modifier.fillMaxWidth().padding(top = SkinC.S.g16).testTag("topic_group_" + tag)) {
        Text(
            label + " · " + Digits.num(total),
            style = SkinC.style(SkinC.Role.TITLE, p.ink, fonts), maxLines = 1,
        )
        // العدّاد الصفري ما يتكتبش: «ط١ ٠» تحت الأحاديث ضجيج مش معلومة.
        val parts = ArrayList<String>(4)
        if (tier1 > 0) parts.add("ط١ " + Digits.num(tier1))
        if (tier2 > 0) parts.add("ط٢ " + Digits.num(tier2))
        parts.add("معروض " + Digits.num(shown) + " من " + Digits.num(total))
        if (hidden > 0) parts.add("ط٣ مخفي " + Digits.num(hidden))
        Text(
            parts.joinToString(" · "),
            style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts), maxLines = 2,
            modifier = Modifier.testTag("topic_group_badge_" + tag),
        )
    }
}

/**
 * صفوف نوع واحد بترتيب الطبقات: ط١ الأول، ط٢ بعدها، وط٣ بس لما «وسّع البحث».
 * غير المصنّفة (tier = ٠) ما تدخلش القايمة أصلًا.
 */
private fun tiered(
    list: List<TopicIndex.Hit>,
    wide: Boolean,
    order: (List<TopicIndex.Hit>) -> List<TopicIndex.Hit> = { it },
): List<TopicIndex.Hit> {
    val out = ArrayList<TopicIndex.Hit>(list.size)
    out.addAll(order(list.filter { it.tier == 1 }))
    out.addAll(order(list.filter { it.tier == 2 }))
    if (wide) out.addAll(order(list.filter { it.tier == 3 }))
    return out
}
