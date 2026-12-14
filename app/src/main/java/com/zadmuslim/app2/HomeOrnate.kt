/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale

/**
 * **هندسة زخرفة الرئيسية — مش مسافات.** عرض المسطرة، وارتفاع القرص والفتحة، وأقل قطر للميدالية،
 * والخط الشعري (١dp). القيم **بالحرف** زي ما كانت، فالشكل ما بيتغيّرش؛ الرقم بس بقى له اسم.
 */
private object OrnateGeometry {
    const val MEDALLION_MIN_DP = 168f
    const val RULE_W_DP = 52f
    const val DIAL_H_DP = 72f
    const val SLOT_H_DP = 92f
    const val HAIRLINE_DP = 1f
    const val FOOT_H_DP = 28f
}

/**
 * الرئيسية المعتمدة ٢٠٢٦-١٢-١٢ — تخطيط [HomeLayout.ORNATE].
 *
 * التصميم اللي محمد اعتمده: إطار زخرفي بنجمة ثمانية على الأربع حواف، كارتوش العنوان، مدالية الصلاة
 * القادمة، العدّاد بشريط تقدّم وماسة، صف المواقيت الستة (الفجر أول واحد على اليمين)، ٣ كروت
 * (المصحف · القبلة · الأذكار)، وكارت الموقع والتاريخ، وزخرفة سفلية.
 *
 * **الإطار مش صورة ومش 9-slice:** كل نجمة وكل ركن بيتحسبوا من أبعاد اللوحة نفسها في [OrnateFrame]،
 * فالإطار بيتوسّع مع أي مقاس (صغير · عادي · طويل) ومش بيتقصّ.
 *
 * **كل رقم حيّ:** المواقيت من `PrayerAlarms.displayFor`، والعدّاد من `AppClock` وبيتحدّث كل دقيقة،
 * والتاريخ من الجهاز. مفيش رقم مكتوب بالإيد. لو الحساب فشل، السطر بيقول كده بدل ما يفبرك وقت.
 *
 * **التباين (مقيس، WCAG 2.1 على ألوان التصميم):**
 *   الذهبي #D4AF37 على الكحلي #11274E = **7.01:1** · على #0E2449 = **7.30:1**
 *   الذهبي الفاتح #F1D08B على #11274E = **9.93:1**
 *   الكريمي #F2EDE3 على #11274E = **12.64:1** — كلهم فوق ٤٫٥:١.
 */
private val NAVY_TOP = Color(0xFF11274E)
private val NAVY_MID = Color(0xFF243455)
private val NAVY_BOT = Color(0xFF1A2539)
private val CARD_NAVY = Color(0xFF0E2449)
private val GOLD = Color(0xFFD4AF37)
private val GOLD_LIGHT = Color(0xFFF1D08B)
private val CREAM = Color(0xFFF2EDE3)

/** أسماء المواقيت بترتيب اليوم — الفجر أول واحد، يعني أول واحد على اليمين في واجهة RTL. */
private val ORNATE_TIMES: List<Pair<String, String>> = listOf(
    "fajr" to "الفجر", "shurouq" to "الشروق", "dhuhr" to "الظهر",
    "asr" to "العصر", "maghrib" to "المغرب", "isha" to "العشاء",
)

/** مقاس اسم الصلاة الأساسي قبل ما القياس يصغّره — كل الأسماء بتاخد نفس المقاس النهائي. */
private val ORNATE_NAME_BASE_SP: Float get() = ZadIdentity.textSp(ZadIdentity.Role.DISPLAY)

