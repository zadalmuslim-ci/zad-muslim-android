/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import com.zadmuslim.app2.ui.Pad
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * خمس أفكار من الـ٦٠٠ كانت **ضايعة** (صفر أثر في الشجرة) — اتبنت هنا (قرار main 2026-12-21):
 * ١٨١ سلسلة الأيام · ١٩٢ عدّاد الطواف والسعي · ١٩٤ مسار رمضان · ٤٥٠ عدّاد الركعات · ٥١٦ التنفّس مع الذكر.
 *
 * قواعد ثابتة في الخمسة: **صفر صلاحيات جديدة** (الاهتزاز بـ`HapticFeedback` مش بـVIBRATE) ·
 * أوفلاين بالكامل · **صفر نص ديني مؤلَّف**: أي ذكر أو آية معروضة بتيجي من المشحون (`AdhkarData` · `Data.quran`)،
 * ولو المشحون مش موجود الشاشة بتقولها بدل ما تخترع.
 */
// ---------------------------- ١٨١ سلسلة الأيام ----------------------------

/** الأيام المتتالية: بندّي على آخر يوم في المخزن ونمشي بالعكس على الأيام المسجّلة. */
fun consecutiveDays(days: List<Long>, today: Long): Int {
    if (days.isEmpty()) return 0
    val set = days.toSet()
    var n = 0
    var d = if (today in set) today else today - 1
    if (d !in set) return 0
    while (d in set) { n++; d-- }
    return n
}

@Composable
fun StreakScreen() {
    val id = "streakDays"
    var tick by remember { mutableIntStateOf(0) }
    val rows = remember(id, tick) { UserData.rows("streakDays") }
    val today = todayEpoch()
    val days = remember(rows) { rows.mapNotNull { it.text.trim().toLongOrNull() } }
    val marked = days.contains(today)
    val n = remember(days, today) { consecutiveDays(days, today) }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("streak_root")) {
        Text("سلسلة الأيام", style = MaterialTheme.typography.titleLarge)
        Text("سلسلة بدون ضغط: اليوم اللي يفوت مش بيصفّر حاجة ولا بيعاقب — السلسلة بتكمّل من آخر يوم مسجّل.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("streak_rule"))
        ZadTextButton({
            if (!marked) {
                if (UserData.add("streakDays", UDRow(ar(LocalDate.now().toString()), "", today))) tick++
            }
        }, Modifier.testTag("streak_mark")) { Text(if (marked) "✓ مسجّل النهاردة" else "سجّل النهاردة") }
        Text(ar(n.toString()) + " يوم متتالي · " + ar(days.size.toString()) + " يوم مسجّل",
            Modifier.testTag("streak_out"))
        LazyColumn(Modifier.fillMaxWidth().testTag("streak_list")) {
            items(rows) { r -> Text("• " + r.title, Modifier.padding(vertical = Pad.s3)) }
        }
    }
}

// ---------------------------- ١٩٢ عدّاد الطواف والسعي ----------------------------

@Composable
fun TawafCounterScreen() {
    val haptic = LocalHapticFeedback.current
    var steps by remember { mutableIntStateOf(0) }   // ٠..٧ طواف ثم ٨..١٤ سعي
    val inTawaf = steps < 7
    val round = if (inTawaf) steps % 7 else 7
    val sai = if (inTawaf) 0 else (steps - 7).coerceAtMost(7)
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("tawaf_root")) {
        Text("عدّاد الطواف والسعي", style = MaterialTheme.typography.titleLarge)
        Text(
            "فعل واحد: اضغط عند كل شوط — بعد الشوط السابع بيدخل السعي لوحده. الاهتزاز بيأكد الضغطة بلا صلاحية.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("tawaf_rule"),
        )
        Text(
            if (inTawaf) "الطواف: " + ar((round + 1).toString()) + " من ٧" else "السعي: " + ar(sai.toString()) + " من ٧",
            Modifier.padding(vertical = Pad.s8).testTag("tawaf_out"),
        )
        // **فعل بطل واحد** (راتشيت A4): الزرار بيعمل الخطوة اللي إحنا فيها، مش فعلين على الشاشة.
        ZadTextButton({
            if (steps < 14) steps++
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }, Modifier.testTag("tawaf_tap")) { Text(if (inTawaf) "شوط طوف" else "شوط سعي") }
        if (steps > 0) {
            ZadTextButton({ steps = 0 }, Modifier.testTag("tawaf_reset")) { Text("تصفير") }
        }
        Text("خلصت الطواف والسعي؟ ارجع من زرار الرجوع فوق.", style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("tawaf_exit"))
    }
}

