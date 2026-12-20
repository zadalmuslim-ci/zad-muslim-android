/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import zadcore.Coptic
import zadcore.DataJs
import zadcore.Egyptian
import zadcore.Hijri
import java.time.DayOfWeek
import java.time.LocalDate

/** أرقام عربية-هندية: كل نص ظاهر في الشاشة عربي، فالأرقام اللاتينية ممنوعة فيه. الوسوم (testTag) بتفضل لاتينية. */
private fun arDigits(s: String): String {
    val sb = StringBuilder(s.length)
    for (ch in s) sb.append(if (ch in '0'..'9') ('\u0660' + (ch - '0')) else ch)
    return sb.toString()
}

private fun arNum(n: Int): String = arDigits(n.toString())

/** أسماء الشهور الميلادية بالعُرف المصري. */
private val AR_MONTHS: List<String> = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر",
)

/**
 * شبكة الشهر ٧×٦: خلية اليوم فيها أربع أرقام — الميلادي والهجري والقبطي والمصري القديم —
 * والعطلة المعلنة معلّمة بلون، والمحاق والبدر محسوبين (MoonPhases، مش من جدول).
 *
 * الأسبوع يبدأ السبت (عُرف مصر) والعمود = (رقم اليوم في جافا + ١) % ٧.
 * الهجري بيتحوّل من جدول أم القرى بنفس إزاحة الشاشة (CalSettings)، والعطلة من الجدول **المعلن** بالميلادي.
 */
object MonthGridData {

    /** خلية يوم: أربع أرقام + اسم العطلة (لو فيه) + طور القمر (لو فيه). */
    class Cell(
        val date: LocalDate,
        val hijriDay: String,
        val copticDay: String,
        val egyDay: String,
        val holiday: String?,
        val moon: MoonPhases.Mark?,
    )

    val WEEK: List<String> = listOf("سبت", "أحد", "اثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة")

    /** عمود اليوم: السبت = ٠ … الجمعة = ٦. */
    fun column(d: LocalDate): Int = (d.dayOfWeek.value + 1) % 7

    /**
     * ٤٢ خلية (٧×٦) للشهر المطلوب، والفاضي null.
     * [hijri] ممكن يكون null لو الجدول ما اتقراش؛ الخلية بتتعرض بأرقام أقل مش بتختفي.
     */
    fun cells(
        year: Int,
        month: Int,
        hijri: Hijri.Table?,
        holidaysJs: String,
        hijriOffset: Int,
    ): List<Cell?> {
        val first = LocalDate.of(year, month, 1)
        val len = first.lengthOfMonth()
        val out = ArrayList<Cell?>(42)
        for (i in 0 until column(first)) out.add(null)
        val declared = Calendars.declared(holidaysJs, year)
        val hol = HashMap<Int, String>()
        for (t in declared.days) if (t.first == month) hol[t.second] = t.third
        val moons = MoonPhases.marks(year, month)
        for (d in 1..len) {
            val date = LocalDate.of(year, month, d)
            val h = hijri?.let {
                val s = date.plusDays(Calendars.HijriOffset.clamp(hijriOffset).toLong())
                Hijri.g2h(it, s.year, s.monthValue, s.dayOfMonth)
            }
            val c = Coptic.fromGregorian(date)
            val e = Egyptian.fromGregorian(date)
            out.add(
                Cell(
                    date = date,
                    hijriDay = if (h != null) arDigits(h[2].toString()) else "",
                    copticDay = arDigits(c[2].toString()),
                    egyDay = arDigits(e[2].toString()),
                    holiday = hol[d],
                    moon = moons[d],
                )
            )
        }
        while (out.size < 42) out.add(null)
        return out
    }
}