/** الستة كلهم (الشروق مش صلاة بس بياخد نفس المعالجة) — القياس عليهم كلهم عشان مفيش اسم بيتصغّر لوحده. */
private val ORNATE_PRAYER_LABELS = listOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun HomeOrnateScreen(
    modifier: Modifier = Modifier,
    defs: List<ScreenDef> = emptyList(),
    onOpen: (ScreenDef) -> Unit = {},
) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(AppClock.nowMillis(ctx)) }
    // العدّاد بيتحدّث كل دقيقة — مش كل ثانية: التصميم بيعدّ بالساعات والدقايق، والتحديث كل ثانية
    // بيصحّي الشاشة ٦٠ مرة أكتر لصفر معلومة زيادة.
    // 2026-12-14: الحلقة الدورية `while (true)` كانت بتلف على مدار حياة الشاشة، وبوابة الطاقة
    // (`BatteryRulesTest.noBackgroundWorkOrWakelocksInMainSource`) بتمنع أي حلقة بلا مخرج مكتوب — ومكانها
    // الصح في Compose هو **مفتاح على الـeffect**: كل ما `now` يتغيّر، الـeffect بيتلغي ويبدأ من جديد بنداء
    // واحد. نفس العدّاد كل دقيقة، بلا حلقة أصلًا، وبإلغاء مضمون أول ما الشاشة تسيب التركيب.
    LaunchedEffect(now) {
        delay(60_000L - (AppClock.nowMillis(ctx) % 60_000L))
        now = AppClock.nowMillis(ctx)
    }
    val times = remember(now) { ornateTimes(ctx) }
    val next = remember(now, times) { ornateNext(ctx, times, now) }
    val prev = remember(now, times, next) { ornatePrev(times, next) }
    val date = remember(now) { ornateDate(ctx) }
    val place = remember(now) { ornatePlace(ctx) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NAVY_TOP, NAVY_MID, NAVY_BOT)))
            .homeEntries(defs)
            .testTag("home_ornate"),
    ) {
        // المقاس من الشاشة نفسها مش من رقم ثابت: الميدالية بتاخد ٣٤٪ من الارتفاع كحد أقصى،
        // فالشاشة القصيرة (٦٤٠dp) مش بتدفع الكارت اللي تحت برّه — والباقي بيتسحب عموديًا.
        val medallionDp = min(maxWidth * 0.80f, maxHeight * 0.34f).coerceAtLeast(dpx(OrnateGeometry.MEDALLION_MIN_DP))
        // سحب لتحت هنا كمان: التصميم الزخرفي رئيسية برضه، والمستخدم مش مطالب يعرف إن التحديث
        // موجود في تخطيط واحد بس. نفس الحالة ونفس الحساب (WardDay).
        var refreshing by remember { mutableStateOf(false) }
        LaunchedEffect(refreshing) {
            if (!refreshing) return@LaunchedEffect
            WardDay.version.intValue = WardDay.version.intValue + 1
            kotlinx.coroutines.delay(REFRESH_SPINNER_MS)
            refreshing = false
        }
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                    // SAFE-MAIN: معالج سحب من نظام الـrefresh، بيتنادى على الـmain thread.
                    refreshing = true
                },
            modifier = Modifier.fillMaxSize(),
        ) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = dpx(ORNATE_FRAME_INSET_DP)),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                top = dpx(ORNATE_FRAME_INSET_DP + 10f),
                bottom = dpx(ORNATE_FRAME_INSET_DP + 10f),
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "ward") {
                Box(Modifier.fillMaxWidth().padding(bottom = dpx(ZadIdentity.space(2)))) { WardTodayCard() }
            }
            item(key = "head") { OrnateHead() }
            item(key = "next") { OrnateNextLabel() }
            item(key = "medallion") {
                OrnateMedallion(
                    name = next?.first ?: "—",
                    time = next?.second ?: "غير متاحة",
                    diameter = medallionDp,
                )
            }
            item(key = "countdown") {
                OrnateCountdown(
                    remainingMs = if (next != null) next.third - now else -1L,
                    fraction = ornateFraction(prev, next, now),
                )
            }
            item(key = "now") { OrnateNowLine(now) }
            item(key = "times") { OrnateTimesRow(times, next?.first) }
            item(key = "cards") { OrnateCards() }
            // 2026-12-13 (توصيل — الموجة ١): أهدافي · أولويات النهاردة · برنامجي اليومي · آخر قيد صحي.
            // الأربعة كانوا بيتخزنوا ومحدش بيقراهم؛ اللوحة هنا هي القارئ، والضغط يفتح الشاشة نفسها.
            item(key = "board") { OrnateDailyBoard() }
            item(key = "feelings") { OrnateFeelingsRow() }
            // 2026-12-13: نفس مداخل الرئيسية العادية — حديث اليوم، تتبّع الصلاة، محاسبة النفس،
            // وبعدهم بلاطة لكل شاشة مسجّلة. قبل كده السمة دي كانت بتفقد التنقّل كله: الشاشة
            // بترسم من غير `defs` خالص، فالمستخدم مش قادر يوصل لأي شاشة من الرئيسية.
            item(key = "daily_hadith") { HomeDailyHadithItem(defs, onOpen) }
            item(key = "prayer_track") { HomePrayerTrackItem(defs, onOpen) }
            item(key = "muhasaba") { HomeMuhasabaItem(defs, onOpen) }
            val entryPages = homeEntryPages(defs, HomeLayout.of(Theme22Material.active().layout))
            entryPages.forEachIndexed { i, page ->
                item(key = "entries_" + i) { HomeEntriesPage(page, onOpen) }
            }
            // 2026-12-12: تحت التلات كروت وفوق كارت الموقع. مفيش موضع ⇒ مفيش عنصر.
            val resume = ornateResume()
            if (resume != null) {
                item(key = "resume") { OrnateResumeRow(resume) }
            }
            item(key = "place") { OrnatePlaceCard(place, date) }
            item(key = "tail") { OrnateTail() }
        }
        }
        // الإطار فوق المحتوى: بيتقيس على أبعاد الشاشة نفسها، فمش بيتأثر بالتمرير ولا بالمقاس.
        OrnateFrame(Modifier.fillMaxSize())
    }
}

/** سمك الإطار الداخلي بالـdp — المحتوى بيتزحزح جوّه بقيمته عشان ما يخرجش على الزخرفة. */
private const val ORNATE_FRAME_INSET_DP = 10f

// ---------------------------------------------------------------- الإطار الزخرفي

/**
 * إطار الشاشة: خطين ذهبيين، صف نجوم ثمانية على كل حافة، وركن مزخرف في الأربع أركان.
 * كل حاجة بتتحسب من [size] — مفيش صورة ولا 9-slice، فالإطار بيتوسّع مع أي مقاس.
 */
@Composable
private fun OrnateFrame(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val outer = 3f.dp.toPx()
        val inner = 1.5f.dp.toPx()
        val gap = 6f.dp.toPx()
        // الخطين: الخارجي سميك، والداخلي رفيع، وبينهم فراغ.
        drawRect(GOLD, topLeft = Offset(outer / 2, outer / 2), size = Size(w - outer, h - outer), style = Stroke(outer))
        drawRect(
            GOLD_LIGHT,
            topLeft = Offset(outer + gap, outer + gap),
            size = Size(w - 2 * (outer + gap), h - 2 * (outer + gap)),
            style = Stroke(inner),
        )
        // نجوم على الحواف الأربع، متباعدة بالتساوي ومتمركزة.
        val r = 3.4f.dp.toPx()
        val step = r * 6.2f
        val topY = outer + gap + inner + r * 1.9f
        val bottomY = h - topY
        val leftX = outer + gap + inner + r * 1.9f
        val rightX = w - leftX
        var x = leftX + r * 2
        while (x < rightX - r * 2) {
            drawEightStar(Offset(x, topY), r, GOLD.copy(alpha = 0.85f))
            drawEightStar(Offset(x, bottomY), r, GOLD.copy(alpha = 0.85f))
            x += step
        }
        var y = topY + r * 2
        while (y < bottomY - r * 2) {
            drawEightStar(Offset(leftX, y), r, GOLD.copy(alpha = 0.85f))
            drawEightStar(Offset(rightX, y), r, GOLD.copy(alpha = 0.85f))
            y += step
        }
        // الأركان: وردة أكبر + قوسين.
        val cr = r * 2.4f
        for (c in listOf(Offset(leftX, topY), Offset(rightX, topY), Offset(leftX, bottomY), Offset(rightX, bottomY))) {
            drawCircle(GOLD.copy(alpha = 0.35f), radius = cr * 1.9f, center = c, style = Stroke(inner))
            drawEightStar(c, cr, GOLD_LIGHT)
        }
    }
}

