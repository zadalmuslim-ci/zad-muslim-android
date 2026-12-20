/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.unit.dp
import com.zadmuslim.app2.ui.Pad

/**
 * الموجة الأولى (دفعة ٤): تمانية قوالب تانية من `docs/WAVE1_32.tsv`.
 *
 * نفس الشكل: مدخل بيسجّل اللي الميزة محتاجاه، ومخرج **محسوب من اللي اتخزن**، وتست بيقيس الرقم.
 * التخزين [UserData] زي ما هو — مفيش مخزن جديد ومفيش هجرة.
 */
object WaveOneRecords3 {
    val IDS: Set<String> = setOf("b20Ibadah", "iweek", "lifeChart", "spiritDash", "plans", "b3Teacher", "b3Cert", "duanames")

    @Composable
    fun render(id: String): Boolean {
        when (id) {
            "b20Ibadah" -> { IbadahScreen(); return true }
            "iweek" -> { IWeekScreen(); return true }
            "lifeChart" -> { LifeChartScreen(); return true }
            "spiritDash" -> { SpiritDashScreen(); return true }
            "plans" -> { PlansScreen(); return true }
            "b3Teacher" -> { TeacherScreen(); return true }
            "b3Cert" -> { CertScreen(); return true }
            "duanames" -> { DuaNamesScreen(); return true }
        }
        return false
    }
}

/** متوسط أعداد صحيحة بلا قسمة على صفر. */
private fun avg(rows: List<UDRow>): Long = if (rows.isEmpty()) 0L else RecordsCalc.sum(rows) / rows.size

