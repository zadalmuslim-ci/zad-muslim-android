/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.zadmuslim.app2.ui.Pad
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * القوالب الأربعة لشاشات بيانات المستخدم.
 *
 * كل قالب بيقرا من [UserData] وبيعرض. **مفيش حالة «تعذّر التحميل»**: المخزن لو مش قارئ الشاشة
 * بتقولها بالاسم، والقائمة الفاضية بتقول «مفيش عناصر بعد» وبتفضل شغالة. ده الفرق بين
 * «مفيش محتوى لسه» و«الشاشة مكسورة».
 */
@Composable
fun UserDataScreen(spec: UDSpec) {
    // 2026-12-13: `b20Meds` مكرر بالحرف لـ`meds` (نفس العنوان ونفس الحقول). بيفضل مسجّل باسمه،
    // وبيفتح شاشة `meds` نفسها — alias في السجل، وصفر حذف لأي ملف أو محتوى.
    if (spec.id == "b20Meds") {
        val target = UserDataSpecs.BY_ID["meds"] ?: spec
        UserDataScreen(target)
        return
    }
    when (spec.kind) {
        UDKind.RECORDS -> RecordsScreen(spec)
        UDKind.CALC -> CalcScreen(spec)
        UDKind.TOGGLES -> TogglesScreen(spec)
        UDKind.CARD -> CardScreen(spec)
    }
}