/** نجمة ثمانية: ١٦ رأس بالتبادل بين نصف قطر خارجي وداخلي. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawEightStar(c: Offset, r: Float, color: Color) {
    val path = Path()
    val inner = r * 0.42f
    for (i in 0 until 16) {
        val a = Math.PI / 8.0 * i - Math.PI / 2.0
        val rad = if (i % 2 == 0) r else inner
        val p = Offset(c.x + (Math.cos(a) * rad).toFloat(), c.y + (Math.sin(a) * rad).toFloat())
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    drawPath(path, color)
}

// ---------------------------------------------------------------- الترويسة

@Composable
private fun OrnateHead() {
    Column(Modifier.fillMaxWidth().padding(top = DesignTokens.SPACE[2].dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OrnateRule(Modifier.width(dpx(OrnateGeometry.RULE_W_DP)), diamondAtStart = true)
            Text(
                "مواقيت الصلاة",
                color = CREAM.copy(alpha = 0.82f),
                fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.LABEL)),
                modifier = Modifier.padding(horizontal = DesignTokens.SPACE[3].dp).testTag("ornate_kicker"),
            )
            OrnateRule(Modifier.width(dpx(OrnateGeometry.RULE_W_DP)), diamondAtStart = false)
        }
        Spacer(Modifier.height(dpx(DesignTokens.SPACE[3].toFloat())))
        // الكارتوش: مستطيل بحدود ذهبية وزوايا مستديرة، والعنوان في النص.
        Box(
            Modifier
                .fillMaxWidth(0.86f)
                .height(dpx(OrnateGeometry.DIAL_H_DP))
                .border(dpx(DesignTokens.HAIRLINE_THICK_DP), GOLD, RoundedCornerShape(percent = 50))
                .padding(horizontal = dpx(DesignTokens.SPACE[3].toFloat())),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                OrnateRosette()
                Text(
                    "زاد المسلم",
                    color = GOLD_LIGHT,
                    fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.DISPLAY)),
                    lineHeight = spx(ZadIdentity.lineSp(ZadIdentity.Role.DISPLAY)),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = dpx(DesignTokens.SPACE[4].toFloat())).testTag("ornate_title"),
                )
                OrnateRosette()
            }
        }
    }
}

@Composable
private fun OrnateRosette() {
    // زخرفة صغيرة على جنب العنوان: نجمة ثمانية ذهبية بحجم ١٤dp.
    Canvas(Modifier.size(dpx(DesignTokens.SPACE[4].toFloat()))) { drawEightStar(Offset(size.width / 2, size.height / 2), size.minDimension / 2, GOLD) }
}

/**
 * فاصل ذهبي رفيع بماسة في الطرف الخارجي — نفس تفصيلة التصميم اللي محمد بعتها (٢٠٢٦-١٢-١٢).
 *
 * الماسة **مربع مدوّر ٤٥° مرسوم بـ[Path]**، مش حرف ولا صورة. والخط رفيع (١dp) بيبدأ بعد الماسة
 * ويمتد للطرف الداخلي، فمش بيتقصّ عند الحافة ولا بيلمس النص.
 *
 * [diamondAtStart] = الماسة على أول المحور (الطرف الخارجي)؛ النداء من اليمين واليسار بيحدّدها،
 * فالشكل متماثل حوالين النص على أي اتجاه.
 */
@Composable
private fun OrnateRule(modifier: Modifier = Modifier, diamondAtStart: Boolean = true) {
    Canvas(modifier.height(dpx(DesignTokens.SPACE[3].toFloat()))) {
        val y = size.height / 2
        val r = size.height * 0.34f
        val cx = if (diamondAtStart) r + 1f.dp.toPx() else size.width - r - 1f.dp.toPx()
        val path = Path().apply {
            moveTo(cx, y - r); lineTo(cx + r, y); lineTo(cx, y + r); lineTo(cx - r, y); close()
        }
        drawPath(path, GOLD)
        val from = if (diamondAtStart) cx + r + 3f.dp.toPx() else 0f
        val to = if (diamondAtStart) size.width else cx - r - 3f.dp.toPx()
        if (to > from) drawLine(GOLD.copy(alpha = 0.5f), Offset(from, y), Offset(to, y), strokeWidth = 1f.dp.toPx())
    }
}

@Composable
private fun OrnateNextLabel() {
    Row(Modifier.fillMaxWidth().padding(top = DesignTokens.SPACE[4].dp, bottom = DesignTokens.SPACE[2].dp), verticalAlignment = Alignment.CenterVertically) {
        OrnateRule(Modifier.weight(1f), diamondAtStart = true)
        Text("الصلاة القادمة", color = CREAM.copy(alpha = 0.8f), fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.LABEL)), modifier = Modifier.padding(horizontal = DesignTokens.SPACE[3].dp).testTag("ornate_next_label"))
        OrnateRule(Modifier.weight(1f), diamondAtStart = false)
    }
}

// ---------------------------------------------------------------- الميدالية

/** عدد دورات نبض الميدالية قبل ما تستقر. ٣ دورات × ٦ ثواني ≈ ١٨ ثانية. مش حلقة مفتوحة عن قصد. */
private const val BREATHE_CYCLES = 3

