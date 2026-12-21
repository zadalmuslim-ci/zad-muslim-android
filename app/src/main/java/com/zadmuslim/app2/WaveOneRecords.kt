/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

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
 * الموجة الأولى (دفعة ٢): تمانية قوالب كانت بتخزّن ومحدش بيقرا اللي اتخزّن.
 *
 * قبل: الشاشة العامة [UserDataScreen] بتاخد **سطر عنوان واحد** وتحفظه. يعني «المصاريف» كانت
 * بتخزّن عنوان بلا مبلغ، و«الديون» بلا اتجاه، و«الأهداف» بلا هدف — فأي قراءة بعد كده مش ممكن
 * تكون صح، مهما كتبنا سطر ملخّص. ده الفرق بين «فيه شاشة» و«الميزة موصولة».
 *
 * بعد: كل شاشة هنا بتاخد اللي الميزة محتاجاه فعلًا، وبتقرا اللي اتخزن وبتطلع **رقم محسوب**
 * على الشاشة، والتست بيضغط ويكتب ويتأكد إن الرقم اللي ظهر هو مجموع اللي اتحفظ.
 *
 * الحساب كله في [RecordsCalc] — دالة نقية على `List<UDRow>`، فبتتختبر على الـJVM من غير أندرويد.
 * التخزين هو نفسه [UserData] (نفس المخزن المشفّر، نفس عائلة `ud:`)، فمفيش تخزين جديد ومفيش هجرة.
 */
object WaveOneRecords {
    /** المعرّفات اللي الشاشة المكتوبة دي بتحل محل الشاشة العامة فيها. */
    val IDS: Set<String> = setOf("notes", "journal", "ideas", "contacts", "dates", "debts", "expenses", "goals")

    /** بترسم الشاشة المكتوبة لو الـid واحد منهم، وبترجع false لو الشاشة العامة هي اللي ترسم. */
    @Composable
    fun render(id: String): Boolean {
        when (id) {
            "notes" -> { NotesScreen(); return true }
            "journal" -> { JournalScreen(); return true }
            "ideas" -> { IdeasScreen(); return true }
            "contacts" -> { ContactsScreen(); return true }
            "dates" -> { DatesScreen(); return true }
            "debts" -> { DebtsScreen(); return true }
            "expenses" -> { ExpensesScreen(); return true }
            "goals" -> { GoalsScreen(); return true }
        }
        return false
    }
}

/** حساب نقي لسجلات الموجة الأولى. صفر أندرويد، صفر حالة — عشان يتقاس بالظبط. */
object RecordsCalc {
    /** مبلغ مخزّن كنص. أي نص مش رقم = صفر، مش استثناء يوقف الشاشة. */
    fun amount(text: String): Long = text.trim().toLongOrNull() ?: 0L

    fun sum(rows: List<UDRow>): Long = rows.sumOf { amount(it.text) }

    /** مجموع اليوم المختوم. اليوم صفر = «مش مختوم بتاريخ»، فمش بيتحسب يومًا. */
    fun sumOn(rows: List<UDRow>, day: Long): Long =
        if (day <= 0L) 0L else rows.filter { it.day == day }.sumOf { amount(it.text) }

    /** مجموع آخر [days] يوم شاملة النهاردة. */
    fun sumSince(rows: List<UDRow>, days: Int, today: Long): Long {
        if (days <= 0 || today <= 0L) return 0L
        val from = today - days + 1
        return rows.filter { it.day in from..today }.sumOf { amount(it.text) }
    }

    /** كام يوم فات من آخر قيد مختوم بتاريخه. `null` = مفيش قيد بتاريخه أصلًا. */
    fun daysSinceLast(rows: List<UDRow>, today: Long): Long? {
        if (today <= 0L) return null
        val days = rows.mapNotNull { if (it.day > 0L) it.day else null }
        if (days.isEmpty()) return null
        return today - days.max()
    }

    /** أقرب قيد تاريخه النهاردة أو بعده، وعدد الأيام الباقية. */
    fun nextDated(rows: List<UDRow>, today: Long): Pair<String, Long>? {
        if (today <= 0L) return null
        val next = rows.mapNotNull { r ->
            val d = runCatching { LocalDate.parse(r.text.trim()) }.getOrNull() ?: return@mapNotNull null
            Triple(r.title, d, ChronoUnit.DAYS.between(LocalDate.ofEpochDay(today), d))
        }.filter { it.third >= 0 }.minByOrNull { it.third } ?: return null
        return next.first to next.third
    }

