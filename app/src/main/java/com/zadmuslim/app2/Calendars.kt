/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDirection
import zadcore.Coptic
import zadcore.EgyptHolidays
import zadcore.DataJs
import zadcore.Hijri
import zadcore.Jx
import java.time.LocalDate

/**
 * Item 13: the four calendars on one screen — Hijri from the Umm al-Qura table, Gregorian, Coptic, and the
 * ancient Egyptian year shown by its seasons — then the official holidays, which the app already carries
 * in data/events.js with their source and reading date.
 */

/** أرقام عربية-هندية: أي رقم في الشاشة يظهر ٠١٢٣٤٥٦٧٨٩ مش 0123456789. */
private fun arDigits(s: String): String = buildString {
    for (ch in s) append(if (ch in '0'..'9') ('\u0660' + (ch - '0')) else ch)
}

object Calendars {
    class Holiday(val name: String, val date: LocalDate, val days: Long, val source: String = "")

    /**
     * إزاحة الهجري عن جدول أم القرى، من −٢ لـ+٢ يوم، والافتراضية **صفر** — مقيسة على الجدول نفسه
     * (HijriOffsetTest):
     *  · ١٦ يونيو ٢٠٢٦ = ١ محرم ١٤٤٨ (بيان دار الإفتاء ١٥ يونيو ٢٠٢٦) ← الجدول بلا إزاحة ✓
     *  · ٢٠ مارس ٢٠٢٦ = ١ شوال ١٤٤٧ (بيان ١٩ مارس) ✓ · ٢٦ مايو = ٩ ذي الحجة و٢٧ مايو = ١٠ (بيان ١٧ مايو) ✓
     *  · ٢٦ يونيو ٢٠٢٥ = ١ محرم ١٤٤٧ ✓ · ٤ سبتمبر ٢٠٢٥ = ١٢ ربيع الأول ١٤٤٧ ✓
     * اللي كان بيخلّي الافتراضي −٢ هو يوم **الإجازة** المعلن (الخميس ١٨ يونيو) بدل أول الشهر: الحكومة بتأجّل
     * الإجازة أيامًا، وده مش تاريخ الشهر نفسه. الإزاحة اليدوية فضلت لأن الجدول يطلع يوم قبل أو بعد في شهور
     * مش مرساة، زي الفطر ١٤٤٦ (الإعلان ٣١ مارس ٢٠٢٥ والجدول ١ شوال = ٣٠ مارس).
     * التقويم الهجري هنا للعرض فقط؛ العطلات الرسمية بتيجى من جدول معلن بالتاريخ الميلادي، مش محسوبة من الهجري.
     */
    object HijriOffset {
        const val MIN = -2
        const val MAX = 2
        const val DEFAULT = 0
        fun clamp(v: Int): Int = v.coerceIn(MIN, MAX)
    }


    /**
     * تصحيح اليوم الميلادي (−٢..+٢) — أمر محمد ٤ ديسمبر ٢٠٢٦ (١٠:٣٧ م): «لو شهر جه ناقص أو شهر جه زايد
     * في الأشهر الميلادية». منفصل عن [HijriOffset] عن قصد: تصحيح الميلادي ما بيحرّكش الهجري والعكس،
     * والاتنين بيتطبقوا على التاريخ المعروض بس — مفيش حساب فلكى بيتغيّر.
     */
    object GregorianOffset {
        const val MIN = -2
        const val MAX = 2
        const val DEFAULT = 0
        fun clamp(v: Int): Int = v.coerceIn(MIN, MAX)
    }

    /** One Gregorian-fixed holiday entry: [month, day, name, type, source]. */
    fun fixed(v: Any?): List<Triple<Int, Int, String>> {
        val out = ArrayList<Triple<Int, Int, String>>()
        val list = Jx.list(v) ?: return out
        for (e in list) {
            val row = Jx.list(e) ?: continue
            val m = Jx.num(row.getOrNull(0)) ?: continue
            val d = Jx.num(row.getOrNull(1)) ?: continue
            val name = Jx.str(row.getOrNull(2)) ?: continue
            val src = Jx.str(row.getOrNull(4)) ?: ""
            if (src != "pres") continue
            out.add(Triple(m, d, name))
        }
        return out
    }