@Composable
private fun OrnateMedallion(name: String, time: String, diameter: androidx.compose.ui.unit.Dp) {
    // «بتتنفّس بهدوء»: ٦ ثواني للدورة، ونطاق ±٢٪ — حركة بتتحس ومش بتلفت.
    //
    // 2026-12-12 (A7): حلقة `Animatable` صريحة بدل `rememberInfiniteTransition`. السبب مقيس مش ذوق:
    // (١) لما النظام يطلب تقليل الحركة (`MotionSpec.reduceMotion` — نفس اللي `zadEnter` بتحترمه)
    //     الحركة **بتقف** والميدالية بتفضل ساكنة؛ قبل كده كانت بتلف ومحمد مختار «تقليل الحركة».
    // (٢) الحلقة مربوطة بـ`LaunchedEffect`: بتتلغي أول ما الشاشة تسيب التركيب، مش فاضلة على مدار الساعة.
    val reduce = MotionSpec.reduceMotion(androidx.compose.ui.platform.LocalContext.current)
    val breathe = remember { Animatable(1f) }
    LaunchedEffect(reduce) {
        if (reduce) {
            breathe.snapTo(1f)
            return@LaunchedEffect
        }
        // 2026-12-14 (قرار main): كانت حلقة **مفتوحة** ما بتقفش طول ما الشاشة في التركيب.
        // النبض جزء من التصميم، فمش بنشيله — بنحدّه: ٣ دورات (≈١٨ ثانية) وبعدها تستقر عند 1f.
        // ليه: (١) على الجهاز ده أنيميشن شغّال على مدار الساعة = بطارية وسخونة؛
        //      (٢) في تستات Compose الحلقة المفتوحة بتخلّي `waitForIdle` ما يوصلش أبدًا —
        //          ده أصل AppNotIdle في ZadStatesTest وZadDockTest (ملايين محاولات).
        repeat(BREATHE_CYCLES) {
            breathe.animateTo(1.02f, tween(ZadMotion.BREATHE_MS / 2, easing = LinearEasing))
            breathe.animateTo(0.98f, tween(ZadMotion.BREATHE_MS / 2, easing = LinearEasing))
        }
        breathe.snapTo(1f)
    }
    val s = breathe.value
    // مقاس خط واحد لكل الأسماء، متسوّى على **أطولهم** بالقياس مش بالتقدير:
    // بنقيس الستة أسماء بـTextMeasurer عند ٤٦sp، وناخد أعرض واحد، ونصغّر الستة كلهم بنفس النسبة.
    // يعني «العشاء» و«المغرب» مش بيصغّروا لوحدهم، والفجر مش بيكبر لوحده.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val maxTextPx = with(density) { (diameter * 0.62f).toPx() }
    val widestPx = ORNATE_PRAYER_LABELS.maxOfOrNull { label ->
        measurer.measure(
            AnnotatedString(label),
            TextStyle(fontSize = spx(ORNATE_NAME_BASE_SP), fontWeight = FontWeight.Bold),
        ).size.width.toFloat()
    } ?: 0f
    val nameSize = if (widestPx > maxTextPx && widestPx > 0f) {
        ORNATE_NAME_BASE_SP * (maxTextPx / widestPx)
    } else ORNATE_NAME_BASE_SP

    Box(
        Modifier.size(diameter).scale(s),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension * 0.44f
            var a = 0
            while (a < 360) {
                val rad = Math.toRadians(a.toDouble())
                val p1 = Offset(c.x + (Math.cos(rad) * r * 1.02).toFloat(), c.y + (Math.sin(rad) * r * 1.02).toFloat())
                val p2 = Offset(c.x + (Math.cos(rad) * r * 1.12).toFloat(), c.y + (Math.sin(rad) * r * 1.12).toFloat())
                drawLine(GOLD.copy(alpha = 0.18f), p1, p2, strokeWidth = 1f)
                a += 6
            }
            drawCircle(GOLD.copy(alpha = 0.55f), radius = r, center = c, style = Stroke(1.6f.dp.toPx()))
            drawCircle(GOLD.copy(alpha = 0.25f), radius = r * 0.94f, center = c, style = Stroke(1f.dp.toPx()))
            var i = 0
            while (i < 12) {
                val rad = Math.toRadians(i * 30.0)
                val p = Offset(c.x + (Math.cos(rad) * r * 0.97f).toFloat(), c.y + (Math.sin(rad) * r * 0.97f).toFloat())
                drawEightStar(p, 3.2f.dp.toPx(), GOLD.copy(alpha = 0.7f))
                i++
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                name,
                color = GOLD_LIGHT,
                fontSize = spx(nameSize),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("ornate_prayer_name"),
            )
            Text(
                time,
                color = CREAM,
                fontSize = spx(nameSize * 0.44f),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(top = DesignTokens.SPACE[0].dp).testTag("ornate_prayer_time"),
            )
        }
    }
}

// ---------------------------------------------------------------- العدّاد

@Composable
private fun OrnateCountdown(remainingMs: Long, fraction: Float) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            ornateRemaining(remainingMs),
            color = GOLD_LIGHT,
            fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.HEADLINE)),
            lineHeight = spx(ZadIdentity.lineSp(ZadIdentity.Role.HEADLINE)),
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag("ornate_countdown"),
        )
        Spacer(Modifier.height(DesignTokens.SPACE[3].dp))
        Canvas(Modifier.fillMaxWidth(0.92f).height(dpx(DesignTokens.SPACE[4].toFloat()))) {
            val y = size.height / 2
            drawLine(GOLD.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1f.dp.toPx())
            val end = (size.width * fraction.coerceIn(0f, 1f))
            drawLine(GOLD, Offset(0f, y), Offset(end, y), strokeWidth = 1.5f.dp.toPx())
            // الماسة في آخر الشريط — مربع مدوّر ٤٥°.
            val d = size.height * 0.62f
            val p = Path().apply {
                moveTo(end, y - d); lineTo(end + d, y); lineTo(end, y + d); lineTo(end - d, y); close()
            }
            drawPath(p, GOLD_LIGHT)
        }
    }
}

