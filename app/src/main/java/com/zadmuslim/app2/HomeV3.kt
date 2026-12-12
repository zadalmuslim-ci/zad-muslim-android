/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

/**
 * الرئيسية الجديدة — نفس تخطيط الشاشة اللي اتقفل تصميمها (مواقيت الصلاة · الصلاة القادمة · دايرة الصلاة ·
 * «باقي» · شريط التقدّم · صف المواقيت الستة · ٣ أزرار · المكان والتاريخ).
 *
 * **مصدر واحد للأرقام:** [buildHomeV3] بيقرا من `NextPrayer.compute` (اللي بيقرا `PrayerAlarms.displayFor`)
 * و`screens` من نفس المصدر، والتاريخ من `ZadWidget.line` (نفس سطر التاريخ اللي الودجت بيعرضه). مفيش حساب تاني
 * ومفيش رقم مكتوب بالإيد — أي قيمة مش محسوبة بتتشال من الشاشة بدل ما تتعرض غلط.
 *
 * الشاشة نفسها (HomeV3) **دالة نقية**: بتاخد [HomeV3State] وترسمه. عشان تتقاس بتست من غير جهاز، وتترند من
 * غير أندرويد، وتفضل هي هي في الاتنين.
 */
class HomeV3State(
    val names: List<String>,
    val times: List<String>,
    val nextIdx: Int,
    val nowMin: Int,
    val remainingMin: Int,
    val frac: Float,
    val dateLine: String,
    val place: String,
    /** الحساب فشل — الشاشة بتقول كده بدل ما تعرض أرقام مش حقيقية. */
    val failed: Boolean,
)

private val NAMES = listOf("الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء")
private val KEYS = listOf("fajr", "shurouq", "dhuhr", "asr", "maghrib", "isha")
private val AR = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
private fun arDigits(s: String) = s.map { if (it in '0'..'9') AR[it - '0'] else it }.joinToString("")

/* ===== بناء الحالة من مصادر التطبيق ===== */
private fun dayStart(ctx: Context): Long = Calendar.getInstance().apply {
    timeInMillis = AppClock.nowMillis(ctx)
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun clockOf(at: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = at }
    val h = c.get(Calendar.HOUR_OF_DAY); val m = c.get(Calendar.MINUTE)
    val h12 = if (h == 0) 12 else if (h > 12) h - 12 else h
    return arDigits("$h12:${if (m < 10) "0$m" else "$m"}")
}

/** اسم المكان من `cities.js` لو الإحداثيات مطابقة لمدينة مشحونة؛ لو البنية مختلفة بترجع فاضي والسطر بيتشال. */
private fun placeOf(ctx: Context, lat: Double, lng: Double): String = Guard.safe("home-place", "") {
    var found = ""
    for (raw in Data.cities) {
        val m = raw as? Map<*, *> ?: continue
        val n = (m["name"] as? String) ?: (m["n"] as? String) ?: continue
        val la = (m["lat"] as? Number)?.toDouble() ?: continue
        val ln = (m["lng"] as? Number)?.toDouble() ?: continue
        if (Math.abs(la - lat) < 0.02 && Math.abs(ln - lng) < 0.02) { found = n; break }
    }
    found
}

/**
 * كل الأرقام من مصادر التطبيق. [nowOverride] بيسمح للتست يثبّت اللحظة (قبل الفجر · بين صلاتين · بعد العشاء).
 */
