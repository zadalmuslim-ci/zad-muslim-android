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
 * الموجة الأولى (دفعة ٥): ستة قوالب تانية من `docs/WAVE1_32.tsv`.
 *
 * نفس الشكل: مدخل بيسجّل اللي الميزة محتاجاه، ومخرج **محسوب من اللي اتخزن**، وتست بيقيس الرقم.
 */
object WaveOneRecords4 {
    val IDS: Set<String> = setOf("b10vnote", "cards", "hcards", "niyyat", "sharecodes", "tadabburLog")

    @Composable
    fun render(id: String): Boolean {
        when (id) {
            "b10vnote" -> { VerseNoteScreen(); return true }
            "cards" -> { ShareCardsScreen(); return true }
            "hcards" -> { HifzCardsScreen(); return true }
            "niyyat" -> { NiyyatScreen(); return true }
            "sharecodes" -> { ShareCodesScreen(); return true }
            "tadabburLog" -> { TadabburScreen(); return true }
        }
        return false
    }
}

/** «ملاحظات على الآيات»: آية + ملاحظة، والمخرج العدّاد وآخر آية. */
@Composable
private fun VerseNoteScreen() {
    val id = "b10vnote"
    var ref by remember(id) { mutableStateOf("") }
    var note by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("b10vnote_root")) {
        Text("ملاحظات على الآيات", style = MaterialTheme.typography.titleLarge)
        WaveField(ref, { ref = it; fail = null }, "الآية (السورة:الآية)", "b10vnote_ref")
        WaveField(note, { note = it; fail = null }, "الملاحظة", "b10vnote_note")
        ZadTextButton({
            when {
                ref.isBlank() -> fail = "اكتب الآية الأول"
                UserData.add(id, UDRow(ref.trim(), note.trim(), todayEpoch())) -> { ref = ""; note = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("b10vnote_add")) { Text("أضف") }
        SaveNoteLine(fail, "b10vnote_save_note")
        Text(
            ar(rows.size) + " ملاحظة · آخرها " + (rows.lastOrNull()?.title ?: "—"),
            Modifier.testTag("b10vnote_out"),
        )
        if (rows.isEmpty()) Text("مفيش ملاحظات بعد.", Modifier.testTag("b10vnote_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("b10vnote_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + (if (r.text.isBlank()) "" else " — " + r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «بطاقات للمشاركة»: نص البطاقة، والمخرج العدّاد وآخر بطاقة جاهزة للمشاركة. */
@Composable
private fun ShareCardsScreen() {
    val id = "cards"
    var text by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val last = rows.lastOrNull()
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("cards_root")) {
        Text("بطاقات للمشاركة", style = MaterialTheme.typography.titleLarge)
        WaveField(text, { text = it; fail = null }, "نص البطاقة", "cards_input")
        ZadTextButton({
            if (UserData.add(id, UDRow(text.trim(), "", todayEpoch()))) { text = ""; tick++; fail = null } else fail = SaveNote.FAILED
        }, Modifier.testTag("cards_add"), enabled = text.isNotBlank()) { Text("أضف") }
        SaveNoteLine(fail, "cards_save_note")
        Text(ar(rows.size) + " بطاقة", Modifier.testTag("cards_out"))
        if (last == null) Text("مفيش بطاقات بعد.", Modifier.testTag("cards_empty"))
        else Text(last.title, Modifier.testTag("cards_last"))
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("cards_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title, Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «بطاقات الحفظ الجاهزة»: بطاقة + عدد آياتها، والمخرج العدّاد ومجموع الآيات. */
@Composable
private fun HifzCardsScreen() {
    val id = "hcards"
    var text by remember(id) { mutableStateOf("") }
    var ayahs by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    // 2026-12-20 (قرار المالك): «جاهزة» معناها جاهزة فعلًا. البطاقة بتتولّد من المصحف المشحون
    // (`Data.quran` — ١١٤ سورة، `total` = عدد آياتها كما في النص)، والمستخدم بيختار السورة بس.
    // مفيش قايمة أعداد مكتوبة بإيد: أي تحديث للنص المشحون بيوصل للبطاقة لوحده.
    val ready = remember { Data.quran.map { it.name to it.total } }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("hcards_root")) {
        Text("بطاقات الحفظ الجاهزة", style = MaterialTheme.typography.titleLarge)
        if (ready.isNotEmpty()) {
            Text(
                "جاهز من المصحف: " + ar(ready.size) + " سورة · " + ar(ready.sumOf { it.second }) + " آية — دوس على السورة تتضاف بطاقة بعدد آياتها",
                Modifier.testTag("hcards_ready"),
            )
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 200.dp).testTag("hcards_ready_list")) {
                itemsIndexed(ready) { _, s ->
                    Text(
                        "• " + s.first + " — " + ar(s.second) + " آية",
                        Modifier.fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clickable {
                                if (UserData.add(id, UDRow(s.first, s.second.toString(), todayEpoch()))) {
                                    tick++; fail = null
                                } else fail = SaveNote.FAILED
                            }
                            .padding(vertical = Pad.s6),
                    )
                }
            }
        }
        WaveField(text, { text = it; fail = null }, "البطاقة", "hcards_input")
        WaveField(ayahs, { ayahs = it; fail = null }, "عدد الآيات", "hcards_ayahs", digits = true)
        ZadTextButton({
            val n = ayahs.toLongOrNull() ?: 0L
            when {
                text.isBlank() -> fail = "اكتب اسم البطاقة"
                n <= 0L -> fail = "اكتب عدد آيات أكبر من صفر"
                UserData.add(id, UDRow(text.trim(), n.toString(), todayEpoch())) -> { text = ""; ayahs = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("hcards_add")) { Text("أضف") }
        SaveNoteLine(fail, "hcards_save_note")
        Text(
            ar(rows.size) + " بطاقة · " + ar(RecordsCalc.sum(rows).toString()) + " آية",
            Modifier.testTag("hcards_out"),
        )
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("hcards_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + " — " + ar(r.text) + " آية", Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «دفتر نيّات الختمات»: نية + عدد الأجزاء، والمخرج العدّاد ومجموع الأجزاء. */
@Composable
private fun NiyyatScreen() {
    val id = "niyyat"
    var text by remember(id) { mutableStateOf("") }
    var parts by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("niyyat_root")) {
        Text("دفتر نيّات الختمات", style = MaterialTheme.typography.titleLarge)
        WaveField(text, { text = it; fail = null }, "النية", "niyyat_input")
        WaveField(parts, { parts = it; fail = null }, "عدد الأجزاء", "niyyat_parts", digits = true)
        ZadTextButton({
            val n = parts.toLongOrNull() ?: 0L
            when {
                text.isBlank() -> fail = "اكتب النية"
                n <= 0L -> fail = "اكتب عدد أجزاء أكبر من صفر"
                UserData.add(id, UDRow(text.trim(), n.toString(), todayEpoch())) -> { text = ""; parts = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("niyyat_add")) { Text("أضف") }
        SaveNoteLine(fail, "niyyat_save_note")
        Text(
            ar(rows.size) + " نية · " + ar(RecordsCalc.sum(rows).toString()) + " جزء",
            Modifier.testTag("niyyat_out"),
        )
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("niyyat_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + " — " + ar(r.text) + " جزء", Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «مجتمع التجارب — رموز بلا خادم»: رمز بيتشارك، والمخرج العدّاد وآخر رمز. */
@Composable
private fun ShareCodesScreen() {
    val id = "sharecodes"
    var code by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("sharecodes_root")) {
        Text("مجتمع التجارب — رموز بلا خادم", style = MaterialTheme.typography.titleLarge)
        WaveField(code, { code = it; fail = null }, "الرمز", "sharecodes_input")
        ZadTextButton({
            if (UserData.add(id, UDRow(code.trim(), "", todayEpoch()))) { code = ""; tick++; fail = null } else fail = SaveNote.FAILED
        }, Modifier.testTag("sharecodes_add"), enabled = code.isNotBlank()) { Text("أضف") }
        SaveNoteLine(fail, "sharecodes_save_note")
        Text(
            ar(rows.size) + " رمز · آخرها " + (rows.lastOrNull()?.title ?: "—"),
            Modifier.testTag("sharecodes_out"),
        )
        if (rows.isEmpty()) Text("مفيش رموز بعد.", Modifier.testTag("sharecodes_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("sharecodes_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title, Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «مفكرة التدبّر»: آية + تدبّر، والمخرج العدّاد وعدد تدبّرات النهاردة. */
@Composable
private fun TadabburScreen() {
    val id = "tadabburLog"
    var ref by remember(id) { mutableStateOf("") }
    var body by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val today = todayEpoch()
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("tadabburLog_root")) {
        Text("مفكرة التدبّر", style = MaterialTheme.typography.titleLarge)
        WaveField(ref, { ref = it; fail = null }, "الآية", "tadabburLog_ref")
        WaveField(body, { body = it; fail = null }, "التدبّر", "tadabburLog_body")
        ZadTextButton({
            when {
                ref.isBlank() -> fail = "اكتب الآية الأول"
                UserData.add(id, UDRow(ref.trim(), body.trim(), today)) -> { ref = ""; body = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("tadabburLog_add")) { Text("أضف") }
        SaveNoteLine(fail, "tadabburLog_save_note")
        Text(
            ar(rows.size) + " تدبّر · النهاردة " + ar(rows.count { it.day == today }),
            Modifier.testTag("tadabburLog_out"),
        )
        if (rows.isEmpty()) Text("مفيش تدبّرات بعد.", Modifier.testTag("tadabburLog_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("tadabburLog_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + (if (r.text.isBlank()) "" else " — " + r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}