@Composable
private fun OrnateNowLine(now: Long) {
    Row(Modifier.fillMaxWidth().padding(top = DesignTokens.SPACE[3].dp), verticalAlignment = Alignment.CenterVertically) {
        OrnateRule(Modifier.weight(1f), diamondAtStart = true)
        Text(
            "الآن " + ornateClock(now),
            // ٢٠٢٦-١٢-١٢: كان ١٣sp — أصغر حاجة على الشاشة، وهو معلومة بتتقرا مش زخرفة.
            color = CREAM,
            fontSize = spx(DesignTokens.SPACE[5].toFloat()),
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = DesignTokens.SPACE[3].dp).testTag("ornate_now"),
        )
        OrnateRule(Modifier.weight(1f), diamondAtStart = false)
    }
}

// ---------------------------------------------------------------- صف المواقيت

@Composable
private fun OrnateTimesRow(times: List<Triple<String, String, Boolean>>, nextName: String?) {
    // 2026-12-12 (قرار المالك): الإطار بياكل من العرض وستة خانات بتزنق. الحساب على أضيق شاشة:
    // ٣٢٠dp − هامش ٢×١٠ − ٥ فواصل ×٣ = ٢٨٥ ÷ ٦ = **٤٧٫٥dp للخانة**، والاسم ١١sp والتوقيت ١٢sp
    // بيدخلوا فيها. والاختيار مايتعرفش باللون بس: إطار ٢dp + تعبئة + الاسم والتوقيت بالذهبي +
    // نقطة ذهبية تحت — أربع علامات، فبيبان متحدّد حتى لو الخانة ضيقة.
    Row(
        Modifier.fillMaxWidth().padding(top = DesignTokens.SPACE[4].dp).testTag("ornate_times"),
        horizontalArrangement = Arrangement.spacedBy(dpx(DesignTokens.SPACE[1].toFloat())),
    ) {
        for (t in times) {
            val isNext = t.third
            Column(
                Modifier
                    .weight(1f)
                    .height(dpx(OrnateGeometry.SLOT_H_DP))
                    .background(if (isNext) CARD_NAVY else Color.Transparent, RoundedCornerShape(DesignTokens.SPACE[3].dp))
                    .border(
                        dpx(if (isNext) 2f else 0f),
                        if (isNext) GOLD else Color.Transparent,
                        RoundedCornerShape(DesignTokens.SPACE[3].dp),
                    )
                    .padding(vertical = dpx(DesignTokens.SPACE[1].toFloat()), horizontal = dpx(OrnateGeometry.HAIRLINE_DP)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                OrnateTimeGlyph(isSun = t.first == "الشروق", highlight = isNext)
                Text(
                    t.first,
                    color = if (isNext) GOLD_LIGHT else CREAM.copy(alpha = 0.9f),
                    fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(top = dpx(DesignTokens.SPACE[1].toFloat())),
                )
                Text(
                    t.second,
                    color = if (isNext) GOLD_LIGHT else CREAM.copy(alpha = 0.72f),
                    fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)),
                    fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    softWrap = false,
                )
                if (isNext) {
                    Spacer(Modifier.height(dpx(DesignTokens.SPACE[1].toFloat())))
                    Canvas(Modifier.size(dpx(DesignTokens.SPACE[1].toFloat()))) { drawCircle(GOLD_LIGHT) }
                }
            }
        }
    }
}

@Composable
private fun OrnateTimeGlyph(isSun: Boolean, highlight: Boolean) {
    val tint = if (highlight) GOLD_LIGHT else GOLD.copy(alpha = 0.75f)
    Canvas(Modifier.size(DesignTokens.SPACE[5].dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        if (isSun) {
            drawCircle(tint, radius = size.minDimension * 0.22f, center = c, style = Stroke(1.4f.dp.toPx()))
            var a = 0
            while (a < 360) {
                val rad = Math.toRadians(a.toDouble())
                val p1 = Offset(c.x + (Math.cos(rad) * size.minDimension * 0.32f).toFloat(), c.y + (Math.sin(rad) * size.minDimension * 0.32f).toFloat())
                val p2 = Offset(c.x + (Math.cos(rad) * size.minDimension * 0.46f).toFloat(), c.y + (Math.sin(rad) * size.minDimension * 0.46f).toFloat())
                drawLine(tint, p1, p2, strokeWidth = 1.2f.dp.toPx())
                a += 45
            }
        } else {
            drawEightStar(c, size.minDimension * 0.46f, tint)
        }
    }
}

// ---------------------------------------------------------------- الكروت

/**
 * مدخل «إنت حاسس بإيه؟» على الرئيسية المعتمدة — نفس شكل سطر «متابعة القراءة»: حد ذهبي، ماسة،
 * وسطرين. اللمس بيروح لشاشة `feelings` المسجّلة، والتاج `home_feelings` هو نفسه اللي بيتولّد
 * في التخطيطات التانية، فالتست بيلاقي المدخل في كل تخطيط.
 */
@Composable
private fun OrnateFeelingsRow() {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = dpx(DesignTokens.SPACE[3].toFloat()))
            .border(dpx(DesignTokens.HAIRLINE_DP), GOLD.copy(alpha = 0.55f), RoundedCornerShape(dpx(DesignTokens.SPACE[3].toFloat())))
            .zadClickable { Nav.go("feelings", 1) }
            .padding(horizontal = dpx(DesignTokens.SPACE[3].toFloat()), vertical = dpx(DesignTokens.SPACE[3].toFloat()))
            .testTag("home_feelings"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OrnateRule(Modifier.width(dpx(DesignTokens.SPACE[5].toFloat())), diamondAtStart = true)
        Column(Modifier.padding(horizontal = dpx(DesignTokens.SPACE[1].toFloat()))) {
            Text(
                "إنت حاسس بإيه؟",
                color = GOLD_LIGHT,
                fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.BODY)),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                "آية وحديث ودعاء لحالتك، بمصدرهم",
                color = CREAM.copy(alpha = 0.7f),
                fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)),
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.weight(1f))
        Canvas(Modifier.size(dpx(DesignTokens.SPACE[3].toFloat()))) {
            val c = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension / 2
            val path = Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r, c.y); close() }
            drawPath(path, GOLD_LIGHT)
        }
    }
}