fun buildHomeV3(ctx: Context, nowOverride: Int? = null): HomeV3State = Guard.safe("home-v3", HomeV3State(
    NAMES, List(6) { "—" }, 0, 0, 0, 0f, "", "", failed = true,
)) {
    val s = PrayerSettings.load(ctx)
    val start = dayStart(ctx)
    val t = PrayerAlarms.displayFor(start, s)
    val nowMillis = AppClock.nowMillis(ctx)
    val nowMin = nowOverride ?: ((nowMillis - start) / 60_000L).toInt().coerceIn(0, 1439)

    // الصلاة الجاية: أول واحدة لسه ما جاتش؛ وبعد العشاء نروح لمواقيت بكرة.
    val tm = ArrayList<String>(6)
    var nextIdx = -1
    var nextAt = 0L
    for ((i, k) in KEYS.withIndex()) {
        val at = t[k]
        if (at == null) { tm.add("—"); continue }
        tm.add(clockOf(at))
        val mins = ((at - start) / 60_000L).toInt()
        if (nextIdx < 0 && mins > nowMin) { nextIdx = i; nextAt = at }
    }
    if (nextIdx < 0) {
        val t2 = PrayerAlarms.displayFor(start + 86_400_000L, s)
        val f = t2["fajr"]
        if (f != null) { nextIdx = 0; nextAt = f }
    }
    val nextLabel = if (nextIdx < 0) "" else KEYS[nextIdx]
    val remMin = if (nextAt == 0L) 0 else (((nextAt - nowMillis) / 60_000L).toInt()).coerceAtLeast(0)
    val prevIdx = (nextIdx + 5) % 6
    val prevAt = t[KEYS[prevIdx]]
    val frac = if (prevAt == null || nextAt == 0L) 0f else {
        val span = (nextAt - prevAt).toFloat()
        if (span <= 0f) 0f else ((nowMillis - prevAt) / span).coerceIn(0f, 1f)
    }
    HomeV3State(
        names = NAMES, times = tm, nextIdx = if (nextIdx < 0) 0 else nextIdx, nowMin = nowMin,
        remainingMin = remMin, frac = frac,
        dateLine = ZadWidget.line(ctx, AppClock.gregorianToday(ctx)),
        place = placeOf(ctx, s.lat, s.lng),
        failed = nextLabel.isEmpty(),
    )
}

/* ===== الألوان: نفس لوحة التصميم المقفول ===== */
private class HPal(dark: Boolean) {
    val bg1 = if (dark) Color(0xFF0A1B2E) else Color(0xFFFCF7EC)
    val bg2 = if (dark) Color(0xFF061120) else Color(0xFFF2E6CB)
    val ink = if (dark) Color(0xFFF6EEDC) else Color(0xFF1B2430)
    val soft = if (dark) Color(0xFFB9C2CF) else Color(0xFF6B6250)
    val g1 = if (dark) Color(0xFFDCB558) else Color(0xFF7A5A16)
    val g3 = Color(0xFFDCB558)
    val card = if (dark) Color(0x14FFFFFF) else Color(0xFFFFFDF6)
    val hi = if (dark) Color(0x1FDCB558) else Color(0x22DCB558)
}

