/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.delay

/**
 * أدوات المواصفة اللي كانت ناقصة: الساعة · دفتر الميزانية · جدول المدرسة.
 *
 * قواعد البناء (قرار main 2026-12-21):
 *  · أوفلاين بالكامل: مفيش صلاحية جديدة، مفيش شبكة، مفيش خدمة دايمة.
 *  · الساعة بتحسب من **الطابع الزمني** مش من عدّاد شغّال، فالتطبيق لو راح للخلفية ورجع
 *    (أو العملية اتقتلت) الرقم يفضل صح — ده اللي بيخليها تشتغل بلا خدمة.
 *  · دفتر الميزانية وجدول المدرسة بيستخدموا مخزن المستخدم الموجود ([UserData]) — مفيش مخزن تاني.
 *  · المنطق كله في دوال نقية فوق، عشان التست يقيسه على JVM بلا جهاز.
 */

// ───────────────────────────── الساعة ─────────────────────────────

object Stopwatch {
    /** الزمن المنقضي = المتراكم + (دلوقتي − لحظة البدء) لو شغالة. بلا عدّاد داخلي. */
    fun elapsedMs(startedAtMs: Long, nowMs: Long, accumulatedMs: Long): Long {
        val running = if (startedAtMs > 0L) (nowMs - startedAtMs).coerceAtLeast(0L) else 0L
        return (accumulatedMs + running).coerceAtLeast(0L)
    }

    /** `mm:ss.mmm` — الساعات بتتزاد لو عدّت ٥٩:٥٩. */
    fun format(ms: Long): String {
        val t = ms.coerceAtLeast(0L)
        val h = t / 3_600_000L
        val m = (t % 3_600_000L) / 60_000L
        val s = (t % 60_000L) / 1000L
        val milli = t % 1000L
        val head = if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
        return head + "." + "%03d".format(milli)
    }
}