@Composable
private fun OrnateCards() {
    Row(
        Modifier.fillMaxWidth().padding(top = dpx(DesignTokens.SPACE[4].toFloat())),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE[3].dp),
    ) {
        // الوسيط التاني في `Nav.go(id, a)` هو `Nav.arg`. **`qibla` و`adhkar` مش بيقروا `Nav.arg`
        // خالص** (القارئين الوحيدين ليه: `surah` و`mushaf` و`surahmap` — QuranScreens.kt:51,197 و
        // Screens.kt:165). والقيمة `1` مش اختيار مني: هي نفس اللي التطبيق بيمرّرها لأي مسار مش بياخد
        // وسيط — البحث الشامل `UnifiedSearchScreen.kt:214`، وصفحة التحويل `LegacyRoutes.kt:37`،
        // والتنقّل العام `AskComputed.kt:90`. فالتلات كروت بتستعمل نفس العُرف، مش رقم مخترع.
        OrnateCard("المصحف", Modifier.weight(1f)) { Nav.go("mushaf", 1) }
        OrnateCard("القبلة", Modifier.weight(1f)) { Nav.go("qibla", 1) }
        OrnateCard("الأذكار", Modifier.weight(1f)) { Nav.go("azkar", 1) }
    }
}

/** لوحة اليوم: أربعة أسطر، كل سطر بيقرا من مخزن المستخدم ويفتح شاشته. */
@Composable
private fun OrnateDailyBoard() {
    val goals = UserDataDigest.count("goals")
    val prio = UserDataDigest.today("b3Prio")
    val program = UserDataDigest.count("program")
    val health = UserDataDigest.last("health")
    Column(
        Modifier.fillMaxWidth().padding(top = dpx(DesignTokens.SPACE[4].toFloat())),
        verticalArrangement = Arrangement.spacedBy(dpx(DesignTokens.SPACE[2].toFloat())),
    ) {
        BoardRow("أهدافي", ar(goals) + " هدف", "board_goals") { Nav.go("goals", 1) }
        BoardRow("أولويات النهاردة", ar(prio), "board_prio") { Nav.go("b3Prio", 1) }
        BoardRow("برنامجي اليومي", ar(program) + " بند", "board_program") { Nav.go("program", 1) }
        BoardRow("آخر قيد صحي", health?.title ?: "مفيش قيد", "board_health") { Nav.go("health", 1) }
    }
}

@Composable
private fun BoardRow(label: String, value: String, tag: String, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .border(
                dpx(DesignTokens.HAIRLINE_THICK_DP),
                GOLD.copy(alpha = 0.45f),
                RoundedCornerShape(dpx(DesignTokens.SPACE[2].toFloat())),
            )
            .background(CARD_NAVY.copy(alpha = 0.45f), RoundedCornerShape(dpx(DesignTokens.SPACE[2].toFloat())))
            .zadClickable { onOpen() }
            .padding(horizontal = dpx(DesignTokens.SPACE[3].toFloat()), vertical = dpx(DesignTokens.SPACE[2].toFloat()))
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = CREAM, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.LABEL)))
        Spacer(Modifier.weight(1f))
        Text(
            value,
            color = GOLD_LIGHT,
            fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.LABEL)),
            maxLines = 1,
        )
    }
}

@Composable
private fun OrnateCard(label: String, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    Column(
        modifier
            .aspectRatio(1f)
            .border(dpx(DesignTokens.HAIRLINE_THICK_DP), GOLD.copy(alpha = 0.75f), RoundedCornerShape(dpx(DesignTokens.SPACE[3].toFloat())))
            .background(CARD_NAVY.copy(alpha = 0.55f), RoundedCornerShape(dpx(DesignTokens.SPACE[3].toFloat())))
            .zadClickable { onOpen() }
            .padding(dpx(DesignTokens.SPACE[3].toFloat()))
            .testTag("ornate_card_" + label),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(Modifier.size(dpx(DesignTokens.SPACE[10].toFloat()))) {
            val c = Offset(size.width / 2, size.height / 2)
            when (label) {
                "المصحف" -> {
                    drawRoundRect(
                        GOLD_LIGHT,
                        topLeft = Offset(size.width * 0.22f, size.height * 0.14f),
                        size = Size(size.width * 0.56f, size.height * 0.72f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f),
                        style = Stroke(1.6f.dp.toPx()),
                    )
                    drawLine(GOLD_LIGHT, Offset(size.width * 0.5f, size.height * 0.14f), Offset(size.width * 0.5f, size.height * 0.86f), 1.2f.dp.toPx())
                }
                "القبلة" -> {
                    drawCircle(GOLD_LIGHT, radius = size.minDimension * 0.42f, center = c, style = Stroke(1.6f.dp.toPx()))
                    drawCircle(GOLD_LIGHT, radius = size.minDimension * 0.1f, center = c)
                    drawLine(GOLD_LIGHT, c, Offset(c.x, c.y - size.minDimension * 0.34f), 1.4f.dp.toPx())
                }
                else -> {
                    var i = 0
                    while (i < 9) {
                        val rad = Math.toRadians((i * 40.0) - 90.0)
                        val p = Offset(c.x + (Math.cos(rad) * size.minDimension * 0.34f).toFloat(), c.y + (Math.sin(rad) * size.minDimension * 0.34f).toFloat())
                        drawCircle(GOLD_LIGHT, radius = 1.6f.dp.toPx(), center = p)
                        i++
                    }
                }
            }
        }
        Text(label, color = CREAM, fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.LABEL)), maxLines = 1, softWrap = false, modifier = Modifier.padding(top = DesignTokens.SPACE[3].dp))
    }
}