    /** «3/10» → (٣، ١٠). أي شكل تاني = null، والصف بيتقال عليه إنه مش مفهوم. */
    fun pair(text: String): Pair<Long, Long>? {
        val p = text.trim().split('/')
        if (p.size != 2) return null
        val a = p[0].trim().toLongOrNull() ?: return null
        val b = p[1].trim().toLongOrNull() ?: return null
        return a to b
    }

    /** النسبة المئوية بلا قسمة على صفر. الهدف صفر ⇒ صفر. */
    fun percent(done: Long, total: Long): Long = if (total <= 0L) 0L else (done * 100L / total)
}

/** خانة إدخال واحدة بالشكل الموحّد (زجاج + تاج). [digits] = أرقام بس. */
@Composable
internal fun WaveField(value: String, onChange: (String) -> Unit, label: String, tag: String, digits: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = { s -> onChange(if (digits) s.filter { it.isDigit() } else s) },
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag(tag),
    )
}

internal fun todayEpoch(): Long = LocalDate.now().toEpochDay()

/** «ملاحظاتي وقوائمي»: الملاحظة، وعدّاد، ودوّر في اللي اتخزن فعلًا. */
@Composable
private fun NotesScreen() {
    val id = "notes"
    var text by remember(id) { mutableStateOf("") }
    var query by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    // 2026-12-21 (طلب محمد): «تحرير وحذف بس». المحرَّر = فهرس الصف في `rows` (مش في `shown`) — الحفظ والبحث ما اتلمسوش.
    var editing by remember(id) { mutableIntStateOf(-1) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val shown = remember(rows, query) {
        if (query.isBlank()) rows else rows.filter { it.title.contains(query, true) || it.text.contains(query, true) }
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("notes_root")) {
        Text("ملاحظاتي وقوائمي", style = MaterialTheme.typography.titleLarge)
        WaveField(text, { text = it; fail = null }, "أضف ملاحظة", "notes_input")
        ZadTextButton({
            val at = editing
            val ok = if (at >= 0) {
                val old = rows.getOrNull(at)
                if (old == null) false else UserData.replaceAt(id, at, UDRow(text.trim(), old.text, old.day))
            } else UserData.add(id, UDRow(text.trim(), "", todayEpoch()))
            if (ok) { text = ""; editing = -1; tick++; fail = null } else fail = SaveNote.FAILED
        }, Modifier.testTag("notes_add"), enabled = text.isNotBlank()) { Text(if (editing >= 0) "حفظ التعديل" else "أضف") }
        if (editing >= 0) {
            ZadTextButton({ editing = -1; text = "" }, Modifier.testTag("notes_edit_cancel")) { Text("إلغاء التحرير") }
        }
        SaveNoteLine(fail, "notes_save_note")
        Text(ar(rows.size) + " ملاحظة · ظاهر " + ar(shown.size), Modifier.testTag("notes_out"))
        WaveField(query, { query = it }, "دوّر في الملاحظات", "notes_query")
        when {
            rows.isEmpty() -> Text("مفيش ملاحظات بعد — أضف أول واحدة.", Modifier.testTag("notes_empty"))
            shown.isEmpty() -> Text("مفيش ملاحظة فيها «" + query + "».", Modifier.testTag("notes_none"))
            else -> LazyColumn(Modifier.fillMaxWidth().testTag("notes_list")) {
                itemsIndexed(shown) { _, r ->
                    val at = rows.indexOf(r)
                    Row(Modifier.fillMaxWidth()) {
                        Text("• " + r.title, Modifier.weight(1f).padding(vertical = Pad.s6))
                        if (at >= 0) {
                            ZadTextButton({ text = r.title; editing = at }, Modifier.testTag("notes_edit_" + at)) { Text("تحرير") }
                            ZadTextButton({
                                // الحذف: نفس المخزن ونفس الترميز — `removeAt` موجودة ومختبرة، الشاشة كانت مش بتستخدمها.
                                if (UserData.removeAt(id, at)) { if (editing == at) { editing = -1; text = "" }; tick++; fail = null } else fail = SaveNote.FAILED
                            }, Modifier.testTag("notes_delete_" + at)) { Text("حذف") }
                        }
                    }
                }
            }
        }
    }
}

/** «دفتري الخاص»: كتابة اليوم، وعدد الكتابات، وآخر كتابة إمتى. */
@Composable
private fun JournalScreen() {
    val id = "journal"
    var text by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val today = todayEpoch()
    val todayCount = rows.count { it.day == today }
    val since = RecordsCalc.daysSinceLast(rows, today)
    val last = when (since) {
        null -> "—"
        0L -> "النهاردة"
        1L -> "إمبارح"
        else -> "من " + ar(since.toString()) + " يوم"
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("journal_root")) {
        Text("دفتري الخاص", style = MaterialTheme.typography.titleLarge)
        WaveField(text, { text = it; fail = null }, "اكتب النهاردة", "journal_input")
        ZadTextButton({
            if (UserData.add(id, UDRow(text.trim(), "", today))) { text = ""; tick++; fail = null } else fail = SaveNote.FAILED
        }, Modifier.testTag("journal_add"), enabled = text.isNotBlank()) { Text("أضف") }
        SaveNoteLine(fail, "journal_save_note")
        Text(
            ar(rows.size) + " كتابة · النهاردة " + ar(todayCount) + " · آخر كتابة " + last,
            Modifier.testTag("journal_out"),
        )
        if (rows.isEmpty()) Text("مفيش كتابة بعد — أول سطر بيتسجّل بتاريخه.", Modifier.testTag("journal_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("journal_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title, Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «صندوق الأفكار»: الفكرة، وعدد المنفَّذ منها ونسبته. */
@Composable
private fun IdeasScreen() {
    val id = "ideas"
    var text by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val done = rows.count { it.text.trim() == "1" }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("ideas_root")) {
        Text("صندوق الأفكار", style = MaterialTheme.typography.titleLarge)
        WaveField(text, { text = it; fail = null }, "أضف فكرة", "ideas_input")
        ZadTextButton({
            if (UserData.add(id, UDRow(text.trim(), "0", todayEpoch()))) { text = ""; tick++; fail = null } else fail = SaveNote.FAILED
        }, Modifier.testTag("ideas_add"), enabled = text.isNotBlank()) { Text("أضف") }
        SaveNoteLine(fail, "ideas_save_note")
        Text(
            ar(rows.size) + " فكرة · " + ar(done) + " منفذة · " + ar(RecordsCalc.percent(done.toLong(), rows.size.toLong()).toString()) + "٪",
            Modifier.testTag("ideas_out"),
        )
        if (rows.isEmpty()) Text("مفيش أفكار بعد.", Modifier.testTag("ideas_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("ideas_list")) {
            itemsIndexed(rows) { i, r ->
                Column(Modifier.fillMaxWidth().padding(vertical = Pad.s6)) {
                    Text((if (r.text.trim() == "1") "✔ " else "• ") + r.title)
                    ZadTextButton({
                        val copy = UserData.rows(id).toMutableList()
                        if (i in copy.indices) {
                            copy[i] = UDRow(copy[i].title, if (copy[i].text.trim() == "1") "0" else "1", copy[i].day)
                            if (UserData.put(id, UserData.encodeRows(copy))) { tick++; fail = null } else fail = SaveNote.FAILED
                        }
                    }, Modifier.testTag("ideas_toggle_$i")) { Text(if (r.text.trim() == "1") "رجّعها" else "تم") }
                }
            }
        }
    }
}

/** «دفتر الأرقام والأسماء»: اسم + رقم، ودوّر بالاسم أو بالرقم. */
@Composable
private fun ContactsScreen() {
    val id = "contacts"
    var name by remember(id) { mutableStateOf("") }
    var number by remember(id) { mutableStateOf("") }
    var query by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val shown = remember(rows, query) {
        if (query.isBlank()) rows else rows.filter { it.title.contains(query, true) || it.text.contains(query, true) }
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("contacts_root")) {
        Text("دفتر الأرقام والأسماء", style = MaterialTheme.typography.titleLarge)
        WaveField(name, { name = it; fail = null }, "الاسم", "contacts_name")
        WaveField(number, { number = it; fail = null }, "الرقم", "contacts_number", digits = true)
        ZadTextButton({
            when {
                name.isBlank() -> fail = "اكتب الاسم الأول"
                number.isBlank() -> fail = "اكتب الرقم — أرقام بس"
                UserData.add(id, UDRow(name.trim(), number.trim(), todayEpoch())) -> { name = ""; number = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("contacts_add")) { Text("أضف") }
        SaveNoteLine(fail, "contacts_save_note")
        Text(ar(rows.size) + " اسم · ظاهر " + ar(shown.size), Modifier.testTag("contacts_out"))
        WaveField(query, { query = it }, "دوّر بالاسم أو الرقم", "contacts_query")
        if (rows.isEmpty()) Text("مفيش أرقام بعد.", Modifier.testTag("contacts_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("contacts_list")) {
            itemsIndexed(shown) { _, r -> Text("• " + r.title + " — " + ar(r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «دفتر المناسبات»: اسم + تاريخ، وأقرب مناسبة والأيام الباقية. */
@Composable
private fun DatesScreen() {
    val id = "dates"
    var name by remember(id) { mutableStateOf("") }
    var date by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val next = remember(rows, tick) { RecordsCalc.nextDated(rows, todayEpoch()) }
    val bad = remember(rows, tick) { countdownBadDateCount(rows) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("dates_root")) {
        Text("دفتر المناسبات", style = MaterialTheme.typography.titleLarge)
        WaveField(name, { name = it; fail = null }, "اسم المناسبة", "dates_name")
        WaveField(date, { date = it; fail = null }, "التاريخ (سنة-شهر-يوم)", "dates_date")
        ZadTextButton({
            val d = runCatching { LocalDate.parse(date.trim()) }.getOrNull()
            when {
                name.isBlank() -> fail = "اكتب اسم المناسبة الأول"
                d == null -> fail = "التاريخ مش مفهوم — اكتبه بالشكل ده: 2027-03-15"
                UserData.add(id, UDRow(name.trim(), date.trim(), todayEpoch())) -> { name = ""; date = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("dates_add")) { Text("أضف") }
        SaveNoteLine(fail, "dates_save_note")
        Text(
            if (next == null) "مفيش مناسبة جاية مسجّلة." else next.first + " · باقي " + ar(next.second.toString()) + " يوم",
            Modifier.testTag("dates_out"),
        )
        if (bad > 0) {
            Text(
                "تاريخ غير مفهوم: " + ar(bad.toString()) + " مناسبة مش داخلة في الحساب — احذفها وضيفها بالشكل ده: 2027-03-15.",
                Modifier.testTag("dates_bad"),
            )
        }
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("dates_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + " — " + ar(r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «الديون والسلف»: ليّ وعليّ، والصافي. المبلغ بيتخزن بإشارته. */
@Composable
private fun DebtsScreen() {
    val id = "debts"
    var person by remember(id) { mutableStateOf("") }
    var amount by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val mine = rows.sumOf { v -> val a = RecordsCalc.amount(v.text); if (a > 0L) a else 0L }
    val owed = rows.sumOf { v -> val a = RecordsCalc.amount(v.text); if (a < 0L) -a else 0L }
    fun save(sign: Long) {
        val v = amount.toLongOrNull() ?: 0L
        when {
            person.isBlank() -> fail = "اكتب اسم الشخص الأول"
            v <= 0L -> fail = "اكتب مبلغ أكبر من صفر"
            UserData.add(id, UDRow(person.trim(), (v * sign).toString(), todayEpoch())) -> {
                person = ""; amount = ""; tick++; fail = null
            }
            else -> fail = SaveNote.FAILED
        }
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("debts_root")) {
        Text("الديون والسلف", style = MaterialTheme.typography.titleLarge)
        WaveField(person, { person = it; fail = null }, "اسم الشخص", "debts_person")
        WaveField(amount, { amount = it; fail = null }, "المبلغ", "debts_amount", digits = true)
        ZadTextButton({ save(1L) }, Modifier.testTag("debts_add_mine")) { Text("ليّ") }
        ZadTextButton({ save(-1L) }, Modifier.testTag("debts_add_owed")) { Text("عليّ") }
        SaveNoteLine(fail, "debts_save_note")
        Text(
            "ليّ " + ar(mine.toString()) + " · عليّ " + ar(owed.toString()) + " · الصافي " + ar((mine - owed).toString()),
            Modifier.testTag("debts_out"),
        )
        if (rows.isEmpty()) Text("مفيش ديون مسجّلة.", Modifier.testTag("debts_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("debts_list")) {
            itemsIndexed(rows) { _, r ->
                val a = RecordsCalc.amount(r.text)
                Text(
                    "• " + r.title + " — " + (if (a < 0L) "عليّ " else "ليّ ") + ar((if (a < 0L) -a else a).toString()),
                    Modifier.padding(vertical = Pad.s6),
                )
            }
        }
    }
}

/** «دفتر المصاريف»: مبلغ + بيان، ومجموع النهاردة ومجموع آخر ٣٠ يوم. */
@Composable
private fun ExpensesScreen() {
    val id = "expenses"
    var amount by remember(id) { mutableStateOf("") }
    var note by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val today = todayEpoch()
    val todaySum = RecordsCalc.sumOn(rows, today)
    val monthSum = RecordsCalc.sumSince(rows, 30, today)
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("expenses_root")) {
        Text("دفتر المصاريف", style = MaterialTheme.typography.titleLarge)
        WaveField(amount, { amount = it; fail = null }, "المبلغ", "expenses_amount", digits = true)
        WaveField(note, { note = it; fail = null }, "على إيه", "expenses_note")
        ZadTextButton({
            val v = amount.toLongOrNull() ?: 0L
            if (v <= 0L) fail = "اكتب مبلغ أكبر من صفر"
            else if (UserData.add(id, UDRow(note.ifBlank { "مصروف" }, v.toString(), today))) {
                amount = ""; note = ""; tick++; fail = null
            } else fail = SaveNote.FAILED
        }, Modifier.testTag("expenses_add")) { Text("أضف") }
        SaveNoteLine(fail, "expenses_save_note")
        Text(
            "النهاردة " + ar(todaySum.toString()) + " · آخر ٣٠ يوم " + ar(monthSum.toString()) + " · " + ar(rows.size) + " عملية",
            Modifier.testTag("expenses_out"),
        )
        if (rows.isEmpty()) Text("مفيش مصاريف مسجّلة.", Modifier.testTag("expenses_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("expenses_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + " — " + ar(r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «أهدافي ومراحلها»: هدف + عدد خطوات، والتقدّم المحسوب من المخزن. */
@Composable
private fun GoalsScreen() {
    val id = "goals"
    var text by remember(id) { mutableStateOf("") }
    var target by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val pairs = rows.mapNotNull { RecordsCalc.pair(it.text) }
    val done = pairs.sumOf { it.first }
    val total = pairs.sumOf { it.second }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("goals_root")) {
        Text("أهدافي ومراحلها", style = MaterialTheme.typography.titleLarge)
        WaveField(text, { text = it; fail = null }, "الهدف", "goals_input")
        WaveField(target, { target = it; fail = null }, "عدد الخطوات", "goals_target", digits = true)
        ZadTextButton({
            val t = target.toLongOrNull() ?: 0L
            when {
                text.isBlank() -> fail = "اكتب الهدف الأول"
                t <= 0L -> fail = "اكتب عدد خطوات أكبر من صفر"
                UserData.add(id, UDRow(text.trim(), "0/" + t, todayEpoch())) -> { text = ""; target = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("goals_add")) { Text("أضف") }
        SaveNoteLine(fail, "goals_save_note")
        Text(
            ar(done.toString()) + " من " + ar(total.toString()) + " · " + ar(RecordsCalc.percent(done, total).toString()) + "٪",
            Modifier.testTag("goals_out"),
        )
        if (rows.isEmpty()) Text("مفيش أهداف بعد.", Modifier.testTag("goals_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("goals_list")) {
            itemsIndexed(rows) { i, r ->
                val p = RecordsCalc.pair(r.text)
                Column(Modifier.fillMaxWidth().padding(vertical = Pad.s6)) {
                    Text("• " + r.title + " — " + ar((p?.first ?: 0L).toString()) + "/" + ar((p?.second ?: 0L).toString()))
                    ZadTextButton({
                        val copy = UserData.rows(id).toMutableList()
                        val cur = if (i in copy.indices) RecordsCalc.pair(copy[i].text) else null
                        if (cur != null && i in copy.indices && cur.first < cur.second) {
                            copy[i] = UDRow(copy[i].title, (cur.first + 1).toString() + "/" + cur.second, copy[i].day)
                            if (UserData.put(id, UserData.encodeRows(copy))) { tick++; fail = null } else fail = SaveNote.FAILED
                        }
                    }, Modifier.testTag("goals_step_$i"), enabled = p != null && p.first < p.second) { Text("خطوة") }
                }
            }
        }
    }
}