    /** The file carries its sources in /* */ notes; the parser reads plain literals, so the notes come out first. */
    fun stripComments(js: String): String {
        val out = StringBuilder(js.length)
        var i = 0
        while (i < js.length) {
            if (js[i] == '/' && i + 1 < js.length && js[i + 1] == '*') {
                val end = js.indexOf("*/", i + 2)
                i = if (end < 0) js.length else end + 2
            } else { out.append(js[i]); i++ }
        }
        return out.toString()
    }

    /** Any fixed-date list: [month, day, name, type, source]. The source is carried, never used to drop a row. */
    fun rowsOf(v: Any?): List<Triple<Int, Int, String>> {
        val out = ArrayList<Triple<Int, Int, String>>()
        val list = Jx.list(v) ?: return out
        for (e in list) {
            val row = Jx.list(e) ?: continue
            val m = Jx.num(row.getOrNull(0)) ?: continue
            val d = Jx.num(row.getOrNull(1)) ?: continue
            val name = Jx.str(row.getOrNull(2)) ?: continue
            out.add(Triple(m, d, name))
        }
        return out
    }

    /** هجري -> ميلادي: مجموع أطوال الشهور قبل (hy, hm) من الجدول نفسه، ثم يوم الشهر.
     *  الجدول مالوش معكوس، فالحساب من أطوال الشهور هو العكس الصحيح. وبعد الحساب بنتأكد بـg2h إن نفس
     *  اليوم بيرجع لنفس (hy, hm, hd): لو الجدول مش متسق نرجع null، مش تاريخ غلط. */
    fun h2g(t: Hijri.Table, hy: Int, hm: Int, hd: Int): LocalDate? {
        val idx = (hy - t.baseYear) * 12 + (hm - 1)
        if (idx < 0 || idx >= t.months.size) return null
        if (hd < 1 || hd > t.months[idx]) return null
        var days = 0L
        for (i in 0 until idx) days += t.months[i]
        val d = LocalDate.ofEpochDay(t.anchor / 86400000L + days + (hd - 1))
        val back = Hijri.g2h(t, d.year, d.monthValue, d.dayOfMonth)
        return if (back != null && back[0] == hy && back[1] == hm && back[2] == hd) d else null
    }

    /** The next few holidays after [today], soonest first — from all three fixed-date lists the file carries.
     *  عيب مقيس 2026-12-06: الدالة كانت بتقرا المفتاح "g" بس، فالأعياد الهجرية (١١ بندًا) والقبطية (بند)
     *  مكانت بتظهر أبدًا، مع إن الملف فيه مصدرها كله. الميلادي فضل زي ما هو (الرسمي فقط، src=pres). */
    /** عطلة معلنة واحدة: [شهر، يوم، الاسم] بالتاريخ الميلادي كما أُعلنت. */
    class Declared(val year: Int, val days: List<Triple<Int, Int, String>>, val announced: String?)

    /**
     * العطلات المعلنة لسنة معيّنة من `holidays_declared.js`. السنة اللي ما أعلنتش بترجع [announced] = null
     * وقائمة فاضية — ممنوع تُحسب من الهجري أو من أي تقويم تانى.
     */
    fun declared(js: String, year: Int): Declared {
        val root = try { Jx.map(DataJs.parse(stripComments(js), "holidaysDeclared")) } catch (e: Exception) {
            Faults.bad("cal.declared", Faults.MSG_CAL, e); return Declared(year, emptyList(), null)
        } ?: return Declared(year, emptyList(), null)
        val years = Jx.map(root["years"]) ?: return Declared(year, emptyList(), null)
        val y = Jx.map(years[year.toString()]) ?: return Declared(year, emptyList(), null)
        val announced = Jx.str(y["announced"])
        val out = ArrayList<Triple<Int, Int, String>>()
        for (e in Jx.list(y["days"]) ?: emptyList<Any?>()) {
            val row = Jx.list(e) ?: continue
            val m = Jx.num(row.getOrNull(0)) ?: continue
            val d = Jx.num(row.getOrNull(1)) ?: continue
            val name = Jx.str(row.getOrNull(2)) ?: continue
            out.add(Triple(m, d, name))
        }
        return Declared(year, out, announced)
    }

