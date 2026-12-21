/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.ReadFail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * الموجة الأولى من الـ`unavailable` (2026-12-13): خمس شاشات كانت مدخل كتالوج بقوالب عامة
 * (عنوان/نص/تاريخ) ومفيش لها سلوك. كل واحدة هنا بقت **مدخل مكتوب + مخرَج محسوب + حفظ**.
 *
 * تعريف «شغّال» اللي بنينا عليه: اللي المستخدم بيدخّله بيتحفظ، وبيتقري تاني بعد إعادة التشغيل،
 * وبيحرّك مخرَج ظاهر على الشاشة، والتست بيضغط ويتأكد الرقم اللي اتغيّر.
 *
 * **مفيش تخزين جديد:** كلهم بيستعملوا [UserData] (نفس المخزن المشفّر اللي باقي شاشات المستخدم بتستعمله).
 */
object WaveOne {
    /** المعرّفات اللي الشاشة العامة بتتستبدل فيها بالشاشة المكتوبة. */
    val IDS: Set<String> = setOf("b20Sadaqa", "b20Countdown", "budget", "b3Prio", "b20Shop") + WaveOneRecords.IDS + WaveOneRecords2.IDS + WaveOneRecords3.IDS + WaveOneRecords4.IDS + WaveOneRecords5.IDS

    /** بترسم الشاشة المكتوبة لو الـid واحد منهم، وبترجع false لو الشاشة العامة هي اللي ترسم. */
    @Composable
    fun render(id: String): Boolean {
        // 2026-12-14: دفعة ٢ من الموجة الأولى (ملاحظات · دفتر · أفكار · أرقام · مناسبات · ديون ·
        // مصاريف · أهداف) — كل واحدة بقت شاشة مكتوبة بتقرا اللي اتخزن وبتطلع رقم محسوب.
        if (WaveOneRecords.render(id)) return true
        if (WaveOneRecords2.render(id)) return true
        if (WaveOneRecords3.render(id)) return true
        if (WaveOneRecords4.render(id)) return true
        if (WaveOneRecords5.render(id)) return true
        when (id) {
            "b20Sadaqa" -> { SadaqaScreen(); return true }
            "b20Countdown" -> { CountdownScreen(); return true }
            "budget" -> { BudgetScreen(); return true }
            "b3Prio" -> { ListScreen(id, "أولويات اليوم", "أضف أولوية", "prio"); return true }
            "b20Shop" -> { ListScreen(id, "قائمة المشتريات", "أضف صنفًا", "shop"); return true }
        }
        return false
    }
}

private fun today(): Long = LocalDate.now().toEpochDay()