private fun DrawScope.girih(c: Color, alpha: Float, step: Float) {
    var gy = -step
    while (gy < size.height + step) {
        var gx = -step
        while (gx < size.width + step) {
            for (rot in listOf(0.0, 45.0)) {
                val p = Path()
                for (i in 0 until 4) {
                    val a = Math.toRadians(rot + 90.0 * i + 45.0)
                    val x = gx + (step * 0.30 * Math.cos(a)).toFloat()
                    val y = gy + (step * 0.30 * Math.sin(a)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                drawPath(p, c.copy(alpha = alpha), style = Stroke(0.7f * density))
            }
            gx += step
        }
        gy += step
    }
}

private fun DrawScope.rosette(c: Color, x: Float, y: Float, r: Float, petals: Int = 8) {
    val p = Path(); val n = petals * 2
    for (i in 0 until n) {
        val rr = if (i % 2 == 0) r else r * 0.55f
        val a = Math.toRadians(-90.0 + i * (360.0 / n))
        val px = x + (rr * Math.cos(a)).toFloat(); val py = y + (rr * Math.sin(a)).toFloat()
        if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
    }
    p.close(); drawPath(p, c, style = Stroke(0.9f * density)); drawCircle(c, r * 0.22f, Offset(x, y))
}

/* ===== الشاشة ===== */
@Composable
fun HomeV3(state: HomeV3State, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val p = HPal(isSystemInDarkTheme())
    val ruqaa: FontFamily = AppFont.familyOf(ctx, AppFont.Face.RUQAA, false)
    val amiri: FontFamily = AppFont.familyOf(ctx, AppFont.Face.AMIRI, false)
    val amiriB: FontFamily = AppFont.familyOf(ctx, AppFont.Face.AMIRI, true)

    /* الزراير الفيزيائية (M4): أسهم يمين/شمال تنقّل بين الـ٣ أزرار · ENTER/CENTER يفتح المختار ·
       MENU يفتح الإعدادات. الرجوع سايبه للنظام. الشاشة بتاخد الفوكس عند الفتح عشان المفاتيح توصلها. */
    val buttons = listOf("hisn", "prayer", "quran")
    var focusIdx by remember { mutableStateOf(-1) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { fr.requestFocus() }

    Column(
        Modifier.fillMaxSize().testTag("home_line")
            .focusRequester(fr).focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionRight -> { focusIdx = if (focusIdx <= 0) buttons.size - 1 else focusIdx - 1; true }
                    Key.DirectionLeft -> { focusIdx = if (focusIdx >= buttons.size - 1) 0 else focusIdx + 1; true }
                    Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> {
                        if (focusIdx >= 0) { onOpen(buttons[focusIdx]); true } else false
                    }
                    Key.Menu -> { onOpen("settings"); true }
                    else -> false
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(196.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.linearGradient(listOf(p.bg1, p.bg2), start = Offset(0f, 0f), end = Offset(600f, 900f)))
                girih(p.g3, 0.10f, 44f)
                rosette(p.g3, size.width / 2f, 34f, 8f)
            }
            Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("مواقيت الصلاة", style = TextStyle(fontFamily = amiri, fontSize = 9.sp, color = p.soft))
                Spacer(Modifier.height(4.dp))
                Text("زاد المسلم", style = TextStyle(fontFamily = ruqaa, fontSize = 24.sp, color = p.ink))
            }
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2f; val cy = 150f
                drawCircle(p.g3.copy(alpha = 0.55f), 88f, Offset(cx, cy), style = Stroke(1.2f * density))
                drawCircle(p.g3.copy(alpha = 0.30f), 80f, Offset(cx, cy), style = Stroke(0.7f * density))
                for (i in 0 until 12) {
                    val a = Math.toRadians(-90.0 + i * 30.0)
                    rosette(p.g3.copy(alpha = 0.55f), cx + 84f * Math.cos(a).toFloat(), cy + 84f * Math.sin(a).toFloat(), 3.4f, 6)
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 108.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("الصلاة القادمة", style = TextStyle(fontFamily = amiri, fontSize = 9.sp, color = p.soft))
                Text(
                    if (state.failed) "غير متاحة الآن" else state.names[state.nextIdx],
                    style = TextStyle(fontFamily = ruqaa, fontSize = 34.sp, color = p.g1, lineHeight = 44.sp),
                )
                Text(
                    if (state.failed) "" else state.times[state.nextIdx],
                    style = TextStyle(fontFamily = amiriB, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.ink),
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            if (state.failed) "" else "باقي ${arDigits("${state.remainingMin / 60}")} س ${arDigits("${state.remainingMin % 60}")} د",
            style = TextStyle(fontFamily = amiri, fontSize = 15.sp, color = p.g1),
            modifier = Modifier.testTag("home_remaining"),
        )
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth().padding(horizontal = 26.dp).height(4.dp)) {
            drawRoundRect(p.g3.copy(alpha = 0.30f), Offset(0f, 0f), Size(size.width, size.height), androidx.compose.ui.geometry.CornerRadius(2f))
            drawRoundRect(p.g1, Offset(0f, 0f), Size(size.width * state.frac, size.height), androidx.compose.ui.geometry.CornerRadius(2f))
        }
        Spacer(Modifier.height(8.dp))

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp).testTag("home_times"),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            for (i in 0 until 6) {
                val on = i == state.nextIdx
                Column(
                    Modifier
                        .background(if (on) p.hi else Color.Transparent, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .padding(horizontal = 5.dp, vertical = 5.dp)
                        .semantics { contentDescription = "${state.names[i]} ${state.times[i]}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(state.names[i], style = TextStyle(fontFamily = amiri, fontSize = 9.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        color = if (on) p.ink else p.soft))
                    Text(state.times[i], style = TextStyle(fontFamily = amiriB, fontSize = 13.sp,
                        fontWeight = FontWeight.Bold, color = if (on) p.g1 else p.ink))
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(
                Triple("الأذكار", "hisn", "حصن المسلم"),
                Triple("القبلة", "prayer", "المواقيت والقبلة"),
                Triple("المصحف", "quran", "المصحف"),
            ).forEach { (label, id, desc) ->
                Column(
                    Modifier
                        .testTag("home_$id")
                        .width(96.dp).height(78.dp)
                        .background(p.card, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                        .clickable { onOpen(id) }
                        .semantics { contentDescription = desc }
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(label, style = TextStyle(fontFamily = amiri, fontSize = 12.sp, color = p.ink))
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        if (state.place.isNotEmpty()) {
            Text(state.place, style = TextStyle(fontFamily = ruqaa, fontSize = 15.sp, color = p.g1),
                modifier = Modifier.testTag("home_place"))
            Spacer(Modifier.height(2.dp))
        }
        if (state.dateLine.isNotEmpty()) {
            Text(state.dateLine, style = TextStyle(fontFamily = amiri, fontSize = 9.sp, color = p.soft, textAlign = TextAlign.Center),
                modifier = Modifier.padding(horizontal = 14.dp).testTag("home_date"))
        }
    }
}
