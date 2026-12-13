/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import zadcore.ArWord
import zadcore.AskAnswer
import com.zadmuslim.app2.ui.Pad

/**
 * «بحث بجذر الكلمة»: شاشة مستقلة على **نفس محرك** `QAsk` اللي «اسأل التطبيق» بيستخدمه
 * (`ZadAsk.ask` في AskComputed.kt:74) — بلا محرك جديد وبلا نسخة تانية من الفهرس.
 *
 * اللي بيزيد هنا إن الشاشة بتقول **جذر** الكلمة اللي كتبها المستخدم (ArWord.rootOf)،
 * وبترجّع الفقرة واسم الكتاب لكل موضع.
 */
object RootSearchData {

    /** سقف طول استعلام البحث بالجذر — فوقه رسالة للمستخدم بدل تجميد الواجهة. */
    const val MAX_QUERY = 200

    /** جذر الكلمة المعروضة — دالة نقية، بتتست على JVM بلا فهرس. */
    fun rootOf(word: String): String = ArWord.rootOf(word.trim())

    /** اسم الكتاب للموضع: حقل `book` لو موجود، وإلا بادئة المرجع (`path#section` ⇒ `path`). */
    fun bookOf(book: String, ref: String): String =
        if (book.isNotBlank()) book else ref.substringBefore("#").trim()

    // 2026-12-13: `answer.note` و`unit.label` بييجوا من نصوص الكتب، والكتب فيها وسوم `{{…}}`.
    // التحويل هنا كخط دفاع تاني — المصدر الأنضف يتنضّف في البناء، بس المحتوى المشحون أصلًا لسه فيه.
    fun line(answer: AskAnswer?): String = Markers.resolve(when {
        answer == null -> ""
        !answer.understood -> answer.note
        else -> ar(answer.number) + " " + (answer.unit?.label ?: "")
    })
}

@Composable
fun RootSearchScreen() {
    var q by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<AskAnswer?>(null) }
    var busy by remember { mutableStateOf(false) }
    var gen by remember { mutableIntStateOf(0) }
    val tooLong = q.length > RootSearchData.MAX_QUERY
    val root = remember(q) { if (q.isBlank() || tooLong) "" else RootSearchData.rootOf(q) }

    LaunchedEffect(gen) {
        if (gen == 0) return@LaunchedEffect
        val text = q.trim()
        if (text.isEmpty()) { answer = null; return@LaunchedEffect }
        busy = true
        answer = withContext(Dispatchers.Default) { ZadAsk.ask(text) }
        busy = false
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("root_search_screen"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "t") {
            Text(
                "بحث بجذر الكلمة",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s12)
                    .testTag("root_search_title"),
            )
        }
        item(key = "f") {
            Column(Modifier.fillMaxWidth().padding(horizontal = Pad.s16)) {
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it.take(RootSearchData.MAX_QUERY + 1) },
                    label = { Text("اكتب كلمة: صبر · الصابرين · استغفار") },
                    modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("root_search_field"),
                )
                Text(
                    when {
                        tooLong -> "الكلمة أطول من ${RootSearchData.MAX_QUERY} حرف — قصّرها"
                        root.isBlank() -> "الجذر: —"
                        else -> "الجذر: " + root
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().padding(vertical = Pad.s6).testTag("root_search_root"),
                )
                ZadTextButton({ if (q.isNotBlank()) gen++ }, modifier = Modifier.testTag("root_search_go")) { Text("ابحث") }
            }
        }
        if (busy) {
            item(key = "busy") {
                Text("بيدوّر…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = Pad.s16).testTag("root_search_busy"))
            }
        }
        val a = answer
        if (a != null && !busy) {
            item(key = "line") {
                Text(
                    RootSearchData.line(a),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s8).testTag("root_search_line"),
                )
            }
            itemsIndexed(a.positions) { i, pos ->
                Column(Modifier.fillMaxWidth().padding(horizontal = Pad.s16, vertical = Pad.s6)) {
                    // 2026-12-13: مواضع «بحث بالجذر» من نص الكتب مباشرة — الوسوم بتتفكّ قبل العرض.
                    Text(Markers.resolve(pos.text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("root_search_text_$i"))
                    Text(
                        RootSearchData.bookOf(pos.book, pos.ref),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.testTag("root_search_book_$i"),
                    )
                }
            }
        }
    }
}
