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
import androidx.compose.material3.Text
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
    val results = remember(q, loaded) {
        if (!loaded || q.isBlank()) null else TopicIndex.search(q)
    }
    // العقد: كل شاشة بتحمل تاج معرّفها. المعرّف المعتمد `topics` (Screens.kt:271) — عليه بيعتمد
    // `UiTest` بعد `openHomeScreen("topics")`.
    Column(Modifier.fillMaxSize().background(p.bg).padding(horizontal = SkinC.S.gutter).testTag("topics")) {
        Spacer(Modifier.height(SkinC.S.g16))
        Text(title, style = SkinC.style(SkinC.Role.TITLE, p.ink, fonts), maxLines = 1)
        Spacer(Modifier.height(SkinC.S.g4))
        Text(
            SkinC.num(TopicIndex.topicCount()) + " موضوع",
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
        } else if (r.empty) {
            Spacer(Modifier.height(SkinC.S.g16))
            Text(
                "مفيش نتيجة — الموضوع ده مش في الفهرس",
                style = SkinC.style(SkinC.Role.BODY, p.inkSoft, fonts),
                modifier = Modifier.testTag("topic_none"),
            )
        } else {
            LazyColumn(Modifier.fillMaxSize().testTag("topic_results")) {
                if (r.ayatCount > 0) item(key = "g_ayat") { GroupHead("آيات", r.ayatCount, p, fonts, "ayat") }
                val ayat = inMushafOrder(r.ayat)
                items(ayat.size) { i ->
                    val h = ayat[i]
                    Column(Modifier.fillMaxWidth().testTag("topic_ayah_$i")) {
                        Text(
                            h.book,
                            style = SkinC.style(SkinC.Role.BODY, p.ink, fonts),
                            maxLines = 1,
                            modifier = Modifier.testTag("topic_ayah_src_$i"),
                        )
                        // رقم الآية زي ما هو: الفهرس مخزّن ١-based (أصغر مؤشر في الملف = ١، ومفيش مؤشر صفر).
                        Text(
                            SkinC.num(h.index),
                            style = SkinC.style(SkinC.Role.CAPTION, p.inkSoft, fonts),
                            maxLines = 1,
                            modifier = Modifier.testTag("topic_ayah_num_$i"),
                        )
                    }
                    SkinC.Hairline(p)
                }
                // 2026-12-11: الفهرس الجديد كله آيات (١٤٤٧ موضع كلهم نوع «آية»)، فمجموعة فاضية ما تتعرضش
                // بعنوان وعدّاد صفر — الشاشة ما تفترضش وجود أنواع مش موجودة في الملف.
                if (r.ahadithCount > 0) item(key = "g_hadith") { GroupHead("أحاديث", r.ahadithCount, p, fonts, "ahadith") }
                items(r.ahadith.size) { i ->
                    val h = r.ahadith[i]
                    Text(
                        // رقم الحديث في مجموعته ١-based في الفهرس ⇒ يتعرض زي ما هو.
                        h.book + " · " + SkinC.num(h.index),
                        style = SkinC.style(SkinC.Role.BODY, p.ink, fonts), maxLines = 2,
                        modifier = Modifier.testTag("topic_hadith_$i"),
                    )
                    SkinC.Hairline(p)
                }
                if (r.abwabCount > 0) item(key = "g_abwab") { GroupHead("أبواب", r.abwabCount, p, fonts, "abwab") }
                items(r.abwab.size) { i ->
                    val h = r.abwab[i]
                    Text(
                        // فهرس القسم في الكتاب ٠-based ⇒ +1 للعرض.
                        h.book + " · " + SkinC.num(h.index + 1),
                        style = SkinC.style(SkinC.Role.BODY, p.ink, fonts), maxLines = 2,
                        modifier = Modifier.testTag("topic_bab_$i"),
                    )
                    SkinC.Hairline(p)
                }
                item(key = "tail") { Spacer(Modifier.height(SkinC.S.g24)) }
            }
        }
    }
}

/** عنوان مجموعة + عدّادها في سطر واحد — الفصل بالتخطيط مش باللون. */
@Composable
private fun GroupHead(label: String, count: Int, p: SkinC.Pal, fonts: SkinCFonts, tag: String) {
    Box(Modifier.fillMaxWidth().padding(top = SkinC.S.g16).testTag("topic_group_" + tag)) {
        Text(
            label + " · " + SkinC.num(count),
            style = SkinC.style(SkinC.Role.TITLE, p.ink, fonts), maxLines = 1,
        )
    }
}