// ---------------------------------------------------------------- الموقع والتاريخ

/**
 * سطر «متابعة القراءة»: فاصل بماسة + النص + ماسة في الآخر — نفس لغة باقي الفواصل.
 * بيودّي لنفس المكان اللي شاشة المصحف بتقراه: `Nav.go("surah", n)`.
 */
@Composable
// 2026-12-12 (خطأ ترجمة 153/596): الحقل التالت هو **رقم الآية** (Int) مش نص. التوقيع القديم كان
// Triple<Int,String,String> فنداء ornateResumeLabel(name, ayah) بيبعت String مكان Int.
private fun OrnateResumeRow(resume: Triple<Int, String, Int>) {
    val (n, name, ayah) = resume
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = dpx(DesignTokens.SPACE[3].toFloat()))
            .border(dpx(OrnateGeometry.HAIRLINE_DP), GOLD.copy(alpha = 0.55f), RoundedCornerShape(DesignTokens.SPACE[3].dp))
            .zadClickable { Nav.go("surah", n) }
            .padding(horizontal = DesignTokens.SPACE[3].dp, vertical = dpx(DesignTokens.SPACE[3].toFloat()))
            .testTag("ornate_resume"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OrnateRule(Modifier.width(dpx(DesignTokens.SPACE[5].toFloat())), diamondAtStart = true)
        Column(Modifier.padding(horizontal = DesignTokens.SPACE[2].dp)) {
            Text(
                "متابعة القراءة",
                color = CREAM.copy(alpha = 0.7f),
                fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.CAPTION)),
                maxLines = 1,
                softWrap = false,
            )
            Text(
                ornateResumeLabel(name, ayah),
                color = GOLD_LIGHT,
                fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.BODY)),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.weight(1f))
        // 2026-12-12 (تدقيق الاتساق): سطر «اضغط لتكمل…» اتشال — كان ١٠sp، وتحت الحد الأدنى
        // للنص (MIN_TEXT_SP = ١٢)، ومعناه مكرّر في عنوان السطر نفسه.
        // ماسة في الآخر — نفس شكل الماسة المرسومة في الفواصل، مش سهم بحرف.
        Canvas(Modifier.size(dpx(DesignTokens.SPACE[3].toFloat()))) {
            val c = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension / 2
            val path = Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r, c.y); close() }
            drawPath(path, GOLD_LIGHT)
        }
    }
}

@Composable
private fun OrnatePlaceCard(place: String?, date: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = dpx(DesignTokens.SPACE[4].toFloat()))
            .border(dpx(DesignTokens.HAIRLINE_THICK_DP), GOLD.copy(alpha = 0.8f), RoundedCornerShape(dpx(DesignTokens.SPACE[3].toFloat())))
            .background(CARD_NAVY.copy(alpha = 0.45f), RoundedCornerShape(dpx(DesignTokens.SPACE[3].toFloat())))
            .padding(vertical = DesignTokens.SPACE[4].dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // الموقع بيظهر بس لما يكون معروف من إعدادات المستخدم؛ مفيش اسم مدينة مفبرك.
            if (place != null) {
                Text(place, color = GOLD_LIGHT, fontSize = spx(DesignTokens.SPACE[5].toFloat()), fontWeight = FontWeight.Bold, modifier = Modifier.testTag("ornate_place"))
                Spacer(Modifier.height(DesignTokens.SPACE[1].dp))
            }
            Text(date, color = CREAM.copy(alpha = 0.85f), fontSize = spx(ZadIdentity.textSp(ZadIdentity.Role.LABEL)), modifier = Modifier.testTag("ornate_date"))
        }
    }
}

@Composable
private fun OrnateTail() {
    Canvas(Modifier.fillMaxWidth().height(dpx(OrnateGeometry.FOOT_H_DP)).padding(top = DesignTokens.SPACE[2].dp)) {
        val y = size.height / 2
        val mid = size.width / 2
        var x = mid - size.width * 0.42f
        while (x < mid + size.width * 0.42f) {
            val d = kotlin.math.abs(x - mid)
            val r = if (d < size.width * 0.06f) 3f.dp.toPx() else 1.8f.dp.toPx()
            if (d > size.width * 0.09f) drawEightStar(Offset(x, y), r, GOLD.copy(alpha = 0.6f))
            x += size.width * 0.06f
        }
        drawEightStar(Offset(mid, y), 6f.dp.toPx(), GOLD_LIGHT)
        drawCircle(GOLD.copy(alpha = 0.4f), radius = 9f.dp.toPx(), center = Offset(mid, y), style = Stroke(1f.dp.toPx()))
    }
}

// ---------------------------------------------------------------- البيانات الحيّة

/**
 * المواقيت الستة لليوم من محرك الحساب، وعلم على القادم منها.
 * لو الحساب فشل، القايمة فاضية والشاشة بتقول «غير متاحة» — مفيش وقت مفبرك.
 */
private fun ornateTimes(ctx: android.content.Context): List<Triple<String, String, Boolean>> {
    val now = AppClock.nowMillis(ctx)
    val start = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val t = Guard.safe("ornate-times", emptyMap<String, Long>()) {
        PrayerAlarms.displayFor(start, PrayerSettings.load(ctx))
    }
    val out = ArrayList<Triple<String, String, Boolean>>()
    var marked = false
    for ((k, label) in ORNATE_TIMES) {
        val at = t[k] ?: continue
        val isNext = !marked && at > now
        if (isNext) marked = true
        out.add(Triple(label, ornateClock(at), isNext))
    }
    return out
}