/** «صدقة جارية»: مبلغ + ملاحظة، والمخرَج الإجمالي وعدد المرات. */
@Composable
private fun SadaqaScreen() {
    val id = "b20Sadaqa"
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    // 2026-12-13: فشل الحفظ بيتقال للمستخدم في سطر، والقايمة بترجع تقرا من المخزن — العنصر
    // اللي ما اتحفظش ما بيظهرش كأنه اتحفظ، والخانة ما بتتفضّاش عشان المحاولة تبقى ممكنة.
    var fail by remember { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val total = rows.sumOf { it.text.toLongOrNull() ?: 0L }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("sadaqa_root")) {
        Text("صدقة جارية", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = amount, onValueChange = { s -> amount = s.filter { it.isDigit() } },
            label = { Text("المبلغ") }, singleLine = true,
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("sadaqa_amount"),
        )
        OutlinedTextField(
            value = note, onValueChange = { note = it },
            label = { Text("ملاحظة") }, singleLine = true,
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("sadaqa_note"),
        )
        ZadTextButton({
            val v = amount.toLongOrNull() ?: 0L
            if (v > 0) {
                if (UserData.add(id, UDRow(note.ifBlank { "صدقة" }, v.toString(), today()))) {
                    amount = ""; note = ""; tick++; fail = null
                } else fail = SaveNote.FAILED
            }
        }, Modifier.testTag("sadaqa_add")) { Text("أضف") }
        SaveNoteLine(fail, "sadaqa_save_note")
        Text(ar(total.toString()) + " · " + ar(rows.size) + " مرة", Modifier.testTag("sadaqa_total"))
        if (rows.isEmpty()) Text("مفيش صدقات مسجّلة بعد.", Modifier.testTag("sadaqa_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("sadaqa_list")) {
            itemsIndexed(rows) { _, r -> Text(r.title + " — " + ar((r.text.toLongOrNull() ?: 0L).toString())) }
        }
    }
}

// نصوص رفض الإضافة في شاشة المناسبات — جملة واحدة تقول للمستخدم يعمل إيه، بلا مصطلحات.
private const val CD_NEED_NAME = "اكتب اسم المناسبة الأول"
private const val CD_BAD_DATE = "التاريخ مش مفهوم — اكتبه بالشكل ده: 2027-03-15"

/**
 * عدد الصفوف اللي تاريخها مش مفهوم. دالة نقيّة عشان تتقاس بتست،
 * والشاشة بتعرض الرقم بدل ما المناسبة تختفي من القايمة بلا أثر.
 */
internal fun countdownBadDateCount(rows: List<UDRow>): Int =
    rows.count { r -> runCatching { LocalDate.parse(r.text.trim()) }.isFailure }

/** «المناسبات»: اسم + تاريخ، والمخرَج أقرب مناسبة والباقي عليها بالأيام. */
@Composable
private fun CountdownScreen() {
    val id = "b20Countdown"
    var name by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    var fail by remember { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val now = today()
    val parsed = rows.mapNotNull { r ->
        val d = runCatching { LocalDate.parse(r.text.trim()) }.getOrNull() ?: return@mapNotNull null
        Triple(r.title, d, ChronoUnit.DAYS.between(LocalDate.now(), d))
    }.sortedBy { it.third }
    // 2026-12-14: مناسبة محفوظة بتاريخ مش مفهوم كانت بتختفي من القايمة بلا أثر:
    // المستخدم يشوف المناسبة مختفية ومايعرفش ليه. العدد بقى معلن ومسمّى.
    val badDates = countdownBadDateCount(rows)
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("countdown_root")) {
        Text("المناسبات الهجرية", style = MaterialTheme.typography.titleLarge)
        // 2026-12-20 (قرار الوكيل): الشاشة اسمها «هجرية» وكانت بتاخد ميلادي بس. المناسبات الثابتة
        // بقت محسوبة من جدول أم القرى المشحون، والمستخدم مش مطالب يكتبها بإيده.
        val hijriTable = remember { Data.hijOrNull() }
        val upcoming = remember(hijriTable) {
            if (hijriTable == null) emptyList() else HijriOccasions.next(hijriTable, LocalDate.now())
        }
        if (upcoming.isNotEmpty()) {
            Text("محسوبة من التقويم الهجري المشحون:", Modifier.testTag("countdown_hijri"))
            upcoming.forEach { (n, d) ->
                Text(
                    "• " + n + " — " + d.toString() + " · باقي " +
                        ar(ChronoUnit.DAYS.between(LocalDate.now(), d).toString()) + " يوم",
                    Modifier.padding(vertical = Pad.s3),
                )
            }
        }
        OutlinedTextField(
            value = name, onValueChange = { name = it; fail = null }, label = { Text("اسم المناسبة") }, singleLine = true,
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("countdown_name"),
        )
        OutlinedTextField(
            value = date, onValueChange = { date = it; fail = null }, label = { Text("تاريخ ميلادي (سنة-شهر-يوم)") }, singleLine = true,
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("countdown_date"),
        )
        // 2026-12-14 (سويب ٣٣٠ صف): الضغطة كانت بتتبلع في صمت — اسم فاضي أو تاريخ مش مفهوم = مفيش أي رد
        // على الشاشة، فيبان الزرار ميت وهو شغال. كل رفض بقى ليه جملة تقول للمستخدم يعمل إيه.
        ZadTextButton({
            val d = date.trim()
            val parsedDate = runCatching { LocalDate.parse(d) }.getOrNull()
            when {
                name.isBlank() -> fail = CD_NEED_NAME
                parsedDate == null -> fail = CD_BAD_DATE
                UserData.add(id, UDRow(name.trim(), d, now)) -> { name = ""; date = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("countdown_add")) { Text("أضف") }
        SaveNoteLine(fail, "countdown_save_note")
        val next = parsed.firstOrNull()
        Text(
            if (next == null) "مفيش مناسبات مسجّلة." else next.first + " · باقي " + ar(next.third.toString()) + " يوم",
            Modifier.testTag("countdown_next"),
        )
        if (badDates > 0) {
            Text(
                "تاريخ غير مفهوم: " + ar(badDates.toString()) + " مناسبة مش ظاهرة في القايمة — احذفها وضيفها بالشكل ده: 2027-03-15.",
                Modifier.testTag("countdown_bad_dates"),
            )
        }
    }
}

/** «الميزانية»: دخل ومصروف، والمخرَج الباقي ونسبته. */
@Composable
private fun BudgetScreen() {
    val id = "budget"
    val saved = remember(id) { mutableStateOf(UserData.inputs(id)) }
    var income by remember { mutableStateOf(saved.value["الدخل"]?.toString() ?: "") }
    var spend by remember { mutableStateOf(saved.value["المصروف"]?.toString() ?: "") }
    var fail by remember { mutableStateOf<String?>(null) }
    val inc = income.toLongOrNull() ?: 0L
    val exp = spend.toLongOrNull() ?: 0L
    val left = inc - exp
    val pct = if (inc <= 0) 0L else (left * 100 / inc)
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("budget_root")) {
        Text("الميزانية", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = income, onValueChange = { s ->
                income = s.filter { it.isDigit() }
                fail = SaveNote.prefs(UserData.setInput(id, "الدخل", income.toLongOrNull() ?: 0L)); saved.value = UserData.inputs(id)
            },
            label = { Text("الدخل") }, singleLine = true,
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("budget_income"),
        )
        OutlinedTextField(
            value = spend, onValueChange = { s ->
                spend = s.filter { it.isDigit() }
                fail = SaveNote.prefs(UserData.setInput(id, "المصروف", spend.toLongOrNull() ?: 0L)); saved.value = UserData.inputs(id)
            },
            label = { Text("المصروف") }, singleLine = true,
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("budget_spend"),
        )
        Text("الباقي " + ar(left.toString()) + " · " + ar(pct.toString()) + "٪", Modifier.testTag("budget_left"))
        SaveNoteLine(fail, "budget_save_note")
    }
}

/** قائمة بمخرَج إنجاز: أولويات اليوم وقائمة المشتريات. */
@Composable
private fun ListScreen(id: String, title: String, hint: String, tag: String) {
    var text by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val done = rows.count { it.day == 1L }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag(tag + "_root")) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = text, onValueChange = { text = it }, label = { Text(hint) }, singleLine = true,
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag(tag + "_input"),
        )
        ZadTextButton({
            if (text.isNotBlank()) {
                if (UserData.add(id, UDRow(text, "", 0L))) { text = ""; tick++; fail = null } else fail = SaveNote.FAILED
            }
        }, Modifier.testTag(tag + "_add")) { Text("أضف") }
        SaveNoteLine(fail, tag + "_save_note")
        Text(ar(done) + " من " + ar(rows.size), Modifier.testTag(tag + "_progress"))
        LazyColumn(Modifier.fillMaxWidth().testTag(tag + "_list")) {
            itemsIndexed(rows) { i, r ->
                Row(Modifier.fillMaxWidth().padding(vertical = Pad.s6)) {
                    Text(if (r.day == 1L) "✔ " else "• ")
                    ZadTextButton({
                        val copy = UserData.rows(id).toMutableList()
                        copy[i] = UDRow(copy[i].title, copy[i].text, if (copy[i].day == 1L) 0L else 1L)
                        // 2026-12-13: العلامة بتتحفظ قبل ما الشاشة تعرضها — الفاشلة بتقولها في سطر.
                        if (UserData.put(id, UserData.encodeRows(copy))) { tick++; fail = null } else fail = SaveNote.FAILED
                    }, Modifier.testTag(tag + "_toggle_$i")) { Text(r.title) }
                }
            }
        }
    }
}