    /**
     * العطلات القادمة من الجدول **المعلن** بالتاريخ الميلادي. السنة اللي ما أعلنتش بتتخطى (مفيش حساب).
     * ده المسار اللي الشاشة بتقراه؛ [upcoming] القديم فضل للتوافق مع `events.js`.
     */
    /**
     * 2026-12-11 (قرار): العطلات الثابتة من نص القانون — المسار البديل لما الجدول المعلن يغيب.
     *
     * الأصل `holidays_declared.js` لما مايكونش في الشجرة كانت الشاشة بتطلع بقسم فاضٍ تمامًا، وده اللي
     * بيتقرأ «شاشة ناقصة محتوى». البديل هنا **التواريخ الثابتة المكتوبة في القانون** فقط
     * (`EgyptHolidays.FIXED` — قانون العمل ١٤/٢٠٢٥ وقرار وزير العمل ٢٩٤/٢٠٢٥)، ومش أي حساب تقويمي:
     * الأعياد المتحركة (شم النسيم/القيامة) لسه ممنوعة تتحسب هنا لأن قواعد الملف بتقول «ممنوع تُحسب من
     * الهجري أو من أي تقويم تانى» — دي تفضل من الجدول المعلن بس.
     *
     * كل صف بيتعلّم [Holiday.source] = "law" عشان الشاشة تقدر تقول مصدره، والرجوع للبديل بيتسجل — ممنوع
     * يبقى صامت.
     */
    fun computedFixed(today: LocalDate, count: Int): List<Holiday> {
        val out = ArrayList<Holiday>()
        for (y in intArrayOf(today.year, today.year + 1)) {
            for ((date, f) in EgyptHolidays.fixedOf(y)) {
                if (date.isBefore(today)) continue
                out.add(Holiday(f.name, date, date.toEpochDay() - today.toEpochDay(), "law"))
            }
        }
        out.sortBy { it.days }
        return out.take(count)
    }

    fun upcomingDeclared(js: String, today: LocalDate, count: Int): List<Holiday> {
        val out = ArrayList<Holiday>()
        var fellBack = false
        for (y in intArrayOf(today.year, today.year + 1)) {
            val d = declared(js, y)
            if (d.announced == null) {
                // مفيش جدول معلن للسنة دي: بنكمّل من التواريخ الثابتة في القانون بدل قسم فاضي.
                fellBack = true
                out.addAll(computedFixed(today, count + out.size).filter { it.date.year == y })
                continue
            }
            for (t in d.days) {
                val date = try { LocalDate.of(y, t.first, t.second) } catch (e: Exception) { continue }
                if (date.isBefore(today)) continue
                out.add(Holiday(t.third, date, date.toEpochDay() - today.toEpochDay()))
            }
        }
        if (fellBack) ErrLog.log("CAL", "no declared holidays table — using the fixed statutory dates (EgyptHolidays)")
        out.sortBy { it.days }
        return out.take(count)
    }

