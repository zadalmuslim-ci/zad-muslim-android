/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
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
 * الموجة الأولى (دفعة ٣): تمانية قوالب تانية من `docs/WAVE1_32.tsv`.
 *
 * نفس شكل دفعة ٢ بالحرف: مدخل بيسجّل اللي الميزة محتاجاه، ومخرج **محسوب من اللي اتخزن**،
 * وتست بيكتب ويضغط ويقرا الرقم من الشاشة ويقرا المخزن تاني. التخزين [UserData] زي ما هو.
 */
object WaveOneRecords2 {
    val IDS: Set<String> = setOf(
        "program", "health", "timetrack", "salahLog", "sadaqa", "myGloss", "noteTags", "b3Dead",
        // 2026-12-14 (مراجعة): `marks` · `highs` · `ahMarks` نفس الحاجة (آية مظلَّلة + ملاحظة، نفس
        // الحقول). بدل تلات قوالب بتعمل نفس الشغل: قالب واحد على `marks`، والتلاتة بيفتحوه،
        // والقايمة بتقرا **اتحاد** المخازين التلاتة فمفيش صف قديم بيختفي.
        "marks", "highs", "ahMarks",
        // 2026-12-14 (قرار main): `tracker` «متابعة صلوات اليوم» بيكتب نفس نوع `salahLog` (صلاة + يوم).
        // قالب واحد، والقايمة بتقرا اتحاد المخزنين، والكتابة على `salahLog`.
        "tracker",
    )

    @Composable
    fun render(id: String): Boolean {
        when (id) {
            "program" -> { ProgramScreen(); return true }
            "health" -> { HealthScreen(); return true }
            "timetrack" -> { TimeTrackScreen(); return true }
            "salahLog" -> { SalahLogScreen(); return true }
            // 2026-12-14 (مراجعة): `sadaqa` و`b20Sadaqa` ميزة واحدة، و`b20Sadaqa` عنده قالب
            // مخصص أصلًا (WaveOne). فبدل شاشة تانية بتعمل نفس الحاجة على مخزن تاني — بنفس مسار
            // الجمع اللي اتعمل في `b20Meds` → `meds`: المعرّف بيفتح نفس الشاشة، ومخزن واحد.
            "sadaqa" -> { WaveOne.render("b20Sadaqa"); return true }
            "myGloss" -> { MyGlossScreen(); return true }
            "noteTags" -> { NoteTagsScreen(); return true }
            "b3Dead" -> { DeadLogScreen(); return true }
            "marks", "highs", "ahMarks" -> { MarksScreen(); return true }
            "tracker" -> { SalahLogScreen(); return true }
        }
        return false
    }
}

/** «برنامجك اليومي»: بند + علامة تنفيذ النهاردة، والمخرج عدّاد اليوم. */
@Composable
private fun ProgramScreen() {
    val id = "program"
    var text by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val today = todayEpoch()
    val todayRows = rows.filter { it.day == today }
    val done = todayRows.count { it.text.trim() == "1" }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("program_root")) {
        Text("برنامجك اليومي", style = MaterialTheme.typography.titleLarge)
        WaveField(text, { text = it; fail = null }, "بند في البرنامج", "program_input")
        ZadTextButton({
            if (UserData.add(id, UDRow(text.trim(), "0", today))) { text = ""; tick++; fail = null } else fail = SaveNote.FAILED
        }, Modifier.testTag("program_add"), enabled = text.isNotBlank()) { Text("أضف") }
        SaveNoteLine(fail, "program_save_note")
        Text("النهاردة " + ar(done) + " من " + ar(todayRows.size), Modifier.testTag("program_out"))
        if (rows.isEmpty()) Text("مفيش بنود بعد.", Modifier.testTag("program_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("program_list")) {
            itemsIndexed(rows) { i, r ->
                Column(Modifier.fillMaxWidth().padding(vertical = Pad.s6)) {
                    Text((if (r.text.trim() == "1") "✔ " else "• ") + r.title)
                    ZadTextButton({
                        val copy = UserData.rows(id).toMutableList()
                        if (i in copy.indices) {
                            copy[i] = UDRow(copy[i].title, if (copy[i].text.trim() == "1") "0" else "1", copy[i].day)
                            if (UserData.put(id, UserData.encodeRows(copy))) { tick++; fail = null } else fail = SaveNote.FAILED
                        }
                    }, Modifier.testTag("program_toggle_$i")) { Text(if (r.text.trim() == "1") "شيل" else "تم") }
                }
            }
        }
    }
}