/** سجل: قائمة صفوف + إضافة. أول تشغيل = قائمة فاضية بجملة، مش شاشة فاضية. */
@Composable
private fun RecordsScreen(spec: UDSpec) {
    var text by remember(spec.id) { mutableStateOf("") }
    // 2026-12-13: القايمة بتتعاد قراءتها من المخزن بعد كل كتابة (tick) — اللي بيتعرض هو اللي **اتحفظ**،
    // مش اللي اتكتب في الذاكرة. قبل كده كانت الشاشة بتعرض الصف الجديد والعنصر مش على القرص.
    var tick by remember(spec.id) { mutableIntStateOf(0) }
    val rows = remember(spec.id, text, tick) { UserData.rows(spec.id) }
    // 2026-12-13: تذكير الدواء — السطر اللي فيه وقت بيبقى منبّه حقيقي، والسطر ده بيقول للمستخدم
    // إيه اللي اتسلّح فعلًا (أو ليه ما اتسلّحش). قبل كده الإضافة كانت بتخزّن نص وبس.
    val context = androidx.compose.ui.platform.LocalContext.current
    var note by remember(spec.id) { mutableStateOf<String?>(null) }
    // الصف اللي حفظه فشل: بيفضل معروض معاه زرار «أعد المحاولة»، ونصه بيفضل في الخانة.
    var pending by remember(spec.id) { mutableStateOf<UDRow?>(null) }
    val isMeds = spec.id == "meds" || spec.id == "b20Meds"
    // `true` = البايتات على القرص. `false` = مفيش حفظ، ومفيش «اتحفظ» على الشاشة، ومفيش تفريغ للخانة.
    fun save(row: UDRow): Boolean {
        if (UserData.add(spec.id, row)) {
            pending = null; tick++
            note = if (isMeds) Reminders.syncMeds(context) else null
            return true
        }
        pending = row
        note = SaveNote.FAILED
        return false
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("ud_root_${spec.id}")) {
        Text(spec.title, style = MaterialTheme.typography.titleLarge)
        // 2026-12-20 (قرار الوكيل): دفتر المناسبات بيفتح على المناسبات الهجرية المحسوبة من الجدول المشحون،
        // وبرنامجك اليومي بيفتح على بنود من الأذكار المشحونة — الاتنين من المشحون، مش من إدخال المستخدم.
        if (spec.id == "dates") {
            val tbl = remember { Data.hijOrNull() }
            val occ = remember(tbl) { if (tbl == null) emptyList() else HijriOccasions.next(tbl, LocalDate.now(), 5) }
            if (occ.isNotEmpty()) {
                Text("محسوبة من التقويم الهجري المشحون:", Modifier.testTag("ud_dates_hijri"))
                occ.forEach { (n, d) ->
                    Text(
                        "• " + n + " — " + d.toString() + " · باقي " +
                            ar(ChronoUnit.DAYS.between(LocalDate.now(), d).toString()) + " يوم",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = Pad.s3),
                    )
                }
            }
        }
        if (spec.id == "program") {
            val chapters = remember {
                runCatching {
                    val js = DataStore.txtG("adhkar_hisn61.json") ?: ""
                    if (js.isBlank()) emptyList() else
                        AdhkarData.chapters(AdhkarData.parse(js)).map { it.first to it.second.size }
                }.getOrDefault(emptyList())
            }
            if (chapters.isNotEmpty()) {
                Text("بنود جاهزة من الأذكار المشحونة — دوس يتضاف للبرنامج:", Modifier.testTag("ud_program_ready"))
                chapters.forEach { (name, n) ->
                    Text(
                        "• " + name + " — " + ar(n.toString()) + " ذكر",
                        Modifier.fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clickable {
                                if (UserData.add(spec.id, UDRow(name, n.toString(), todayEpoch()))) { tick++; note = null }
                                else note = SaveNote.FAILED
                            }
                            .padding(vertical = Pad.s6),
                    )
                }
                Text(AdhkarData.LICENSE_NOTE, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("ud_program_license"))
            }
        }
        // 2026-12-13: سطر الملخّص — قراءة حقيقية من السجل لنفس المعرّف (عدّاد + آخر سطر)،
        // فتقرا الشاشة اللي بتخزّن. `null` = الشاشة مش على القايمة، صفر تغيير في سلوكها.
        UdSummary.of(spec.id)?.let { s ->
            Text(s, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ud_summary_${Digits.num(spec.id)}"))
        }
        OutlinedTextField(
            value = text, onValueChange = { text = it },
            label = { Text("أضف عنصرًا") },
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("ud_input_${spec.id}"),
        )
        // 2026-12-13 (توصيل): القيد بياخد تاريخه وقت الإضافة. قبل كده كان `0L` دايمًا، فأي قراءة
        // «النهاردة» أو «سلسلة أيام» كانت مستحيلة — البيانات كانت بتتخزن بلا زمن.
        // 2026-12-13 (عيب واجهة مقيس): دوسة على «أضف» والخانة فاضية كانت بتصمت — مفيش رسالة
        // ومفيش سبب مفهوم. الزر بقى معطّل والخانة فاضية، وفيه سطر بيقول المطلوب.
        val canAdd = text.isNotBlank()
        ZadTextButton({
            if (save(UDRow(text, "", UserDataDigest.todayEpochDay()))) text = ""
        }, Modifier.testTag("ud_add_${Digits.num(spec.id)}"), enabled = canAdd) { Text("أضف") }
        if (!canAdd) {
            Text(
                "اكتب حاجة الأول — «أضف» بيتفتح لما تكتب.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("ud_hint_${spec.id}"),
            )
        }
        val p = pending
        if (p != null) {
            ZadTextButton({ if (save(p)) text = "" }, Modifier.testTag("ud_retry_${Digits.num(spec.id)}")) { Text(SaveNote.RETRY) }
        }
        val mn = note
        if (mn != null) Text(mn, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ud_note_${Digits.num(spec.id)}"))
        if (rows.isEmpty()) {
            Text("مفيش عناصر بعد — أضف أول واحد.", Modifier.testTag("ud_empty_${Digits.num(spec.id)}"))
        } else {
            LazyColumn(Modifier.fillMaxWidth().testTag("ud_list_${spec.id}")) {
                items(rows) { r ->
                    Column(Modifier.fillMaxWidth().padding(vertical = Pad.s6)) {
                        Text(r.title, style = MaterialTheme.typography.bodyLarge)
                        if (r.text.isNotBlank()) Text(r.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/**
 * حاسبة: مدخلات محفوظة + ناتج.
 * المعادلة لازم تكون معلنة في [UDSpec.rule]. لو مش معلنة، الشاشة بتاخد المدخلات وبتقول إن المعادلة
 * محتاجة مصدر شرعي — مش بتحسب رقم من عندها.
 */
@Composable
private fun CalcScreen(spec: UDSpec) {
    // 2026-12-13: `needs_source` بيتقفل **قبل** أي مدخلات — الشاشة بتفضل موجودة وبسطر واحد،
    // ومفيش حاسبة ولا أرقام. القرار: مفيش شاشة بتوعد بحاجة مش موجودة، ومفيش شاشة بتختفي.
    // 2026-12-20: شاشتا المواريث بقى لهم محرك معتمد — الشاشة بتجمع الورثة والمحرك يحسب.
    if (spec.id in MawarithUi.IDS) {
        if (spec.id == "b8MirathTree") MawarithUi.TreeScreen(spec.id) else MawarithUi.CalculatorScreen(spec.id)
        return
    }
    UdNeedsSource.message(spec.id)?.let { msg ->
        Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("ud_root_${spec.id}")) {
            Text(spec.title, style = MaterialTheme.typography.titleLarge)
            Text(msg, Modifier.testTag("ud_needs_source_${Digits.num(spec.id)}"))
        }
        return
    }
    val inputs = remember(spec.id) { mutableStateOf(UserData.inputs(spec.id)) }
    // 2026-12-13: المدخل بيتكتب على القرص مع كل حرف؛ لو الكتابة فشلت الشاشة بتقولها في سطر
    // والمحسوب بيرجع للقيمة المحفوظة فعلًا (القراءة بعد الكتابة) — مش قيمة في الذاكرة بس.
    var note by remember(spec.id) { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("ud_root_${spec.id}")) {
        Text(spec.title, style = MaterialTheme.typography.titleLarge)
        spec.fields.forEach { f ->
            var v by remember(spec.id, f) { mutableStateOf(inputs.value[f]?.toString() ?: "") }
            OutlinedTextField(
                value = v, onValueChange = { s ->
                    v = s.filter { it.isDigit() }
                    note = SaveNote.prefs(UserData.setInput(spec.id, f, v.toLongOrNull() ?: 0L))
                    inputs.value = UserData.inputs(spec.id)
                },
                label = { Text(f) },
                modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("ud_in_${spec.id}_$f"),
            )
        }
        SaveNoteLine(note, "ud_note_${spec.id}")
        if (spec.rule.isBlank()) {
            Text("المعادلة محتاجة مصدر شرعي معلن قبل ما الشاشة تحسب.", Modifier.testTag("ud_rule_${Digits.num(spec.id)}"))
        } else {
            Text("القاعدة: ${spec.rule}", Modifier.testTag("ud_rule_${Digits.num(spec.id)}"))
        }
    }
}

/** إعدادات: مفاتيح تشغيل/إيقاف. القيمة الافتراضية false ومكتوبة على المفتاح. */
@Composable
private fun TogglesScreen(spec: UDSpec) {
    val flags = remember(spec.id) { mutableStateOf(UserData.flags(spec.id)) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var note by remember(spec.id) { mutableStateOf<String?>(null) }
    // 2026-12-13: وضع كبار السن — الشاشة بتنطق اسمها لما تتفتح والمفتاح مفتوح (القراءة من المخزن).
    LaunchedEffect(spec.id, flags.value["تشغيل"]) {
        if (spec.id == "b12Elder") ElderVoice.speakIfEnabled(context, spec.title)
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("ud_root_${spec.id}")) {
        Text(spec.title, style = MaterialTheme.typography.titleLarge)
        // 2026-12-13: حالة العلامة المخزّنة بتتقرا وتتعرض (قراءة حقيقية، بلا أي صلاحية نظام).
        UdSummary.of(spec.id)?.let { s ->
            Text(s, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ud_summary_${Digits.num(spec.id)}"))
        }
        val keys = if (spec.fields.isEmpty()) listOf("تشغيل") else spec.fields
        keys.forEach { k ->
            val on = flags.value[k] == true
            ZadTextButton({
                val next = !on
                // 2026-12-13: المفتاح بيتغيّر في الذاكرة والقرص مع بعض. لو القرص رفض، الشاشة بترجع
                // للقيمة المحفوظة (القراءة اللي تحت) وبتقول للمستخدم — مفيش «✓» على إعداد مش محفوظ.
                var saved = UserData.setFlag(spec.id, k, next)
                // 2026-12-13: المفاتيح اللي بتحتاج وصول نظام بتطلب الإذن لحظة الفتح، ولو رفض
                // المفتاح بيرجع مقفول والنص بيقول السبب — الوعد ما يفضلش معلّق.
                val msg = SystemFlags.apply(spec.id, next, context)
                if (msg != null) { saved = UserData.setFlag(spec.id, k, false); note = msg } else note = SaveNote.prefs(saved)
                flags.value = UserData.flags(spec.id)
            }, Modifier.testTag("ud_flag_${Digits.num(spec.id)}_$k")) { Text((if (on) "✓ " else "✗ ") + k) }
        }
        // 2026-12-20 (عيب مقيس: «الكتم التلقائي وقت الصلاة» بتفتح فاضية): مفتاح واحد على شاشة بيضا
        // مش بيقول للمستخدم لا وصول النظام موجود ولا إيه اللي المفتاح بيعمله. الحالتين بقوا معروضين.
        if (spec.id == "b10dnd") {
            val access = remember(spec.id, flags.value["تشغيل"]) { SystemFlags.dndAccess(context) }
            Text(
                if (access) "الوصول لعدم الإزعاج: ممنوح — المفتاح بيشتغل من غير خطوة زيادة"
                else "الوصول لعدم الإزعاج: مش ممنوح — المفتاح بيرجع مقفول لحد ما تسمح",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("ud_dnd_access"),
            )
            if (!access) {
                ZadTextButton({ SystemFlags.openDndSettings(context) }, Modifier.testTag("ud_dnd_open")) {
                    Text("افتح إعدادات عدم الإزعاج")
                }
            }
            Text(
                "الميزة: كتم الإشعارات وقت الصلاة. المفتاح بيتحفظ في الجهاز، والوصول بيتطلب وقت التشغيل.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("ud_dnd_what"),
            )
        }
        // كبار السن: زرار يسمعهم الشاشة الحالية بصوت عالي — نفس مسار [ElderVoice] اللي المفتاح بيقيسه.
        if (spec.id == "b12Elder") {
            ZadTextButton({
                val st = if (ElderVoice.enabled(context)) "النطق مفتوح" else "النطق مقفول — افتح المفتاح الأول"
                ElderVoice.speak(context, spec.title + " — " + st)
            }, Modifier.testTag("ud_speak_${Digits.num(spec.id)}")) { Text("اسمع") }
        }
        val n = note
        if (n != null) Text(n, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ud_note_${Digits.num(spec.id)}"))
    }
}

/** بطاقة: نص واحد من مصدر موجود + مشاركة. مصدرها بيانات التطبيق، مش حالة المستخدم. */
@Composable
private fun CardScreen(spec: UDSpec) {
    val body = remember(spec.id) {
        Guard.safe("ud-card:${spec.id}", "") { UserData.raw(spec.id) }
    }
    // 2026-12-20 (توصيل — شاشة كانت بتفتح فاضية): `b2QuoteCard` و`b8Quote` بطاقتان مفيش أي كاتب
    // بيكتب فيهما، فكانتا بتفضل «مفيش بطاقة جاهزة بعد» للأبد. المصدر المشحون موجود: «حكمة اليوم»
    // (`Data.ws` + `Wisdom.idx` + `WisdomText.of`، نفس مسار شاشة `wisdom` في Screens.kt:191).
    // البطاقة بقت بتعرض اقتباس اليوم ومصدره، وبيتغيّر مع التاريخ (طلب محمد ٢٠٢٦-١٢-١٣: «يتغير مع التاريخ»).
    // النص ما اتغيّرش حرف واحد — بيتعرض زي ما هو من بيانات التطبيق.
    val daily = remember(spec.id) { if (body.isBlank()) dailyCard() else null }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("ud_root_${spec.id}")) {
        Text(spec.title, style = MaterialTheme.typography.titleLarge)
        val q = daily
        if (body.isNotBlank()) {
            Text(body, Modifier.testTag("ud_card_${Digits.num(spec.id)}"))
        } else if (q != null) {
            Text(q.text, Modifier.testTag("ud_card_${Digits.num(spec.id)}"))
            Text(q.src, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ud_card_src_${Digits.num(spec.id)}"))
        } else {
            Text("مفيش بطاقة جاهزة بعد.", Modifier.testTag("ud_card_${Digits.num(spec.id)}"))
        }
    }
}

/**
 * اقتباس اليوم من المصدر المشحون — **نفس** مدخل «حكمة اليوم» بالحرف (Screens.kt:191):
 * `Wisdom.idx(Data.ws.size, اليوم, 0)` ← `WisdomText.of(...)`. `null` = المصدر مش محمّل،
 * وساعتها الشاشة بتقول «مفيش بطاقة جاهزة بعد» — مفيش نص مكتوب بالإيد ومفيش اقتباس مخترع.
 */
internal fun dailyCard(): WisdomText.Out? {
    val ws = Data.ws
    if (ws.isEmpty()) return null
    val day = java.time.LocalDate.now().toEpochDay()
    val i = zadcore.Wisdom.idx(ws.size, day, 0)
    return WisdomText.of(ws[i])
}
