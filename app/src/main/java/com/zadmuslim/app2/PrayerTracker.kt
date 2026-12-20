/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import java.time.LocalDate
import java.time.YearMonth

/**
 * تتبّع الصلاة — **محلي بالكامل**: صفر شبكة، صفر حساب، صفر رفع.
 *
 * السجل بيتكتب في نفس المخزن المشفّر اللي التطبيق بيستخدمه ([CryptoStore]) بمفتاح لكل يوم
 * (`ptrack_YYYY-MM-DD`)، والقيمة خمس خانات «٠/١» بترتيب [Prayer]. يوم واحد = قراءة واحدة، فالأسبوع
 * ٧ قراءات والشهر ٣١ — مفيش فهرس بيتضخّم ومفيش ملف بيتلمس مع كل ضغطة.
 *
 * **ليه خانات مش عدّاد:** الصلاة إمّا اتصلّت أو لسه، فالحالة خمس بتات. الضغطة بتقلب البتة (تسجيل
 * وإلغاء)، والحالة ظاهرة من غير ما الشاشة تحسب حاجة.
 *
 * **التصدير للنسخة الاحتياطية:** [export] بيرجّع نص واحد `day:mask;day:mask;…` — بيتحط في الباك أب
 * المشفّر الموجود زي ما هو، و[import] بيرجّعه ويرجّع عدد الأيام اللي اتقرت.
 */
object PrayerTracker {

    enum class Prayer(val id: String, val label: String) {
        FAJR("fajr", "الفجر"),
        DHUHR("dhuhr", "الظهر"),
        ASR("asr", "العصر"),
        MAGHRIB("maghrib", "المغرب"),
        ISHA("isha", "العشاء"),
    }

    /** خمس بتات بترتيب [Prayer] — «10100» يعني الفجر والعصر. */
    const val DAYS_KEPT = 400

    /** معرّف نصّي → الصلاة، أو `null` لمعرّف مش معروف (مفيش استثناء). */
    fun byId(id: String): Prayer? = Prayer.values().firstOrNull { it.id == id }

    fun dayKey(d: LocalDate): String = d.toString()

    fun today(): String = dayKey(LocalDate.now())

    private fun key(day: String) = "ptrack_" + day

    /** حالة يوم كامل: ٥ خانات، أي قيمة تالفة بترجع أصفار. */
    fun read(day: String): IntArray {
        val out = IntArray(Prayer.values().size)
        val raw = Guard.safe("ptrack-read", null as ByteArray?) { CryptoStore.read(key(day)) } ?: return out
        val s = String(raw)
        for (i in out.indices) out[i] = if (i < s.length && s[i] == '1') 1 else 0
        return out
    }

    fun isDone(day: String, p: Prayer): Boolean = read(day)[p.ordinal] == 1

    /** `true` = الماسك على القرص. */
    private fun write(day: String, mask: IntArray): Boolean {
        val s = mask.joinToString("") { if (it == 1) "1" else "0" }
        return Guard.safe("ptrack-write", false) { CryptoStore.writeNow(key(day), s.toByteArray()) }
    }

    /** الضغطة الواحدة: بتقلب الحالة وترجّع الجديدة. الكتابة متزامنة قبل الرجوع. */
    fun toggle(day: String, p: Prayer): Boolean = toggleAttempt(day, p).value

    /**
     * نفس [toggle] بس بتقول كمان إذا كانت الكتابة نجحت (`ok`).
     * 2026-12-13: الشاشة كانت بتعرض «اتصلّت» على ضغطة ما اتحفظتش — القيمة على الشاشة مش دليل.
     * اللي بيقرا `ok` يعرض الحالة المحفوظة فعلًا ويقول للمستخدم لو الحفظ فشل.
     */
    fun toggleAttempt(day: String, p: Prayer): Guard.Attempt<Boolean> {
        val mask = read(day)
        mask[p.ordinal] = if (mask[p.ordinal] == 1) 0 else 1
        val ok = write(day, mask)
        return Guard.Attempt(mask[p.ordinal] == 1, ok)
    }

    /** `true` = الحالة على القرص. (قبل 2026-12-13 كانت بترجع الحالة المطلوبة، والكتابة ترمي نتيجتها.) */
    fun set(day: String, p: Prayer, on: Boolean): Boolean {
        val mask = read(day)
        mask[p.ordinal] = if (on) 1 else 0
        return write(day, mask)
    }
    /** الأسبوع: ٧ أيام تنتهي بـ[lastDay] (اليوم أولًا في الترتيب). */
    fun week(lastDay: LocalDate = LocalDate.now()): List<Pair<String, IntArray>> =
        (0 until 7).map { back ->
            val d = lastDay.minusDays(back.toLong())
            dayKey(d) to read(dayKey(d))
        }

    /** إحصاء الشهر: عدد كل صلاة في الشهر ده. */
    fun monthCounts(ym: YearMonth = YearMonth.now()): IntArray {
        val out = IntArray(Prayer.values().size)
        for (d in 1..ym.lengthOfMonth()) {
            val mask = read(dayKey(ym.atDay(d)))
            for (i in out.indices) out[i] += mask[i]
        }
        return out
    }

    /** عدد الصلوات المسجّلة في يوم واحد (٠..٥). */
    fun doneCount(day: String): Int = read(day).count { it == 1 }

    /** نص واحد للنسخة الاحتياطية: `day:mask;day:mask;…` — مفيش أي بيانات تانية. */
    fun export(days: List<String>): String = days.joinToString(";") { d -> d + ":" + read(d).joinToString("") }

    /** استرجاع: بيرجّع عدد الأيام اللي اتقرت. اليوم اللي مفيش فيه تسجيل بيتمسح بدل ما يتكتب أصفار. */
    fun import(text: String): Int {
        var n = 0
        for (part in text.split(";")) {
            val i = part.indexOf(':')
            if (i <= 0) continue
            val day = part.substring(0, i).trim()
            val mask = part.substring(i + 1).trim()
            if (day.isEmpty() || mask.length != Prayer.values().size) continue
            val arr = IntArray(Prayer.values().size) { k -> if (mask[k] == '1') 1 else 0 }
            if (arr.any { it == 1 }) {
                // 2026-12-13: اليوم اللي ما اتحفظش ما بيتعدّش «اتقرا» — الرقم اللي بيرجع للمستخدم
                // هو عدد الأيام اللي على القرص فعلًا.
                if (write(day, arr)) n++
            }
        }
        return n
    }

    /** الأيام اللي فيها تسجيل واحد على الأقل — دي اللي بتتصدّر. */
    fun loggedDays(from: LocalDate = LocalDate.now().minusDays(DAYS_KEPT.toLong()), to: LocalDate = LocalDate.now()): List<String> {
        val out = ArrayList<String>()
        var d = from
        while (!d.isAfter(to)) {
            if (doneCount(dayKey(d)) > 0) out.add(dayKey(d))
            d = d.plusDays(1)
        }
        return out
    }
}