/** «متتبع صحتي»: قياس + قيمته، والمخرج آخر قياس والفرق عن اللي قبله. */
@Composable
private fun HealthScreen() {
    val id = "health"
    var metric by remember(id) { mutableStateOf("") }
    var value by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val last = rows.lastOrNull()
    val prev = if (rows.size >= 2) rows[rows.size - 2] else null
    val delta = if (last != null && prev != null) RecordsCalc.amount(last.text) - RecordsCalc.amount(prev.text) else 0L
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("health_root")) {
        Text("متتبع صحتي", style = MaterialTheme.typography.titleLarge)
        WaveField(metric, { metric = it; fail = null }, "القياس (وزن · ضغط · سكر)", "health_metric")
        WaveField(value, { value = it; fail = null }, "القيمة", "health_value", digits = true)
        ZadTextButton({
            when {
                metric.isBlank() -> fail = "اكتب اسم القياس"
                value.isBlank() -> fail = "اكتب القيمة"
                UserData.add(id, UDRow(metric.trim(), value.trim(), todayEpoch())) -> { metric = ""; value = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("health_add")) { Text("أضف") }
        SaveNoteLine(fail, "health_save_note")
        Text(
            if (last == null) "مفيش قياسات بعد."
            else last.title + ": " + ar(RecordsCalc.amount(last.text).toString()) +
                (if (prev == null) "" else " · الفرق " + ar(delta.toString())) + " · " + ar(rows.size) + " قياس",
            Modifier.testTag("health_out"),
        )
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("health_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + " — " + ar(r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «ساعة المشاريع»: مشروع + دقايق، والمخرج دقايق النهاردة وأكتر مشروع. */
@Composable
private fun TimeTrackScreen() {
    val id = "timetrack"
    var project by remember(id) { mutableStateOf("") }
    var minutes by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val today = todayEpoch()
    val todayRows = rows.filter { it.day == today }
    val todayMinutes = RecordsCalc.sumOn(rows, today)
    val top = todayRows.groupBy { it.title }.maxByOrNull { g -> g.value.sumOf { RecordsCalc.amount(it.text) } }?.key
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("timetrack_root")) {
        Text("ساعة المشاريع", style = MaterialTheme.typography.titleLarge)
        WaveField(project, { project = it; fail = null }, "المشروع", "timetrack_project")
        WaveField(minutes, { minutes = it; fail = null }, "الدقايق", "timetrack_minutes", digits = true)
        ZadTextButton({
            val v = minutes.toLongOrNull() ?: 0L
            when {
                project.isBlank() -> fail = "اكتب اسم المشروع"
                v <= 0L -> fail = "اكتب دقايق أكبر من صفر"
                UserData.add(id, UDRow(project.trim(), v.toString(), today)) -> { project = ""; minutes = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("timetrack_add")) { Text("أضف") }
        SaveNoteLine(fail, "timetrack_save_note")
        Text(
            "النهاردة " + ar(todayMinutes.toString()) + " دقيقة · " + ar(todayRows.size) + " جلسة" +
                (if (top == null) "" else " · أكتر مشروع: " + top),
            Modifier.testTag("timetrack_out"),
        )
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("timetrack_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + " — " + ar(r.text) + " دقيقة", Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «سجلي وإنجازاتي»: الصلاة اللي اتصلّت النهاردة، والمخرج عدّاد من ٥ + سلسلة أيام. */
@Composable
private fun SalahLogScreen() {
    val id = "salahLog"
    var text by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    // `tracker` مدموج: نفس القالب، وبيقرا اتحاد المخزنين عشان صفوف `tracker` القديمة تفضل ظاهرة.
    val sources = listOf("salahLog", "tracker")
    val rows = remember(tick) { sources.flatMap { UserData.rows(it) } }
    val today = todayEpoch()
    val todayCount = rows.count { it.day == today }
    val streak = UserDataDigest.streakOf(rows, today)
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("salahLog_root")) {
        Text("سجلي وإنجازاتي", style = MaterialTheme.typography.titleLarge)
        WaveField(text, { text = it; fail = null }, "الصلاة", "salahLog_input")
        ZadTextButton({
            if (UserData.add(id, UDRow(text.trim().ifBlank { "صلاة" }, "1", today))) { text = ""; tick++; fail = null } else fail = SaveNote.FAILED
        }, Modifier.testTag("salahLog_add")) { Text("سجّل") }
        SaveNoteLine(fail, "salahLog_save_note")
        Text("النهاردة " + ar(todayCount) + " من " + ar(5) + " · سلسلة " + ar(streak) + " يوم", Modifier.testTag("salahLog_out"))
        if (rows.isEmpty()) Text("مفيش صلوات مسجّلة بعد.", Modifier.testTag("salahLog_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("salahLog_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title, Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «قاموسي الشخصي»: كلمة + معناها، والمخرج عدّاد ودوّر. */
@Composable
private fun MyGlossScreen() {
    val id = "myGloss"
    var word by remember(id) { mutableStateOf("") }
    var meaning by remember(id) { mutableStateOf("") }
    var query by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val shown = remember(rows, query) {
        if (query.isBlank()) rows else rows.filter { it.title.contains(query, true) || it.text.contains(query, true) }
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("myGloss_root")) {
        Text("قاموسي الشخصي", style = MaterialTheme.typography.titleLarge)
        WaveField(word, { word = it; fail = null }, "الكلمة", "myGloss_word")
        WaveField(meaning, { meaning = it; fail = null }, "معناها", "myGloss_meaning")
        ZadTextButton({
            when {
                word.isBlank() -> fail = "اكتب الكلمة"
                meaning.isBlank() -> fail = "اكتب معناها"
                UserData.add(id, UDRow(word.trim(), meaning.trim(), todayEpoch())) -> { word = ""; meaning = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("myGloss_add")) { Text("أضف") }
        SaveNoteLine(fail, "myGloss_save_note")
        Text(ar(rows.size) + " كلمة · ظاهر " + ar(shown.size), Modifier.testTag("myGloss_out"))
        WaveField(query, { query = it }, "دوّر في القاموس", "myGloss_query")
        if (rows.isEmpty()) Text("مفيش كلمات بعد.", Modifier.testTag("myGloss_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("myGloss_list")) {
            itemsIndexed(shown) { _, r -> Text("• " + r.title + " — " + r.text, Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «ملاحظاتي بالوسوم»: ملاحظة + وسم، والمخرج عدّاد الوسم المختار. */
@Composable
private fun NoteTagsScreen() {
    val id = "noteTags"
    var text by remember(id) { mutableStateOf("") }
    var tag by remember(id) { mutableStateOf("") }
    var pick by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val shown = remember(rows, pick) { if (pick.isBlank()) rows else rows.filter { it.text == pick } }
    val tags = remember(rows) { rows.map { it.text }.filter { it.isNotBlank() }.distinct() }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("noteTags_root")) {
        Text("ملاحظاتي بالوسوم", style = MaterialTheme.typography.titleLarge)
        WaveField(text, { text = it; fail = null }, "الملاحظة", "noteTags_input")
        WaveField(tag, { tag = it; fail = null }, "الوسم", "noteTags_tag")
        ZadTextButton({
            when {
                text.isBlank() -> fail = "اكتب الملاحظة"
                tag.isBlank() -> fail = "اكتب وسم عشان تلاقيها بعدين"
                UserData.add(id, UDRow(text.trim(), tag.trim(), todayEpoch())) -> { text = ""; tag = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("noteTags_add")) { Text("أضف") }
        SaveNoteLine(fail, "noteTags_save_note")
        Text(
            ar(rows.size) + " ملاحظة · وسم «" + pick.ifBlank { "الكل" } + "»: " + ar(shown.size) + " · وسوم " + ar(tags.size),
            Modifier.testTag("noteTags_out"),
        )
        WaveField(pick, { pick = it }, "اختار وسم", "noteTags_pick")
        if (rows.isEmpty()) Text("مفيش ملاحظات بعد.", Modifier.testTag("noteTags_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("noteTags_list")) {
            itemsIndexed(shown) { _, r -> Text("• " + r.title + " [" + r.text + "]", Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «سجل الأموات»: اسم + تاريخ، والمخرج عدّاد وأقدم تاريخ وكام يوم فات. */
@Composable
private fun DeadLogScreen() {
    val id = "b3Dead"
    var name by remember(id) { mutableStateOf("") }
    var date by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val today = todayEpoch()
    val dated = remember(rows, tick) {
        rows.mapNotNull { r ->
            val d = runCatching { LocalDate.parse(r.text.trim()) }.getOrNull() ?: return@mapNotNull null
            Triple(r.title, d, ChronoUnit.DAYS.between(d, LocalDate.ofEpochDay(today)))
        }.sortedBy { it.third }
    }
    val last = dated.lastOrNull()
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("b3Dead_root")) {
        Text("سجل الأموات", style = MaterialTheme.typography.titleLarge)
        WaveField(name, { name = it; fail = null }, "الاسم", "b3Dead_name")
        WaveField(date, { date = it; fail = null }, "التاريخ (سنة-شهر-يوم)", "b3Dead_date")
        ZadTextButton({
            val d = runCatching { LocalDate.parse(date.trim()) }.getOrNull()
            when {
                name.isBlank() -> fail = "اكتب الاسم"
                d == null -> fail = "التاريخ مش مفهوم — اكتبه بالشكل ده: 2026-03-15"
                UserData.add(id, UDRow(name.trim(), date.trim(), today)) -> { name = ""; date = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("b3Dead_add")) { Text("أضف") }
        SaveNoteLine(fail, "b3Dead_save_note")
        Text(
            if (last == null) "مفيش أسماء مسجّلة."
            else ar(rows.size) + " اسم · آخرهم " + last.first + " · فات " + ar(last.third.toString()) + " يوم",
            Modifier.testTag("b3Dead_out"),
        )
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("b3Dead_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + " — " + ar(r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/**
 * «مظلَّلاتي» — قالب واحد لثلاث معرّفات (`marks` · `highs` · `ahMarks`).
 *
 * القايمة بتقرا **اتحاد المخازين التلاتة**، والكتابة بتروح على `marks` بس. يعني اللي اتسجّل قبل
 * الدمج تحت `highs` أو `ahMarks` بيفضل ظاهر، ومفيش هجرة ومفيش صف بيضيع.
 */
@Composable
private fun MarksScreen() {
    val id = "marks"
    val sources = listOf("marks", "highs", "ahMarks")
    var ref by remember(id) { mutableStateOf("") }
    var note by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    // 2026-12-14 (عيب مقيس في CI): «آخرها» كانت بتاخد آخر صف في ترتيب المخازين، فالصف القديم
    // في `highs` (يوم ٥) كان بيطلع بعد الجديد اللي اتكتب النهاردة في `marks`. «آخرها» معناها
    // **آخر آية اتسجّلت زمنيًا** — ده اللي المستخدم بيفهمه. الترتيب باليوم، والصفوف بلا تاريخ
    // (`day = 0`) بتيجي الأول. الترتيب مستقر، فصفوف نفس اليوم بيفضلوا بترتيب إدخالهم.
    val rows = remember(id, tick) { sources.flatMap { UserData.rows(it) }.sortedBy { it.day } }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("marks_root")) {
        Text("مظلَّلاتي", style = MaterialTheme.typography.titleLarge)
        WaveField(ref, { ref = it; fail = null }, "الآية (السورة:الآية)", "marks_input")
        WaveField(note, { note = it; fail = null }, "ملاحظة", "marks_note")
        ZadTextButton({
            when {
                ref.isBlank() -> fail = "اكتب الآية الأول"
                UserData.add(id, UDRow(ref.trim(), note.trim(), todayEpoch())) -> { ref = ""; note = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("marks_add")) { Text("أضف") }
        SaveNoteLine(fail, "marks_save_note")
        Text(
            ar(rows.size) + " آية مظلَّلة · آخرها " + (rows.lastOrNull()?.title ?: "—"),
            Modifier.testTag("marks_out"),
        )
        if (rows.isEmpty()) Text("مفيش آيات مظلَّلة بعد.", Modifier.testTag("marks_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("marks_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + (if (r.text.isBlank()) "" else " — " + r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}
