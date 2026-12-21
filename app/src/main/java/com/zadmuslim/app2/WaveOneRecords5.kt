/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.zadmuslim.app2.ui.Pad

/**
 * الموجة الأولى (دفعة ٦ — آخر دفعة): أربعة قوالب من `docs/WAVE1_32.tsv`.
 *
 * نفس الشكل: مدخل بيسجّل اللي الميزة محتاجاه، ومخرج **محسوب من اللي اتخزن**، وتست بيقيس الرقم.
 * `meds` بيحافظ على مسار المنبّه الحقيقي ([Reminders.syncMeds]) اللي كان شغال في الشاشة العامة.
 */
object WaveOneRecords5 {
    val IDS: Set<String> = setOf("fontarch", "imgindex144", "b3Shared", "meds")

    @Composable
    fun render(id: String): Boolean {
        when (id) {
            "fontarch" -> { FontArchiveScreen(); return true }
            "imgindex144" -> { ImageIndexScreen(); return true }
            "b3Shared" -> { SharedDeviceScreen(); return true }
            "meds" -> { MedsScreen(); return true }
        }
        return false
    }
}

/** «أرشيف الخطوط»: خط + حجمه، والمخرج العدّاد وآخر خط. */
@Composable
private fun FontArchiveScreen() {
    val id = "fontarch"
    var font by remember(id) { mutableStateOf("") }
    var size by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val ctx = LocalContext.current
    // 2026-12-20 (قرار الوكيل): الأرشيف المشحون يتقرأ من الـassets — المستخدم مش بيكتب اسم الخط وحجمه.
    val shipped = remember { ShippedArchive.fonts(ctx) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("fontarch_root")) {
        Text("أرشيف الخطوط", style = MaterialTheme.typography.titleLarge)
        if (shipped.isNotEmpty()) {
            Text(
                "مشحون مع التطبيق: " + ar(shipped.size) + " خط · " + ar(shipped.sumOf { it.second }.toString()) + " كيلوبايت — " +
                    shipped.joinToString(" · ") { it.first + " " + ar(it.second.toString()) + "ك.ب" },
                Modifier.testTag("fontarch_shipped"),
            )
        }
        WaveField(font, { font = it; fail = null }, "اسم الخط", "fontarch_input")
        WaveField(size, { size = it; fail = null }, "الحجم (كيلوبايت)", "fontarch_size", digits = true)
        ZadTextButton({
            when {
                font.isBlank() -> fail = "اكتب اسم الخط"
                size.isBlank() -> fail = "اكتب الحجم"
                UserData.add(id, UDRow(font.trim(), size.trim(), todayEpoch())) -> { font = ""; size = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("fontarch_add")) { Text("أضف") }
        SaveNoteLine(fail, "fontarch_save_note")
        Text(
            ar(rows.size) + " خط · " + ar(RecordsCalc.sum(rows).toString()) + " كيلوبايت · آخرها " +
                (rows.lastOrNull()?.title ?: "—"),
            Modifier.testTag("fontarch_out"),
        )
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("fontarch_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + " — " + ar(r.text) + " ك.ب", Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «فهرس الصور الداخلية»: صورة + وصفها، والمخرج العدّاد وآخر صورة. */
@Composable
private fun ImageIndexScreen() {
    val id = "imgindex144"
    var img by remember(id) { mutableStateOf("") }
    var caption by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val ctx = LocalContext.current
    // 2026-12-20 (قرار الوكيل): الفهرس يتولّد من المشحون (drawable + مشاهد المصحف) بدل ما المستخدم يكتبه.
    val shipped = remember { ShippedArchive.images(ctx) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("imgindex144_root")) {
        Text("فهرس الصور الداخلية", style = MaterialTheme.typography.titleLarge)
        Text("مشحون مع التطبيق: " + ar(shipped.size) + " صورة", Modifier.testTag("imgindex144_shipped"))
        if (shipped.isNotEmpty()) LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 220.dp).testTag("imgindex144_shipped_list")
        ) { itemsIndexed(shipped) { _, n -> Text("• " + n, Modifier.padding(vertical = Pad.s4)) } }
        WaveField(img, { img = it; fail = null }, "اسم الصورة", "imgindex144_input")
        WaveField(caption, { caption = it; fail = null }, "وصفها", "imgindex144_caption")
        ZadTextButton({
            when {
                img.isBlank() -> fail = "اكتب اسم الصورة"
                UserData.add(id, UDRow(img.trim(), caption.trim(), todayEpoch())) -> { img = ""; caption = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("imgindex144_add")) { Text("أضف") }
        SaveNoteLine(fail, "imgindex144_save_note")
        Text(
            ar(rows.size) + " صورة · آخرها " + (rows.lastOrNull()?.title ?: "—"),
            Modifier.testTag("imgindex144_out"),
        )
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("imgindex144_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + (if (r.text.isBlank()) "" else " — " + r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/** «الجهاز المشترك»: جهاز + ملاحظة، والمخرج العدّاد وآخر جهاز. */
@Composable
private fun SharedDeviceScreen() {
    val id = "b3Shared"
    var device by remember(id) { mutableStateOf("") }
    var note by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("b3Shared_root")) {
        Text("الجهاز المشترك", style = MaterialTheme.typography.titleLarge)
        WaveField(device, { device = it; fail = null }, "الجهاز", "b3Shared_input")
        WaveField(note, { note = it; fail = null }, "ملاحظة", "b3Shared_note")
        ZadTextButton({
            when {
                device.isBlank() -> fail = "اكتب اسم الجهاز"
                UserData.add(id, UDRow(device.trim(), note.trim(), todayEpoch())) -> { device = ""; note = ""; tick++; fail = null }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("b3Shared_add")) { Text("أضف") }
        SaveNoteLine(fail, "b3Shared_save_note")
        Text(
            ar(rows.size) + " جهاز · آخرها " + (rows.lastOrNull()?.title ?: "—"),
            Modifier.testTag("b3Shared_out"),
        )
        if (rows.isNotEmpty()) LazyColumn(Modifier.fillMaxWidth().testTag("b3Shared_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title + (if (r.text.isBlank()) "" else " — " + r.text), Modifier.padding(vertical = Pad.s6)) }
        }
    }
}

/**
 * «تذكير الدواء»: اسم + وقت، والمخرج العدّاد وآخر دواء.
 * المنبّه الحقيقي هو نفسه اللي كان في الشاشة العامة: [Reminders.syncMeds] بيتنادى بعد كل حفظ،
 * ونصّه بيتعرض للمستخدم في سطر (نجح / محتاج إذن إشعارات / مفيش دواء).
 */
@Composable
private fun MedsScreen() {
    val id = "meds"
    var name by remember(id) { mutableStateOf("") }
    var time by remember(id) { mutableStateOf("") }
    var tick by remember(id) { mutableIntStateOf(0) }
    var fail by remember(id) { mutableStateOf<String?>(null) }
    var reminder by remember(id) { mutableStateOf<String?>(null) }
    val rows = remember(id, tick) { UserData.rows(id) }
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("meds_root")) {
        Text("تذكير الدواء", style = MaterialTheme.typography.titleLarge)
        WaveField(name, { name = it; fail = null }, "اسم الدواء", "meds_name")
        WaveField(time, { time = it; fail = null }, "الوقت (مثال: 8:00)", "meds_time")
        ZadTextButton({
            when {
                name.isBlank() -> fail = "اكتب اسم الدواء"
                time.isBlank() -> fail = "اكتب الوقت — المنبّه محتاجه"
                UserData.add(id, UDRow(name.trim() + " " + time.trim(), "", todayEpoch())) -> {
                    name = ""; time = ""; tick++; fail = null
                    reminder = Reminders.syncMeds(context)
                }
                else -> fail = SaveNote.FAILED
            }
        }, Modifier.testTag("meds_add")) { Text("أضف") }
        SaveNoteLine(fail, "meds_save_note")
        Text(
            ar(rows.size) + " دواء · آخرها " + (rows.lastOrNull()?.title ?: "—"),
            Modifier.testTag("meds_out"),
        )
        reminder?.let { Text(it, Modifier.testTag("meds_reminder")) }
        if (rows.isEmpty()) Text("مفيش أدوية مسجّلة بعد.", Modifier.testTag("meds_empty"))
        else LazyColumn(Modifier.fillMaxWidth().testTag("meds_list")) {
            itemsIndexed(rows) { _, r -> Text("• " + r.title, Modifier.padding(vertical = Pad.s6)) }
        }
    }
}