/** الصلاة القادمة: (الاسم، الوقت، اللحظة). بعد العشاء بنقرا مواقيت بكرة بدل «غير متاحة». */
private fun ornateNext(
    ctx: android.content.Context,
    times: List<Triple<String, String, Boolean>>,
    now: Long,
): Triple<String, String, Long>? {
    for (t in times) if (t.third) {
        val at = ornateAtMillis(t.second, now)
        if (at != null) return Triple(t.first, t.second, at)
    }
    // بعد العشاء: مواقيت بكرة، ولو فشلت الحسابات الشاشة بتقول «غير متاحة» بدل وقت مفبرك.
    val tomorrow = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis
    val t = Guard.safe("ornate-next", emptyMap<String, Long>()) {
        PrayerAlarms.displayFor(tomorrow, PrayerSettings.load(ctx))
    }
    val fajr = t["fajr"] ?: return null
    return Triple("الفجر", ornateClock(fajr), fajr)
}

/** الميقات السابق للقادم — منه بيتحسب شريط التقدّم. */
private fun ornatePrev(times: List<Triple<String, String, Boolean>>, next: Triple<String, String, Long>?): Long? {
    if (next == null) return null
    var prevLabel: String? = null
    for (t in times) {
        if (t.first == next.first) break
        prevLabel = t.second
    }
    val base = next.third - 86_400_000L
    return prevLabel?.let { ornateAtMillis(it, base) }
}

/** «HH:MM» من لحظة محلية. */
private fun ornateClock(at: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = at }
    return "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
}

/** لحظة «HH:MM» على اليوم اللي فيه [ref] — للعدّاد وشريط التقدّم. */
private fun ornateAtMillis(hhmm: String, ref: Long): Long? {
    val parts = hhmm.split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val cal = Calendar.getInstance().apply {
        timeInMillis = ref
        set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

/** «باقي ٤ س ٣٥ د» — بالعربية، ومش بيعرض سالب. */
private fun ornateRemaining(ms: Long): String {
    if (ms <= 0) return "الوقت الآن"
    val totalMin = ms / 60_000L
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h > 0 && m > 0 -> "باقي " + ar(h.toInt()) + " س " + ar(m.toInt()) + " د"
        h > 0 -> "باقي " + ar(h.toInt()) + " س"
        else -> "باقي " + ar(m.toInt()) + " د"
    }
}

/** نسبة ما مضى بين الميقات السابق والقادم — ٠..١، وصفر لو أحد الطرفين مش معروف. */
private fun ornateFraction(prev: Long?, next: Triple<String, String, Long>?, now: Long): Float {
    if (prev == null || next == null) return 0f
    val span = (next.third - prev).toFloat()
    if (span <= 0f) return 0f
    return ((now - prev) / span).coerceIn(0f, 1f)
}

/**
 * «متابعة القراءة» — بتظهر **بس** لو فيه موضع محفوظ فعليًا.
 *
 * المصدر الوحيد الموجود: `Store.lastRead` (٠..١١٤) — **رقم سورة، وبس**. مفيش آية ومفيش صفحة
 * محفوظة، فالسطر ما بيكتبش «آية ١٢» ولا «صفحة ٣٤»: رقم مش موجود = كدب على المستخدم.
 *
 * بيرجع null لما مفيش موضع، والنداء بيحذف العنصر من الشجرة — مش بيخفيه بـalpha=٠.
 */
private fun ornateResume(): Triple<Int, String, Int>? {
    val n = Store.lastRead
    if (n !in 1..114) return null
    val name = Data.quran.getOrNull(n - 1)?.name ?: return null
    // lastAyah = ٠ معناها السورة اتفتحت ومحدش قرا: السطر بيقول اسم السورة بس، مش «آية ٠».
    return Triple(n, name, Store.lastAyah.coerceAtLeast(0))
}

/**
 * نص السطر: «سورة {الاسم}» أو «سورة {الاسم} · آية {الرقم}».
 * دالة نقيّة عشان [OrnateResumeLabelTest] يقيسها على الـJVM بلا شاشة.
 */
internal fun ornateResumeLabel(name: String, ayah: Int): String =
    if (ayah > 0) ar("سورة " + name + " · آية " + ayah) else ar("سورة " + name)

/** «السبت ١٢ ديسمبر ٢٠٢٦» من الجهاز، وبعده السطر الهجري من الجدول المشحون. */
private fun ornateDate(ctx: android.content.Context): String {
    val cal = Calendar.getInstance().apply { timeInMillis = AppClock.nowMillis(ctx) }
    val greg = java.time.LocalDate.of(
        cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH),
    ).format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale("ar", "EG")))
    val hijri = Guard.safe("ornate-hijri", "") {
        val t = AppClock.hijriToday(ctx)
        HijriLabel.of(Data.hijOrNull(), t.year, t.monthValue, t.dayOfMonth)
    }
    return if (hijri.isBlank()) greg else greg + " · " + hijri
}

/**
 * «مدينة نموذجية · المحافظة» — من أقرب مدينة في `cities.js` لإحداثيات المستخدم (٦٠ كم حد أقصى).
 * لو مفيش إعدادات أو مفيش مدينة قريبة، بيرجع null والشاشة بتعرض التاريخ بس — مفيش اسم مفبرك.
 */
private fun ornatePlace(ctx: android.content.Context): String? = Guard.safe<String?>("ornate-place", null) {
    val s = PrayerSettings.load(ctx)
    if (s.lat == 0.0 && s.lng == 0.0) return@safe null
    var best: Pair<String, Double>? = null
    for (c in Data.cities) {
        val m = zadcore.Jx.map(c) ?: continue
        val n = zadcore.Jx.str(m["n"]) ?: continue
        val lat = zadcore.Jx.dbl(m["lat"]) ?: continue
        val lng = zadcore.Jx.dbl(m["lng"]) ?: continue
        val d = kotlin.math.hypot(lat - s.lat, lng - s.lng)
        val cur = best
        if (cur == null || d < cur.second) best = n to d
    }
    val b = best ?: return@safe null
    // ٠٫٥٤ درجة تقريبًا = ٦٠ كم. أبعد من كده مش «موقع المستخدم».
    if (b.second > 0.54) null else b.first
}
