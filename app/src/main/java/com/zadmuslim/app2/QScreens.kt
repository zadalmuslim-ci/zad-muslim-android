package com.zadmuslim.app2

import androidx.compose.foundation.layout.heightIn
import com.zadmuslim.app2.ui.Pad

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import zadcore.QTools

/** Surah search: same rule as filterSurahs in the JS app (name contains the text, or the number matches). */
@Composable
fun SurahSearch() {
    var q by remember { mutableStateOf("") }
    // ١١٤ سورة بتتفلتر مرة لكل نص بحث، مش كل بناء للشاشة.
    val hits = remember(q) { Perf.timed("search") { QTools.filter(Data.quran, q) } }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(q, { q = it }, Modifier.zadFieldGlass().fillMaxWidth().testTag("qsearch"), singleLine = true, label = { Text("ابحث في السور أو رقم السورة…") }, textStyle = AppFont.fieldTextStyle())
        // V93: نتائج البحث كانت نص ساكن — بتدور على سورة ومافيش طريقة تفتحها، مع إن بند «بحث» في الدوك بيفتح الشاشة دي
        // بالذات. دلوقتي كل صف بيفتح السورة نفسها بـNav.go("surah", n)، وله تاج مستقل للاختبار.
        // الفلترة متزامنة (remember(q)) فمفيش حالة تحميل هنا: N/A بسبب مكتوب، مش سبينر وهمي.
        ZadListState(
            count = hits.size,
            modifier = Modifier.fillMaxSize(),
            emptyTitle = if (q.isBlank()) "اكتب اسم سورة أو رقمها" else "مفيش سورة بالاسم ده",
            emptyBody = if (q.isBlank()) null else "جرّب جزء من الاسم أو رقم السورة",
            emptyAction = { q = "" },
            emptyActionLabel = "ابحث من جديد",
        ) {
        LazyColumn(Modifier.fillMaxSize()) { items(hits.size, key = { i -> hits[i] }) { i -> val n = hits[i]; val s = Data.quran.getOrNull(n - 1) ?: return@items
            ListItem(
                modifier = Modifier.zadFieldGlass().testTag("surahSearch_field").zadClickable { Nav.go("surah", n) }
                    .heightIn(min = dpx(DesignTokens.TOUCH_TARGET_DP.toFloat())).testTag("qsearch_hit_$n"),
                headlineContent = { Text(ar("$n. ${s.name}")) },
                supportingContent = { Text(ar("${s.type} • ${Digits.num(s.total)}")) }) } }
        }
    }
}

@Composable
fun JuzMap() = LazyColumn(Modifier.fillMaxSize().padding(Pad.s8)) {
    items(30, key = { k -> k + 1 }) { k -> val j = k + 1; val c = QTools.juz(Data.quran, Data.pages, Data.juz, j)
        CardGlass(Modifier.fillMaxWidth().padding(bottom = Pad.s8)) { Column(Modifier.padding(Pad.s12)) {
            Text("الجزء $j", style = MaterialTheme.typography.titleMedium)
            Text(c.suras.joinToString("، ") { it.name + if (it.part) " (جزء منها)" else "" })
            Text("${Digits.num(c.verses)} آية • الصفحات ${Digits.num(c.p0)}–${Digits.num(c.p1)}", style = MaterialTheme.typography.bodySmall) } } }
}

@Composable
fun QTour() {
    var pg by remember { mutableIntStateOf(1) }
    // A page with no card (empty Quran or page data) used to crash the screen on a non-null assertion (V69).
    val c = QTools.card(Data.quran, Data.pages, Data.juz, pg)
        ?: run { Text("الصفحة غير متاحة الآن", Modifier.padding(Pad.s16).testTag("qt_missing")); return }
    Column(Modifier.fillMaxSize().padding(Pad.s16)) {
        Row { ZadTextButton({ pg = maxOf(1, pg - 1) }, Modifier.testTag("qt_prev")) { Text("السابقة") }; ZadTextButton({ pg = minOf(604, pg + 1) }, Modifier.testTag("qt_next")) { Text("التالية") } }
        Text("صفحة ${ar(c.pg)} من ٦٠٤", style = MaterialTheme.typography.titleMedium)
        Text("تبدأ في الجزء ${Digits.num(c.juz)}")
        Text(c.suras.joinToString("، ") { "${it.name} (${it.from}–${it.to})" })
        Text("${Digits.num(ar(c.verses))} آية • ${ar(c.words)} كلمة — عدّ مباشر من نص المصحف المرفق", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun TextStats() {
    val t = remember { QTools.totals(Data.quran) }
    Column(Modifier.fillMaxSize().padding(Pad.s16)) { Text("الآيات: ${Digits.num(t.first)}"); Text("الكلمات: ${Digits.num(t.second)}"); Text("الحروف: ${Digits.num(t.third)}") }
}