/** «سجل العبادات»: عبادة اتعملت، والمخرج عدّاد النهاردة والإجمالي. */
@Composable
private fun IbadahScreen() {
    val id = "b20Ibadah"
    var text by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val today = todayEpoch()
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("b20Ibadah_root")) {
        Text("سجل العبادات", style = MaterialTheme.typography.titleLarge)
        WaveField(text, { text = it; fail = null }, "عبادة", "b20Ibadah_input")
        ZadTextButton({
            if (UserData.add(id, UDRow(text.trim(), "1", today))) { text = ""; tick++; fail = null } else fail = SaveNote.FAILED
        }, Modifier.testTag("b20Ibadah_add"), enabled = text.isNotBlank()) { Text("سجّل") }
        SaveNoteLine(fail, "b20Ibadah_save_note")
        Text(
            "النهاردة " + ar(rows.count { it.day == today }) + " · إجمالي " + ar(rows.size),
            Modifier.testTag("b20Ibadah_out"),
        )
        if (rows.isEmpty()) Text("مفيش عبادات مسجّلة بعد.", Modifier.testTag("b20Ibadah_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("b20Ibadah_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title, Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «أسبوعك الإيماني»: عمل + عدّاد آخر ٧ أيام والنهاردة. */
@Composable
private fun IWeekScreen() {
    val id = "iweek"
    var text by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val today = todayEpoch()
    val week = rows.count { it.day in (today - 6)..today }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("iweek_root")) {
        Text("أسبوعك الإيماني", style = MaterialTheme.typography.titleLarge)
        WaveField(text, { text = it; fail = null }, "عمل عملته", "iweek_input")
        ZadTextButton({
            if (UserData.add(id, UDRow(text.trim(), "1", today))) { text = ""; tick++; fail = null } else fail = SaveNote.FAILED
        }, Modifier.testTag("iweek_add"), enabled = text.isNotBlank()) { Text("سجّل") }
        SaveNoteLine(fail, "iweek_save_note")
        Text(
            "آخر ٧ أيام " + ar(week) + " · النهاردة " + ar(rows.count { it.day == today }),
            Modifier.testTag("iweek_out"),
        )
        if (rows.isEmpty()) Text("مفيش أعمال مسجّلة بعد.", Modifier.testTag("iweek_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("iweek_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title, Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «لوحة الحياة الإيمانية»: درجة اليوم، والمخرج آخر درجة والمتوسط. */
@Composable
private fun LifeChartScreen() {
    val id = "lifeChart"
    var score by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("lifeChart_root")) {
        Text("لوحة الحياة الإيمانية", style = MaterialTheme.typography.titleLarge)
        WaveField(score, { score = it; fail = null }, "درجة اليوم من ١٠", "lifeChart_score", digits = true)
        ZadTextButton({
            val v = score.toLongOrNull() ?: 0L
            when {
                v !in 1L..10L -> fail = "الدرجة من ١ لـ١٠"
                UserData.add(id, UDRow("درجة", v.toString(), todayEpoch())) -> { score = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("lifeChart_add")) { Text("سجّل") }
        SaveNoteLine(fail, "lifeChart_save_note")
        Text(
            "آخر درجة " + ar((rows.lastOrNull()?.let { RecordsCalc.amount(it.text) } ?: 0L).toString()) +
                " · المتوسط " + ar(avg(rows).toString()) + " · " + ar(rows.size) + " يوم",
            Modifier.testTag("lifeChart_out"),
        )
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("lifeChart_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + ar(r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «لوحتي الروحية»: درجة، والمخرج عدد الدرجات والمتوسط. */
@Composable
private fun SpiritDashScreen() {
    val id = "spiritDash"
    var score by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("spiritDash_root")) {
        Text("لوحتي الروحية", style = MaterialTheme.typography.titleLarge)
        WaveField(score, { score = it; fail = null }, "درجة من ١٠٠", "spiritDash_score", digits = true)
        ZadTextButton({
            val v = score.toLongOrNull() ?: 0L
            if (v <= 0L) fail = "اكتب درجة أكبر من صفر"
            else if (UserData.add(id, UDRow("درجة", v.toString(), todayEpoch()))) { score = ""; tick++; fail = null }
            else fail = SaveNote.FAILED
        }, Modifier.testTag("spiritDash_add")) { Text("سجّل") }
        SaveNoteLine(fail, "spiritDash_save_note")
        Text(
            ar(rows.size) + " درجة · المتوسط " + ar(avg(rows).toString()),
            Modifier.testTag("spiritDash_out"),
        )
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("spiritDash_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + ar(r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «قوالب الخطط»: خطة + عدد خطواتها، والمخرج عدد الخطط ومجموع الخطوات. */
@Composable
private fun PlansScreen() {
    val id = "plans"
    var text by remember(id) { mutableStateOf("") }
    var steps by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    // 2026-12-20 (قرار المالك): «قوالب» معناها قوالب جاهزة. الأرقام من المصحف المشحون
    // (`Data.pages` — ٦٠٤ صفحة)، مش رقم مكتوب بإيد: أي تغيير في المصحف بيغيّر القوالب معاه.
    val pages = remember { Data.pages.size }
    val templates = remember(pages) {
        if (pages <= 0) emptyList() else listOf(
            Triple("ختمة ٣٠ يوم", 30L, "≈ " + ar(((pages + 29) / 30).toString()) + " صفحة/يوم"),
            Triple("ختمة ٦٠ يوم", 60L, "≈ " + ar(((pages + 59) / 60).toString()) + " صفحة/يوم"),
            Triple("حفظ جزء", (pages / 30).coerceAtLeast(1).toLong(), "جزء = " + ar((pages / 30).toString()) + " صفحة"),
        )
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("plans_root")) {
        Text("قوالب الخطط", style = MaterialTheme.typography.titleLarge)
        if (templates.isNotEmpty()) {
            Text("جاهز من المصحف المشحون (" + ar(pages.toString()) + " صفحة):", Modifier.testTag("plans_ready"))
            templates.forEach { (name, steps, note2) ->
                Text(
                    "• " + name + " — " + ar(steps.toString()) + " خطوة · " + note2,
                    Modifier.fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clickable {
                            if (UserData.add(id, UDRow(name, steps.toString(), todayEpoch()))) { tick++; fail = null }
                            else fail = SaveNote.FAILED
                        }
                        .padding(vertical = Pad.s6),
                )
            }
        }
        WaveField(text, { text = it; fail = null }, "اسم الخطة", "plans_input")
        WaveField(steps, { steps = it; fail = null }, "عدد الخطوات", "plans_steps", digits = true)
        ZadTextButton({
            val n = steps.toLongOrNull() ?: 0L
            when {
                text.isBlank() -> fail = "اكتب اسم الخطة"
                n <= 0L -> fail = "اكتب عدد خطوات أكبر من صفر"
                UserData.add(id, UDRow(text.trim(), n.toString(), todayEpoch())) -> { text = ""; steps = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("plans_add")) { Text("أضف") }
        SaveNoteLine(fail, "plans_save_note")
        Text(
            ar(rows.size) + " خطة · " + ar(RecordsCalc.sum(rows).toString()) + " خطوة",
            Modifier.testTag("plans_out"),
        )
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("plans_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + " — " + ar(r.text) + " خطوة", Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «سجل الطالب»: طالب + درجته، والمخرج عدد التسجيلات ومتوسط الدرجات. */
@Composable
private fun TeacherScreen() {
    val id = "b3Teacher"
    var student by remember(id) { mutableStateOf("") }
    var grade by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("b3Teacher_root")) {
        Text("سجل الطالب", style = MaterialTheme.typography.titleLarge)
        WaveField(student, { student = it; fail = null }, "الطالب", "b3Teacher_student")
        WaveField(grade, { grade = it; fail = null }, "الدرجة", "b3Teacher_grade", digits = true)
        ZadTextButton({
            when {
                student.isBlank() -> fail = "اكتب اسم الطالب"
                grade.isBlank() -> fail = "اكتب الدرجة"
                UserData.add(id, UDRow(student.trim(), grade.trim(), todayEpoch())) -> { student = ""; grade = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("b3Teacher_add")) { Text("أضف") }
        SaveNoteLine(fail, "b3Teacher_save_note")
        Text(
            ar(rows.size) + " تسجيل · المتوسط " + ar(avg(rows).toString()),
            Modifier.testTag("b3Teacher_out"),
        )
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("b3Teacher_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + " — " + ar(r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «بطاقة شكر»: لاسم + نص، والمخرج عدد البطاقات وآخر بطاقة جاهزة للمشاركة. */
@Composable
private fun CertScreen() {
    val id = "b3Cert"
    var to by remember(id) { mutableStateOf("") }
    var body by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val last = rows.lastOrNull()
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("b3Cert_root")) {
        Text("بطاقة شكر", style = MaterialTheme.typography.titleLarge)
        WaveField(to, { to = it; fail = null }, "لمين", "b3Cert_to")
        WaveField(body, { body = it; fail = null }, "نص الشكر", "b3Cert_body")
        ZadTextButton({
            when {
                to.isBlank() -> fail = "اكتب اسم اللي هتشكره"
                body.isBlank() -> fail = "اكتب نص الشكر"
                UserData.add(id, UDRow(to.trim(), body.trim(), todayEpoch())) -> { to = ""; body = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("b3Cert_add")) { Text("أضف") }
        SaveNoteLine(fail, "b3Cert_save_note")
        Text(ar(rows.size) + " بطاقة", Modifier.testTag("b3Cert_out"))
        if (last == null) Text("مفيش بطاقات بعد.", Modifier.testTag("b3Cert_empty"))
        else Text("إلى " + last.title + ": " + last.text, Modifier.testTag("b3Cert_card"))
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("b3Cert_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title, Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «الدعاء لمتوفّى بالاسم»: اسم، والمخرج عدد الأسماء وآخرهم. */
@Composable
private fun DuaNamesScreen() {
    val id = "duanames"
    var name by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("duanames_root")) {
        Text("الدعاء لمتوفّى بالاسم", style = MaterialTheme.typography.titleLarge)
        WaveField(name, { name = it; fail = null }, "الاسم", "duanames_input")
        ZadTextButton({
            if (UserData.add(id, UDRow(name.trim(), "", todayEpoch()))) { name = ""; tick++; fail = null } else fail = SaveNote.FAILED
        }, Modifier.testTag("duanames_add"), enabled = name.isNotBlank()) { Text("أضف") }
        SaveNoteLine(fail, "duanames_save_note")
        Text(
            ar(rows.size) + " اسم · آخرهم " + (rows.lastOrNull()?.title ?: "—"),
            Modifier.testTag("duanames_out"),
        )
        if (rows.isEmpty()) Text("مفيش أسماء بعد.", Modifier.testTag("duanames_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("duanames_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title, Modifier.padding(vertical = Pad.s6)) }
        }
    }
}