    /** The next few official holidays after [today], soonest first. */
    fun upcoming(js: String, today: LocalDate, count: Int, hijriTable: Hijri.Table? = null): List<Holiday> {
        val root = try { Jx.map(DataJs.parse(stripComments(js), "events")) } catch (e: Exception) { Faults.bad("cal.upcoming", Faults.MSG_CAL, e); return emptyList() }
        val out = ArrayList<Holiday>()
        for (t in fixed(root?.get("g"))) {
            var y = today.year
            var d = LocalDate.of(y, t.first, t.second)
            if (d.isBefore(today)) { y += 1; d = LocalDate.of(y, t.first, t.second) }
            out.add(Holiday(t.third, d, d.toEpochDay() - today.toEpochDay(), "pres"))
        }
        val copYear = Coptic.fromGregorian(today)[0]
        for (t in rowsOf(root?.get("c"))) {
            for (y in intArrayOf(copYear, copYear + 1)) {
                val d = Coptic.toGregorian(y, t.first, t.second)
                if (!d.isBefore(today)) out.add(Holiday(t.third, d, d.toEpochDay() - today.toEpochDay(), "coptic"))
            }
        }
        val tbl = hijriTable ?: try { Hijri.table(DataJs.parse(Assets.hijri, "umalqura")) } catch (e: Exception) { Faults.bad("cal.h2g", Faults.MSG_CAL, e); null }
        if (tbl != null) {
            val hy = Hijri.g2h(tbl, today.year, today.monthValue, today.dayOfMonth)?.get(0) ?: 0
            if (hy > 0) for (t in rowsOf(root?.get("h"))) {
                for (y in intArrayOf(hy, hy + 1)) {
                    val d = h2g(tbl, y, t.first, t.second) ?: continue
                    if (!d.isBefore(today)) out.add(Holiday(t.third, d, d.toEpochDay() - today.toEpochDay(), "hijri"))
                }
            }
        }
        out.sortBy { it.days }
        return out.distinctBy { it.name to it.date }.take(count)
    }

    fun hijriLabel(js: String, d: LocalDate, offset: Int = HijriOffset.DEFAULT): String {
        val t = try { Hijri.table(DataJs.parse(js, "umalqura")) } catch (e: Exception) { Faults.bad("cal.hijriLabel", Faults.MSG_CAL, e); return "" }
        // الإزاحة على التاريخ نفسه قبل التحويل: إعلان دار الإفتاء بيسبق جدول أم القرى بيومين.
        val s = d.plusDays(HijriOffset.clamp(offset).toLong())
        val h = Hijri.g2h(t, s.year, s.monthValue, s.dayOfMonth) ?: return ""
        return "${h[2]}/${h[1]}/${h[0]} هـ"
    }
}

