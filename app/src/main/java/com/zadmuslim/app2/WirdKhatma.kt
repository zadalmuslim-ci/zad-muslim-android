/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * خطة الختمة وورد المراجعة — الحساب هنا دوال خالصة (بلا واجهة ولا بيانات)، عشان تتقاس على JVM
 * وتتستخدم من الشاشة على الجهاز بنفس الأرقام.
 *
 * الربط اللي الشاشتين موجودتين عشانه: كل صف بيفتح المصحف على صفحته هو
 * (`Nav.go("mushaf", page)`)، مش على أول المصحف.
 */

/** خطة الختمة: تقسيم [PAGES] صفحة على [DAYS] يومًا، والباقي على أول الأيام — مجموع الأيام = عدد الصفحات بالظبط. */
object KhatmaPlan {
    const val PAGES = 604
    const val DAYS = 30

    fun dayCount(days: Int = DAYS): Int = if (days < 1) 1 else days

    /** صفحات اليوم [day] (١ إلى [days]) كمدى شامل الطرفين. اليوم بره المدى بيتقصّ لأقرب يوم. */
    fun pagesOf(day: Int, days: Int = DAYS, pages: Int = PAGES): IntRange {
        val d = dayCount(days)
        val p = if (pages < 1) PAGES else pages
        val k = day.coerceIn(1, d)
        val base = p / d
        val rem = p % d
        var first = 1
        for (i in 1 until k) first += base + (if (i <= rem) 1 else 0)
        val len = base + (if (k <= rem) 1 else 0)
        return first until (first + len)
    }

    fun firstPageOf(day: Int, days: Int = DAYS, pages: Int = PAGES): Int = pagesOf(day, days, pages).first

}

/**
 * ورد المراجعة: كل يوم بياخد [PER_DAY] مواضع من المحفوظ، وبيدور على القايمة يوم بيوم،
 * فأي موضع محفوظ بيتراجع مرة كل ما الأيام تلف. القايمة فاضية ⇒ ورد فاضي (والشاشة بتقولها).
 */
object WirdPlan {
    const val PER_DAY = 3

    fun pick(size: Int, day: Int): List<Int> = pick(size, day.toLong())

    fun pick(size: Int, day: Long, perDay: Int = PER_DAY): List<Int> {
        if (size <= 0 || perDay <= 0) return emptyList()
        val n = if (perDay < size) perDay else size
// 2026-12-13 (قرار main): ده **مقصود** على مرساة ١٩٧٠-٠١-٠١ الضمنية (`epochDay mod الحجم`).
        // «حديث اليوم» هو الوحيد اللي على `DailyHadith.CYCLE_ANCHOR_DAY`. ما توحّدهمش: تغيير المرساة هنا
        // بيغيّر اللي بيظهر لمستخدمين حاليين بلا سبب، ومفيش عيب في الدورة نفسها (دورة كاملة = حجم المجموعة).
                        val start = (((day % size) + size) % size).toInt()
        val out = ArrayList<Int>(n)
        for (i in 0 until n) out.add((start + i) % size)
        return out
    }
}

/** صفحة المصحف لموضع محفوظ — بتستخدم نفس جدول الصفحات المشحون اللي المصحف بيرسم منه. */
fun pageOfSavedPosition(surah: Int, ayah: Int): Int {
    val q = Data.quran
    val p = Data.pages
    if (q.isEmpty() || p.isEmpty()) return 1
    return zadcore.Mushaf.pageOfAyah(q, p, surah, ayah).coerceIn(1, KhatmaPlan.PAGES)
}

@Composable
fun WirdScreen() {
    val saved = Store.resume.entries.sortedBy { it.key }.map { it.key to it.value }
    val day = java.time.LocalDate.now().toEpochDay()
    val picks = WirdPlan.pick(saved.size, day)
    LazyColumn(
        Modifier.fillMaxSize().testTag("wird_list"),
        contentPadding = PaddingValues(bottom = dockReserve()),
    ) {
        item(key = "srs") {
            Box(Modifier.padding(horizontal = dpx(ZadIdentity.space(4)), vertical = dpx(ZadIdentity.space(2)))) {
                HifzDueToday(
                    dark = Theme22Material.active().mode == "dark",
                    fonts = rememberSkinCFonts(),
                    title = "الحفظ بالتباعد",
                    emptyText = "مفيش مراجعة مستحقة النهارده",
                )
            }
        }
        item(key = "head") {
            Column(Modifier.fillMaxWidth().padding(dpx(ZadIdentity.space(4)))) {
                Text("ورد المراجعة", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("wird_title"))
                Text(
                    "${ar(saved.size)} موضعًا محفوظًا · ${ar(picks.size)} للمراجعة اليوم · الضغط يفتح المصحف على الصفحة",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("wird_sub"),
                )
            }
        }
        if (saved.isEmpty()) {
            item(key = "empty") {
                Text(
                    "مفيش مواضع محفوظة بعد. افتح أي سورة واقف على آية، والمصحف هيحفظ موضعك ويظهر هنا في ورد المراجعة.",
                    modifier = Modifier.padding(dpx(ZadIdentity.space(4))).testTag("wird_empty"),
                )
            }
        }
        items(picks.size) { i ->
            val pair = saved[picks[i]]
            val surah = pair.first
            val ayah = pair.second
            val page = pageOfSavedPosition(surah, ayah)
            ZadTextButton(
                onClick = { Nav.go("mushaf", page) },
                modifier = Modifier.fillMaxWidth().testTag("wird_row_$i"),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${Data.quran.getOrNull(surah - 1)?.name ?: "سورة $surah"} · الآية ${ar(ayah)}")
                    Text("صفحة ${Digits.num(ar(page))}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
