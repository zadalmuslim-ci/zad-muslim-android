/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import android.content.Context
import androidx.compose.runtime.Composable
import java.util.Calendar

/**
 * «الوقت هو الواجهة» — أذكار وقت الصلاة.
 *
 * الفكرة: المستخدم بيفتح التطبيق وقت الظهر فيلاقي لوح «وقت الظهر — أذكار…» بضغطة واحدة، بدل ما يدوّر
 * في قايمة. **مفيش فتح غصب**: اللوح إشارة، والقرار للمستخدم.
 *
 * المصدر: `adhkar_hisn61.json` المشحون (بابان: أذكار الصباح · أذكار المساء). **صفر نص جديد**،
 * وصفر صلاحية، وأوفلاين.
 *
 * **الباب المستهدف:** «أذكار بعد السلام من الصلاة المكتوبة» — باب واحد صحيح للصلوات الخمس كلها.
 * حصن المسلم مالوش باب مخصّص للظهر ولا للعصر، فمفيش توزيع على الصباح/المساء: الصباح والمساء
 * فاضلين في مكانهم المعتاد، واللوح بيشاور على باب «بعد السلام» بس.
 *
 * **الباب بالاسم مش بالرقم:** ترتيب الأبواب بيتغيّر لما المحتوى يكبر (١٣٥ بابًا في الأصل مقابل
 * ٣ معروضة)، فالفهرس بيتحسب وقت الضغط من قايمة الأبواب نفسها. ولو الباب مش مشحون في النسخة دي،
 * اللوح بيقول «الأذكار» وبيفتح أول باب — مش بيدّعي بابًا مش موجود.
 */
object PrayerAdhkar {

    /** وقت الصلاة الحالي: مفتاحه، اسمه العربي، وفهرس الباب في الأصل (-1 = مفيش باب مخصّص). */
    class Window(val key: String, val label: String, val chapterIndex: Int, val chapterName: String?)

    /** أسماء المواقيت الخمسة بترتيب اليوم — الشروق مش وقت صلاة. */
    private val ORDER = listOf(
        "fajr" to "الفجر", "dhuhr" to "الظهر", "asr" to "العصر",
        "maghrib" to "المغرب", "isha" to "العشاء",
    )

    /** باب «أذكار بعد السلام من الصلاة المكتوبة» — صحيح للصلوات الخمس كلها. */
    const val CHAPTER: String = "أذكار بعد السلام من الصلاة المكتوبة"

    /**
     * فهرس الباب في القايمة المشحونة، بالاسم. `-1` = الباب مش موجود في النسخة دي.
     * بيتحسب وقت الاستخدام، فترتيب الأبواب يقدر يتغيّر من غير ما الشاشة تكدب.
     */
    fun indexOfChapter(name: String = CHAPTER): Int = Guard.safe("adhkar-chapter", -1) {
        AdhkarData.chapters(AdhkarHost.items()).indexOfFirst { it.first == name }
    }

    private fun dayStart(ctx: Context): Long = Calendar.getInstance().apply {
        timeInMillis = AppClock.nowMillis(ctx)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /**
     * الوقت الحالي = **آخر** صلاة دخل وقتها (مش القادمة). بعد العشاء لحد فجر بكرة بيرجع العشاء،
     * عشان اللوح يفضل صح طول الليل.
     */
    fun now(ctx: Context): Window? {
        val s = PrayerSettings.load(ctx)
        val now = AppClock.nowMillis(ctx)
        var bestKey: String? = null
        var bestAt = Long.MIN_VALUE
        for (shift in longArrayOf(-86_400_000L, 0L)) {
            val dayStart = dayStart(ctx) + shift
            val t = Guard.safe("adhkar-window", emptyMap<String, Long>()) { PrayerAlarms.displayFor(dayStart, s) }
            for ((k, label) in ORDER) {
                val at = t[k] ?: continue
                if (at <= now && at > bestAt) { bestAt = at; bestKey = k }
            }
        }
        val key = bestKey ?: return null
        val label = ORDER.first { it.first == key }.second
        val idx = indexOfChapter()
        return Window(key, label, idx, if (idx >= 0) CHAPTER else null)
    }
}

/**
 * لوح الرئيسية: «وقت الظهر — أذكار المساء». صف واحد بـ[ZadRow] — نفس هدف اللمس ٤٨ والاهتزاز
 * والمويجة بتاعة كل صف في التطبيق، مش نسخة تانية.
 */
@Composable
fun PrayerAdhkarItem(w: PrayerAdhkar.Window, onOpen: () -> Unit) {
    val d = ZadIdentity.current
    val p = SkinC.skinCPalette(Theme22Material.active().mode == "dark")
    ZadCard(d, p) {
        ZadRow(
            d = d,
            p = p,
            icon = ZadIcons.section("adhkar") ?: ZadIcons.BOOK,
            title = "وقت " + w.label + " — " + (w.chapterName ?: "الأذكار"),
            sub = "أذكار الوقت ده، ضغطة واحدة",
            tag = "home_prayer_adhkar",
            onClick = onOpen,
            showDivider = false,
        )
    }
}