/** شبكة الشهر على الشاشة: تنقّل بين الشهور (سهمين + الشهر الحالي + اختيار سنة)، ثم المفتاح، ثم أسماء الأيام، ثم ٦ صفوف. */
@Composable
fun MonthGrid(
    tag: String = "monthgrid",
    today: LocalDate = AppClock.gregorianToday(),
    year: Int = today.year,
    month: Int = today.monthValue,
) {
    val ctx = LocalContext.current
    val d = ZadIdentity.current
    val p = zadPalette(d)
    val offset = CalSettings.get(ctx)
    var shownYear by remember { mutableStateOf(year) }
    var shownMonth by remember { mutableStateOf(month) }
    var yearMenu by remember { mutableStateOf(false) }
    val hijri = remember { try { Hijri.table(DataJs.parse(Assets.hijri, "umalqura")) } catch (e: Exception) { Faults.bad("grid.hijri", Faults.MSG_CAL, e); null } }
    val cells = remember(shownYear, shownMonth, hijri, offset) {
        MonthGridData.cells(shownYear, shownMonth, hijri, Assets.holidays, offset)
    }
    val mark = p.primary.copy(alpha = 0.16f)
    Column(Modifier.fillMaxWidth().testTag(tag)) {
        // التنقّل: في RTL أول عنصر في الصف بيقع على اليمين، فالسهم «›» = الشهر اللي فات و«‹» = الجاي.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ZadTextButton(
                onClick = {
                    if (shownMonth == 1) { shownMonth = 12; shownYear = shownYear - 1 } else shownMonth = shownMonth - 1
                },
                modifier = Modifier.testTag(tag + "_prev"),
            ) { Text("›", style = ZadStyle(ZadIdentity.Role.TITLE), maxLines = 1) }
            Text(
                AR_MONTHS.getOrNull(shownMonth - 1)?.let { it + " " + arNum(shownYear) } ?: arNum(shownYear),
                modifier = Modifier.weight(1f).testTag(tag + "_title"),
                style = ZadStyle(ZadIdentity.Role.TITLE),
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            ZadTextButton(
                onClick = {
                    if (shownMonth == 12) { shownMonth = 1; shownYear = shownYear + 1 } else shownMonth = shownMonth + 1
                },
                modifier = Modifier.testTag(tag + "_next"),
            ) { Text("‹", style = ZadStyle(ZadIdentity.Role.TITLE), maxLines = 1) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ZadTextButton(
                onClick = { shownYear = today.year; shownMonth = today.monthValue },
                modifier = Modifier.testTag(tag + "_now"),
            ) { Text("الشهر الحالي", style = ZadStyle(ZadIdentity.Role.LABEL), maxLines = 1) }
            Box {
                ZadTextButton(
                    onClick = { yearMenu = true },
                    modifier = Modifier.testTag(tag + "_year"),
                ) { Text(arNum(shownYear), style = ZadStyle(ZadIdentity.Role.LABEL), maxLines = 1) }
                DropdownMenu(expanded = yearMenu, onDismissRequest = { yearMenu = false }) {
                    for (y in (today.year - 5)..(today.year + 5)) {
                        DropdownMenuItem(
                            text = { Text(arNum(y), modifier = Modifier.testTag(tag + "_y_" + y)) },
                            onClick = { shownYear = y; yearMenu = false },
                        )
                    }
                }
            }
        }
        Text(
            "● بدر · ○ محاق · الخلفية الملوّنة = عطلة رسمية معلنة",
            style = ZadStyle(ZadIdentity.Role.CAPTION),
            modifier = Modifier.testTag(tag + "_legend"),
        )
        Row(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(1)))) {
            for (w in MonthGridData.WEEK) {
                Text(
                    w,
                    modifier = Modifier.weight(1f).testTag(tag + "_w_" + w),
                    style = ZadStyle(ZadIdentity.Role.CAPTION),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
        for (r in 0 until 6) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val cell = cells.getOrNull(r * 7 + c)
                    val isToday = cell != null && cell.date == today
                    val bg = when {
                        cell == null -> Color.Transparent
                        cell.holiday != null -> mark
                        isToday -> p.primary.copy(alpha = 0.14f)
                        else -> Color.Transparent
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .padding(dpx(DesignTokens.HAIRLINE_DP.toFloat()))
                            .height(dpx(ZadIdentity.CAL_CELL_H_DP.toFloat()))
                            .clip(zadShape(d, 8))
                            .background(bg)
                            .testTag(tag + "_" + r + "_" + c),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        if (cell != null) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        arNum(cell.date.dayOfMonth),
                                        style = ZadStyle(ZadIdentity.Role.LABEL),
                                        maxLines = 1,
                                    )
                                    val m = cell.moon
                                    if (m != null) {
                                        Text(
                                            if (m == MoonPhases.Mark.FULL) " ●" else " ○",
                                            style = ZadStyle(ZadIdentity.Role.CAPTION),
                                            maxLines = 1,
                                            modifier = Modifier.testTag(tag + "_moon_" + cell.date.dayOfMonth),
                                        )
                                    }
                                }
                                Text(cell.hijriDay, style = ZadStyle(ZadIdentity.Role.CAPTION), maxLines = 1)
                                Text(cell.copticDay, style = ZadStyle(ZadIdentity.Role.CAPTION), maxLines = 1)
                                Text(cell.egyDay, style = ZadStyle(ZadIdentity.Role.CAPTION), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