@Composable
fun CalendarsScreen(tag: String = "calendars", today: LocalDate = AppClock.gregorianToday()) {
    val d = ZadIdentity.current
    val p = zadPalette(d)

    val cop = Coptic.fromGregorian(today)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val hij = remember { Faults.quiet { Calendars.hijriLabel(Assets.hijri, today, CalSettings.get(ctx)) } }
    // قرار المستخدم: العطلات من الجدول المعلن بالتاريخ الميلادي، مش محسوبة من الهجري.
    val hol = remember { Faults.quiet { Calendars.upcomingDeclared(Assets.holidays, today, 5) } }
    LazyColumn(Modifier.fillMaxSize().testTag(tag)) {
        item(key = "today") {
            Column {
                Text("اليوم", style = ZadStyle(ZadIdentity.Role.TITLE, d), modifier = Modifier.testTag("${tag}_head"))
                ListItem(headlineContent = { Text("ميلادي") }, supportingContent = { Text(arDigits("${today.dayOfMonth}/${today.monthValue}/${today.year}")) }, modifier = Modifier.testTag("${tag}_g"))
                ListItem(headlineContent = { Text("هجري") }, supportingContent = { Text(hij) }, modifier = Modifier.testTag("${tag}_h"))
                // مصدر التقويم مكتوب صريح، ممنوع يبان كأنه أم القرى لوحده أو كأنه إعلان رسمي.
                Text("هجري — جدول أم القرى، الإزاحة عن إعلان دار الإفتاء المصرية: ${arDigits(CalSettings.get(ctx).toString())} يوم",
                    style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                    modifier = Modifier.testTag("${tag}_hsrc"))
                // تعديل يدوي محفوظ (مش تصحيح تلقائي): كل تصحيح على حدة، والفارق الزمني على حدة.
                Text("تعديل يدوي — الميلادي: ${AppClock.dayLabel(CalSettings.getGregorian(ctx))} · الهجري: ${AppClock.dayLabel(CalSettings.get(ctx))} · الساعة: ${AppClock.label(AppClock.get(ctx))}",
                    style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                    modifier = Modifier.testTag("${tag}_manual"))
                ListItem(headlineContent = { Text("قبطي") }, supportingContent = { Text(arDigits("${cop[2]} ${Coptic.monthName(cop[1])} ${cop[0]}")) }, modifier = Modifier.testTag("${tag}_c"))
                val egy = zadcore.Egyptian.fromGregorian(today)
                ListItem(headlineContent = { Text("مصري قديم") },
                    supportingContent = { Text(arDigits("${zadcore.Egyptian.season(egy[1])} · ${zadcore.Egyptian.monthName(egy[1])} ${egy[2]} · سنة ${egy[0]}")) },
                    modifier = Modifier.testTag("${tag}_e"))
                // الهيروغليفي: اليوم ثم رقم الشهر ثم السنة بالعلامات (مش أسماء شهور — مفيش تهجئة موثّقة عندنا).
                // اتجاه النص LTR صريح: العلامات كلها LTR، وسطر عربي RTL كان هيقلب ترتيب الأرقام.
                Text(
                    text = Hieroglyphs.date(egy[2], egy[1], egy[0]),
                    style = ZadStyle(ZadIdentity.Role.TITLE, d).copy(textDirection = TextDirection.Ltr),
                    fontFamily = AppFont.familyOf(ctx, AppFont.Face.HIERO, false),
                    modifier = Modifier.testTag("${tag}_hiero"),
                )
            }
        }
        // 2026-12-13 (توصيل): «دفتر المناسبات» كان بيتخزن ومحدش بيقراه — أقرب مناسبة منه تظهر هنا.
        // remember لازم يكون جوه item: الـLazyListScope مش @Composable (كان بيمنع الكومبايل).
        item(key = "dates") {
            val occasion = remember { UserDataDigest.nextUpcoming("dates", today.toEpochDay()) }
            if (occasion != null) Column(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(3)))) {
                Text(
                    "أقرب مناسبة في دفترك",
                    style = ZadStyle(ZadIdentity.Role.TITLE, d),
                    modifier = Modifier.testTag("${tag}_dates_h"),
                )
                ListItem(
                    headlineContent = { Text(occasion.title) },
                    supportingContent = { Text(arDigits("بعد " + (occasion.day - today.toEpochDay()) + " يوم")) },
                    modifier = Modifier.testTag("${tag}_dates_next"),
                )
            }
        }
        // 2026-12-13 (توصيل): «المناسبات الهجرية» كانت بتتخزن ومحدش بيقراها — العدد يظهر جنب التقويم.
        item(key = "countdown") {
            val occasions = remember { UserDataDigest.count("b20Countdown") }
            Text(
                "مناسبات هجرية مسجّلة: " + arDigits(occasions.toString()),
                style = ZadStyle(ZadIdentity.Role.CAPTION, d),
                modifier = Modifier.padding(horizontal = dpx(ZadIdentity.space(4)), vertical = dpx(ZadIdentity.space(2)))
                    .testTag("${tag}_countdown"),
            )
        }
        item(key = "grid") {
            Column(Modifier.fillMaxWidth().padding(top = dpx(ZadIdentity.space(3)))) {
                Text(arDigits("شهر ${today.monthValue} / ${today.year}"), style = ZadStyle(ZadIdentity.Role.TITLE, d), modifier = Modifier.testTag("${tag}_gridh"))
                MonthGrid(tag = "${tag}_grid", today = today)
            }
        }
        item(key = "holh") { Text("العطلات الرسمية القادمة", style = ZadStyle(ZadIdentity.Role.TITLE, d), modifier = Modifier.testTag("${tag}_holh")) }
        // المفتاح لازم يكون فريد: عيد الفطر والأضحى بيتكرروا ٥ أيام بنفس الاسم، والمفتاح بالاسم لوحده كان بيوقّع
        // LazyColumn بـ IllegalArgumentException عند أول قائمة فيها عيد متكرر.
        items(hol.size, key = { "h" + hol[it].date + "_" + it }) { i ->
            val x = hol[i]
            ListItem(headlineContent = { Text(x.name) },
                supportingContent = { Text(arDigits("${x.date.dayOfMonth}/${x.date.monthValue}/${x.date.year} · بعد ${x.days} يوم")) },
                modifier = Modifier.testTag("${tag}_hol_$i"))
        }
    }
}