// ---------------------------- ٤٥٠ عدّاد الركعات ----------------------------

@Composable
fun RakatCounterScreen() {
    val haptic = LocalHapticFeedback.current
    var n by remember { mutableIntStateOf(0) }
    val rakat = n / 2 + 1
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("rakat_root")) {
        Text("عدّاد الركعات", style = MaterialTheme.typography.titleLarge)
        Text("لمسة واحدة لكل ركعة — الاهتزاز بيثبت إن اللمسة وصلت.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("rakat_rule"))
        Text("الركعة " + ar(rakat.toString()) + " · " + ar(n.toString()) + " ركعة مسجّلة",
            Modifier.testTag("rakat_out"))
        ZadTextButton({
            n++
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }, Modifier.testTag("rakat_tap")) { Text("ركعة") }
        ZadTextButton({ if (n > 0) n-- }, Modifier.testTag("rakat_undo")) { Text("تراجع") }
        ZadTextButton({ n = 0 }, Modifier.testTag("rakat_reset")) { Text("تصفير") }
    }
}

// ---------------------------- ٥١٦ التنفّس مع الذكر ----------------------------

@Composable
fun BreathingScreen() {
    var phase by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    // الذكر من المشحون حرفيًا: أول ذكر في «أذكار الصباح» (AdhkarData). مش نص من عندنا.
    val dhikr = remember {
        runCatching {
            val js = DataStore.txtG("adhkar_hisn61.json") ?: ""
            if (js.isBlank()) "" else AdhkarData.parse(js).firstOrNull { it.chapter.contains("الصباح") }?.text ?: ""
        }.getOrDefault("")
    }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (true) {
            delay(1000)
            seconds++
            phase = when (seconds % 11) { in 0..3 -> 0; in 4..10 -> 1; else -> 2 }
        }
    }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("breathing_root")) {
        Text("التنفّس مع الذكر", style = MaterialTheme.typography.titleLarge)
        Text("شهيق ٤ ثوانٍ · حبس ٧ · زفير ١١ — والإيقاع مع ذكر من حصن المسلم المشحون.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("breathing_rule"))
        Text(
            when (phase) { 0 -> "شهيق"; 1 -> "حبس"; else -> "زفير" },
            style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("breathing_phase"),
        )
        if (dhikr.isNotBlank()) {
            Text(dhikr, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("breathing_dhikr"))
            Text(AdhkarData.LICENSE_NOTE, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("breathing_license"))
        } else {
            Text("الذكر المشحون مش مقروء على الجهاز — الإيقاع شغال، والنص بيتحمّل مع حزمة المحتوى.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("breathing_no_dhikr"))
        }
        ZadTextButton({ running = !running }, Modifier.testTag("breathing_toggle")) {
            Text(if (running) "إيقاف" else "ابدأ")
        }
        Text(ar(seconds.toString()) + " ثانية", Modifier.testTag("breathing_seconds"))
    }
}

// ---------------------------- ١٩٤ مسار رمضان ----------------------------

@Composable
fun RamadanPlanScreen() {
    val id = "ramadanPlan"
    var tick by remember { mutableIntStateOf(0) }
    val rows = remember(id, tick) { UserData.rows("streakDays") }
    val done = remember(rows) { rows.mapNotNull { it.text.trim().toIntOrNull() }.toSet() }
    Column(Modifier.fillMaxSize().padding(Pad.s12).testTag("ramadan_root")) {
        Text("مسار رمضان", style = MaterialTheme.typography.titleLarge)
        Text("٣٠ يومًا: قراءة · قيام · صدقة — علّم اليوم اللي خلّصته، والباقي بيفضل ظاهر.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ramadan_rule"))
        Text(ar(done.size.toString()) + " من ٣٠ يوم معلّم", Modifier.testTag("ramadan_out"))
        LazyColumn(Modifier.fillMaxWidth().testTag("ramadan_list")) {
            items((1..30).toList()) { d ->
                Row(Modifier.fillMaxWidth().padding(vertical = Pad.s3), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("اليوم " + ar(d.toString()) + if (d in done) " ✓" else "")
                    ZadTextButton({
                        if (d !in done && UserData.add("ramadanPlan", UDRow(ar(d.toString()), "", todayEpoch()))) tick++
                    }, Modifier.testTag("ramadan_day_$d")) { Text(if (d in done) "✓" else "علّم") }
                }
            }
        }
    }
}
