/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad

/**
 * القوالب الأربعة لشاشات بيانات المستخدم.
 *
 * كل قالب بيقرا من [UserData] وبيعرض. **مفيش حالة «تعذّر التحميل»**: المخزن لو مش قارئ الشاشة
 * بتقولها بالاسم، والقائمة الفاضية بتقول «مفيش عناصر بعد» وبتفضل شغالة. ده الفرق بين
 * «مفيش محتوى لسه» و«الشاشة مكسورة».
 */
@Composable
fun UserDataScreen(spec: UDSpec) {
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
    val rows = remember(spec.id, text) { UserData.rows(spec.id) }
    // 2026-12-13: تذكير الدواء — السطر اللي فيه وقت بيبقى منبّه حقيقي، والسطر ده بيقول للمستخدم
    // إيه اللي اتسلّح فعلًا (أو ليه ما اتسلّحش). قبل كده الإضافة كانت بتخزّن نص وبس.
    val context = androidx.compose.ui.platform.LocalContext.current
    var note by remember(spec.id) { mutableStateOf<String?>(null) }
    val isMeds = spec.id == "meds" || spec.id == "b20Meds"
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("ud_root_${spec.id}")) {
        Text(spec.title, style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = text, onValueChange = { text = it },
            label = { Text("أضف عنصرًا") },
            modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("ud_input_${spec.id}"),
        )
        // 2026-12-13 (توصيل): القيد بياخد تاريخه وقت الإضافة. قبل كده كان `0L` دايمًا، فأي قراءة
        // «النهاردة» أو «سلسلة أيام» كانت مستحيلة — البيانات كانت بتتخزن بلا زمن.
        ZadTextButton({
            if (text.isNotBlank()) {
                UserData.add(spec.id, UDRow(text, "", UserDataDigest.todayEpochDay()))
                text = ""
                if (isMeds) note = Reminders.syncMeds(context)
            }
        }, Modifier.testTag("ud_add_${spec.id}")) { Text("أضف") }
        val mn = note
        if (mn != null) Text(mn, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ud_note_${spec.id}"))
        if (rows.isEmpty()) {
            Text("مفيش عناصر بعد — أضف أول واحد.", Modifier.testTag("ud_empty_${spec.id}"))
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
 * حاسبة: مدخلات محفوظة + ناتج **محسوب** بمصادره.
 *
 * قبل 2026-12-13 كان القالب بياخد مدخلًا واحدًا اسمه «المدخل» ويعرض «المعادلة محتاجة مصدر شرعي» —
 * صفر حساب في السبع. القالب دلوقتي:
 *  - الحقول من [UDSpec.fields] (أي عدد: حاسبة الفرائض هتاخد حقلًا لكل وارث)، والحالة محلية مع حفظ في [UserData].
 *  - الحساب في [Calc] — دوال خالصة بلا أندرويد، فتتست على JVM مباشرة.
 *  - **كل سطر نتيجة بيتعرض تحته مصدره** (كتاب + باب/رقم، أو فتوى + رقمها، أو مادة قانون، أو بحث منشور).
 *  - `null` من [Calc] = معادلة لسه مش معلنة → الشاشة تقول كده. و`gate` = الحالة مقفولة بقصد
 *    (خلاف أو باب محتاج عالم) → الشاشة تقول السبب. الاتنين **امتناع مقصود**، مش عطل.
 */
@Composable
private fun CalcScreen(spec: UDSpec) {
    val saved = remember(spec.id) { UserData.inputs(spec.id) }
    val vals = remember(spec.id) {
        val m = androidx.compose.runtime.mutableStateMapOf<String, String>()
        spec.fields.forEach { f -> m[f] = saved[f]?.toString() ?: "" }
        m
    }
    val out = Calc.compute(spec.id, spec.fields.associateWith { vals[it]?.toLongOrNull() ?: 0L })
    Column(
        Modifier.fillMaxSize().padding(Pad.s12)
            .verticalScroll(rememberScrollState())
            .testTag("ud_root_${spec.id}")
    ) {
        Text(spec.title, style = MaterialTheme.typography.titleLarge)
        spec.fields.forEach { f ->
            OutlinedTextField(
                value = vals[f] ?: "",
                onValueChange = { s ->
                    val v = s.filter { it.isDigit() }
                    vals[f] = v
                    UserData.setInput(spec.id, f, v.toLongOrNull() ?: 0L)
                },
                label = { Text(f) },
                modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("ud_in_${spec.id}_$f"),
            )
        }
        if (spec.rule.isNotBlank()) {
            Text("القاعدة: ${spec.rule}", style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("ud_formula_${spec.id}"))
        }
        val o = out
        if (o == null) {
            Text("المعادلة محتاجة مصدر شرعي معلن قبل ما الشاشة تحسب.", Modifier.testTag("ud_rule_${spec.id}"))
        } else if (o.gate.isNotBlank()) {
            Text(o.gate, Modifier.testTag("ud_gate_${spec.id}"))
        } else {
            o.lines.forEach { line ->
                Text(line.label + ": " + line.value, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.testTag("ud_out_${spec.id}_${line.tag}"))
                line.src.forEach { s ->
                    Text("المصدر: " + s.ref + (if (s.note.isNotBlank()) " — " + s.note else ""),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("ud_src_${spec.id}_${line.tag}"))
                }
            }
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
        val keys = if (spec.fields.isEmpty()) listOf("تشغيل") else spec.fields
        keys.forEach { k ->
            val on = flags.value[k] == true
            ZadTextButton({
                val next = !on
                UserData.setFlag(spec.id, k, next)
                // 2026-12-13: المفاتيح اللي بتحتاج وصول نظام بتطلب الإذن لحظة الفتح، ولو رفض
                // المفتاح بيرجع مقفول والنص بيقول السبب — الوعد ما يفضلش معلّق.
                val msg = SystemFlags.apply(spec.id, next, context)
                if (msg != null) { UserData.setFlag(spec.id, k, false); note = msg } else note = null
                flags.value = UserData.flags(spec.id)
            }, Modifier.testTag("ud_flag_${spec.id}_$k")) { Text((if (on) "✓ " else "✗ ") + k) }
        }
        // كبار السن: زرار يسمعهم الشاشة الحالية بصوت عالي — نفس مسار [ElderVoice] اللي المفتاح بيقيسه.
        if (spec.id == "b12Elder") {
            ZadTextButton({
                val st = if (ElderVoice.enabled(context)) "النطق مفتوح" else "النطق مقفول — افتح المفتاح الأول"
                ElderVoice.speak(context, spec.title + " — " + st)
            }, Modifier.testTag("ud_speak_${spec.id}")) { Text("اسمع") }
        }
        val n = note
        if (n != null) Text(n, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ud_note_${spec.id}"))
    }
}

/** بطاقة: نص واحد من مصدر موجود + مشاركة. مصدرها بيانات التطبيق، مش حالة المستخدم. */
@Composable
private fun CardScreen(spec: UDSpec) {
    val body = remember(spec.id) {
        Guard.safe("ud-card:${spec.id}", "") { UserData.raw(spec.id) }
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("ud_root_${spec.id}")) {
        Text(spec.title, style = MaterialTheme.typography.titleLarge)
        Text(if (body.isBlank()) "مفيش بطاقة جاهزة بعد." else body, Modifier.testTag("ud_card_${spec.id}"))
    }
}