@Composable
fun StopwatchScreen() {
    var startedAt by rememberSaveable { mutableLongStateOf(0L) }
    var accumulated by rememberSaveable { mutableLongStateOf(0L) }
    var laps by remember { mutableStateOf(listOf<Long>()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val running = startedAt > 0L
    // عرض فقط: الرقم نفسه محسوب من الطابع الزمني، فالتكة مش هي اللي بتحفظ الوقت.
    LaunchedEffect(running) {
        while (running) {
            now = System.currentTimeMillis()
            delay(50L)
        }
    }
    val shown = Stopwatch.elapsedMs(startedAt, now, accumulated)
    Column(Modifier.fillMaxSize().padding(dpx(DesignTokens.SPACE[4].toFloat()))) {
        Text(ar(Stopwatch.format(shown)), Modifier.testTag("stopwatch_clock"))
        Row(horizontalArrangement = Arrangement.spacedBy(dpx(DesignTokens.SPACE[2].toFloat()))) {
            ZadFilledButton({ if (running) { accumulated = shown; startedAt = 0L } else { startedAt = System.currentTimeMillis() } },
                Modifier.testTag("stopwatch_toggle")) { Text(if (running) "إيقاف" else "بدء") }
            ZadTextButton({ if (running) laps = laps + shown },
                Modifier.testTag("stopwatch_lap")) { Text("لفة") }
            ZadTextButton({ startedAt = 0L; accumulated = 0L; laps = emptyList() },
                Modifier.testTag("stopwatch_reset")) { Text("تصفير") }
        }
        if (laps.isNotEmpty()) {
            LazyColumn(contentPadding = PaddingValues(top = dpx(DesignTokens.SPACE[3].toFloat()))) {
                items(laps.size) { i ->
                    ZadListRow(ZadIdentity.current, zadPalette(ZadIdentity.current),
                        "لفة " + ar((laps.size - i).toString()), ar(laps.getOrNull(laps.size - 1 - i)?.let { Stopwatch.format(it) } ?: ""),
                        tag = "stopwatch_lap_" + i, showDivider = i != laps.size - 1)
                }
            }
        }
    }
}

// ───────────────────────── دفتر الميزانية ─────────────────────────

/** حركة واحدة: داخل (`in`) أو خارج (`out`) بمبلغ بالقروش (جنيه×١٠٠) — الأرقام الصحيحة بس. */
data class MoneyMove(val label: String, val cents: Long, val income: Boolean, val day: Long)

object BudgetBook {
    const val KEY = "budgetBook"

    /** ترميز السطر في نص الصف: `in|1250|عنوان` أو `out|450|عنوان`. */
    fun encode(label: String, cents: Long, income: Boolean): String =
        (if (income) "in" else "out") + "|" + cents + "|" + label.replace('|', ' ')

    fun decode(row: UDRow): MoneyMove? {
        val p = row.text.split("|")
        if (p.size < 3) return null
        val cents = p[1].toLongOrNull() ?: return null
        if (cents < 0L) return null
        return MoneyMove(p.drop(2).joinToString("|"), cents, p[0] == "in", row.day)
    }

    fun moves(rows: List<UDRow>): List<MoneyMove> = rows.mapNotNull { decode(it) }

    /** (الداخل، الخارج) بالقروش — مجموع صحيح، مفيش كسور عايمة. */
    fun totals(moves: List<MoneyMove>): Pair<Long, Long> =
        moves.filter { it.income }.sumOf { it.cents } to moves.filter { !it.income }.sumOf { it.cents }

    fun balance(moves: List<MoneyMove>): Long = totals(moves).let { it.first - it.second }

    /** تحويل إدخال المستخدم لعملات: «45.75» ⇒ ٤٥٧٥ قرش. بيرجّع null لو النص مش رقم موجب. */
    fun parseCents(input: String): Long? {
        val s = input.trim().replace('٫', '.').replace(',', '.')
        if (s.isEmpty()) return null
        val parts = s.split('.')
        if (parts.size > 2) return null
        val whole = parts[0].ifEmpty { "0" }.toLongOrNull() ?: return null
        val frac = if (parts.size == 2) (parts[1] + "00").take(2).toLongOrNull() ?: return null else 0L
        if (whole < 0L || frac < 0L) return null
        return whole * 100L + frac
    }

    fun money(cents: Long): String {
        val sign = if (cents < 0L) "-" else ""
        val a = kotlin.math.abs(cents)
        return sign + (a / 100L) + "." + "%02d".format(a % 100L)
    }
}

@Composable
fun BudgetBookScreen() {
    var rows by remember { mutableStateOf(UserData.rows(BudgetBook.KEY)) }
    var label by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var income by rememberSaveable { mutableStateOf(false) }
    val labelFocus = remember { FocusRequester() }
    val moves = BudgetBook.moves(rows)
    val (inCents, outCents) = BudgetBook.totals(moves)
    Column(Modifier.fillMaxSize().padding(dpx(DesignTokens.SPACE[4].toFloat()))) {
        Text("الداخل: " + ar(BudgetBook.money(inCents)) + " · الخارج: " + ar(BudgetBook.money(outCents)) +
            " · الباقي: " + ar(BudgetBook.money(inCents - outCents)), Modifier.testTag("budget_totals"))
        OutlinedTextField(label, { label = it }, label = { Text("البيان") },
            modifier = Modifier.fillMaxWidth().focusRequester(labelFocus).testTag("budget_label"))
        OutlinedTextField(amount, { amount = it }, label = { Text("المبلغ") },
            modifier = Modifier.fillMaxWidth().testTag("budget_amount"))
        Row(horizontalArrangement = Arrangement.spacedBy(dpx(DesignTokens.SPACE[2].toFloat()))) {
            ZadTextButton({ income = false }, Modifier.testTag("budget_out")) { Text(if (income) "خارج" else "خارج ✓") }
            ZadTextButton({ income = true }, Modifier.testTag("budget_in")) { Text(if (income) "داخل ✓" else "داخل") }
            ZadFilledButton({
                val cents = BudgetBook.parseCents(amount)
                if (cents != null && label.isNotBlank()) {
                    UserData.add(BudgetBook.KEY, UDRow(label.trim(), BudgetBook.encode(label.trim(), cents, income), HifzStore.today().toLong()))
                    rows = UserData.rows(BudgetBook.KEY)
                    label = ""; amount = ""
                }
            }, Modifier.testTag("budget_add")) { Text("أضف") }
        }
        ZadListState(count = rows.size, emptyTitle = "مفيش حركات لسه",
            emptyBody = "اكتب البيان والمبلغ واضغط «أضف» — الحساب كله على الجهاز.",
            emptyActionLabel = "اكتب أول حركة",
            emptyAction = { labelFocus.requestFocus() }) {
            LazyColumn { items(rows.size) { i ->
                val m = BudgetBook.decode(rows[i])
                ZadListRow(ZadIdentity.current, zadPalette(ZadIdentity.current),
                    m?.label ?: rows[i].title,
                    if (m != null) (if (m.income) "+" else "−") + ar(BudgetBook.money(m.cents)) else "",
                    tag = "budget_row_" + i, showDivider = i != rows.size - 1)
            } }
        }
    }
}

// ──────────────────────── جدول المدرسة ────────────────────────

object SchoolTable {
    const val KEY = "schoolTable"

    /** أقصى عدد حصص في اليوم — مصدر واحد للرقم اللي الشاشة بتقوله للمستخدم. */
    const val MAX = 12

    val DAYS = listOf("السبت", "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة")

    fun encode(day: Int, period: Int, subject: String): String = day.toString() + "|" + period + "|" + subject.replace('|', ' ')

    /** صف واحد: (اليوم ٠–٦، الحصة ١–١٢، المادة). */
    fun decode(row: UDRow): Triple<Int, Int, String>? {
        val p = row.text.split("|")
        if (p.size < 3) return null
        val d = p[0].toIntOrNull() ?: return null
        val k = p[1].toIntOrNull() ?: return null
        if (d !in 0..6 || k !in 1..MAX) return null
        return Triple(d, k, p.drop(2).joinToString("|"))
    }

    /** شبكة الأسبوع: يوم ⇒ (حصة ⇒ مادة)، مرتبة بالحصة. */
    fun grid(rows: List<UDRow>): Map<Int, List<Pair<Int, String>>> =
        rows.mapNotNull { decode(it) }
            .groupBy { it.first }
            .mapValues { e -> e.value.map { it.second to it.third }.sortedBy { it.first } }

    /** أول حصة فاضية في اليوم — الخطوة التالية لما المستخدم يضيف. */
    fun nextPeriod(grid: Map<Int, List<Pair<Int, String>>>, day: Int): Int {
        val used = grid[day]?.map { it.first }?.toSet() ?: emptySet()
        return (1..MAX).firstOrNull { it !in used } ?: (MAX + 1)
    }

    /**
     * سبب منع الإضافة، أو `null` لو الإضافة مسموحة.
     *
     * الشاشة كانت بتسيب الزرار شغّال وتسيب الضغطة تعمل لا شىء لو المادة فاضية أو اليوم كمل حصصه —
     * والمستخدم بيقراها «التطبيق باظ». فالسبب هنا نص عربي مفهوم، ومقيس في [NewToolsTest].
     */
    fun blockReason(subject: String, grid: Map<Int, List<Pair<Int, String>>>, day: Int): String? = when {
        subject.isBlank() -> "اكتب اسم المادة الأول"
        nextPeriod(grid, day) > MAX -> "اليوم كمل " + ar(MAX.toString()) + " حصة"
        else -> null
    }

    /** موضع الحصة في صفوف المخزن (مش في قايمة اليوم) — عشان المسح يمسح الصف الصح مش اللي قبله. */
    fun indexOfPeriod(rows: List<UDRow>, day: Int, period: Int): Int =
        rows.indexOfFirst { r -> decode(r)?.let { it.first == day && it.second == period } == true }

    /** الصفوف بعد مسح حصة واحدة. لو مش موجودة، بترجع زي ما هي. */
    fun withoutPeriod(rows: List<UDRow>, day: Int, period: Int): List<UDRow> {
        val i = indexOfPeriod(rows, day, period)
        return if (i < 0) rows else rows.filterIndexed { k, _ -> k != i }
    }
}

@Composable
fun SchoolTableScreen() {
    var rows by remember { mutableStateOf(UserData.rows(SchoolTable.KEY)) }
    var day by rememberSaveable { mutableStateOf(0) }
    var subject by rememberSaveable { mutableStateOf("") }
    val subjectFocus = remember { FocusRequester() }
    val grid = SchoolTable.grid(rows)
    val next = SchoolTable.nextPeriod(grid, day)
    val reason = SchoolTable.blockReason(subject, grid, day)
    Column(Modifier.fillMaxSize().padding(dpx(DesignTokens.SPACE[4].toFloat()))) {
        Text("اليوم: " + SchoolTable.DAYS[day] + " · " + (if (next > SchoolTable.MAX) "اليوم كمل " + ar(SchoolTable.MAX.toString()) + " حصة" else "الحصة الجاية: " + ar(next.toString())),
            Modifier.testTag("school_next"))
        Row(horizontalArrangement = Arrangement.spacedBy(dpx(DesignTokens.SPACE[2].toFloat()))) {
            ZadTextButton({ day = (day + 6) % 7 }, Modifier.testTag("school_prev_day")) { Text("اليوم اللي فات") }
            ZadTextButton({ day = (day + 1) % 7 }, Modifier.testTag("school_next_day")) { Text("اليوم اللي بعده") }
        }
        OutlinedTextField(subject, { subject = it }, label = { Text("المادة") },
            modifier = Modifier.fillMaxWidth().focusRequester(subjectFocus).testTag("school_subject"))
        ZadFilledButton({
            val k = SchoolTable.nextPeriod(grid, day)
            if (SchoolTable.blockReason(subject, grid, day) == null && k <= SchoolTable.MAX) {
                UserData.add(SchoolTable.KEY, UDRow(SchoolTable.DAYS[day], SchoolTable.encode(day, k, subject.trim()), HifzStore.today().toLong()))
                rows = UserData.rows(SchoolTable.KEY)
                subject = ""
            }
        }, Modifier.testTag("school_add"), enabled = reason == null) { Text("أضف حصة") }
        // السبب مكتوب تحت الزرار المعطّل — مش «خطأ»، جملة المستخدم بيفهمها.
        if (reason != null) {
            Text(reason, Modifier.padding(top = dpx(DesignTokens.SPACE[2].toFloat())).testTag("school_block_reason"))
        }
        val today = grid[day].orEmpty()
        ZadListState(count = today.size, emptyTitle = "مفيش حصص في اليوم ده",
            emptyBody = "اكتب اسم المادة واضغط «أضف حصة» — الجدول بيتخزن على الجهاز.",
            emptyActionLabel = "اكتب أول حصة",
            emptyAction = { subjectFocus.requestFocus() }) {
            LazyColumn { items(today.size) { i ->
                ZadListRow(ZadIdentity.current, zadPalette(ZadIdentity.current),
                    "الحصة " + ar(today[i].first.toString()), today[i].second,
                    tag = "school_row_" + i, showDivider = i != today.size - 1,
                    trailing = {
                        ZadTextButton({
                            UserData.removeAt(SchoolTable.KEY, SchoolTable.indexOfPeriod(rows, day, today[i].first))
                            rows = UserData.rows(SchoolTable.KEY)
                        }, Modifier.testTag("school_del_" + i)) { Text("امسح") }
                    })
            } }
        }
    }
}
