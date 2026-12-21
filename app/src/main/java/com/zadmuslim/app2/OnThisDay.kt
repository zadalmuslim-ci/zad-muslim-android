/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import com.zadmuslim.app2.ui.Pad

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import java.time.LocalDate

/**
 * «حدث في مثل هذا اليوم» — حدث واحد بيتغيّر كل يوم، بمصدره تحته.
 *
 * المفتاح يوم/شهر ميلادي (مش سنة)، فاليوم بيفضل هو هو كل سنة. المحرّك هنا **نقي**: مفيش Compose ولا أندرويد
 * ولا Context في [parse] و[adopt] و[pickFor]، فالتست بيشتغل على JVM عادي ويقدر يمشي على ٣٦٦ يوم.
 *
 * ثلاث قواعد مقيسة في البوابة (tools/gates.py — G71) والتست (OnThisDayTest):
 *  ١) صفر مدخل بلا مصدر: كل حدث له source و sourceRef غير فاضيين.
 *  ٢) الاختيار حتمي: نفس التاريخ بيرجّع نفس الحدث دايمًا، والقايمة مرتبة ترتيبًا ثابتًا.
 *  ٣) اليوم اللي مفيش له حدث بيقول «مفيش حدث مسجل لهذا اليوم» — ما بيفبركش ومابيسقطش على حدث يوم تاني.
 *
 * مفيش شبكة في الملف ده ولا في بياناته: الأحداث من assets/onthisday.json المشحون مع التطبيق.
 */
/**
 * **المصدر للناس، مش للآلة.** `sourceRef` في البيانات رابط خام
 * (`https://ar.wikipedia.org/wiki/معركة_نينوى`)، ورسمه زي ما هو بيطلع `https://` و`_` وسطر مكسور على
 * تلاتة. الدالة دي بترجّعه اسم مفهوم، و**ما بتحذفش الرابط من البيانات** — الرابط بيفضل في الحقل.
 *
 * أمثلة (مقيسة في `OnThisDayTest`):
 *  - `https://ar.wikipedia.org/wiki/معركة_نينوى` ⇒ «ويكيبيديا العربية — معركة نينوى»
 *  - `https://example.org/a/b` ⇒ «example.org — b»
 *  - نص عادي ⇒ زي ما هو، بلا لمس
 */
fun prettyRef(ref: String): String {
    val r = ref.trim()
    val isUrl = r.startsWith("http://") || r.startsWith("https://")
    if (!isUrl) return r
    val noScheme = r.removePrefix("https://").removePrefix("http://")
    val host = noScheme.substringBefore('/').removePrefix("www.")
    val path = noScheme.substringAfter('/', "").trim('/')
    val tail = path.substringAfterLast('/').replace('_', ' ').trim()
    val hostAr = when (host) {
        "ar.wikipedia.org" -> "ويكيبيديا العربية"
        "en.wikipedia.org" -> "Wikipedia"
        else -> host
    }
    return if (tail.isBlank()) hostAr else hostAr + " — " + tail
}

object OnThisDay {
    class Entry(val day: Int, val month: Int, val title: String, val text: String,
                val source: String, val sourceRef: String)

    const val FILE = "onthisday.json"
    const val EMPTY = "مفيش حدث مسجل لهذا اليوم"
    /** ٣٦٦ = عدد مفاتيح يوم/شهر في السنة الكبيسة (٢٩ فبراير داخل). */
    const val TOTAL_DAYS = 366

    @Volatile private var list: List<Entry> = emptyList()
    @Volatile private var index: Map<Int, List<Entry>> = emptyMap()
    @Volatile var loaded = false
    @Volatile var lastError: String = ""

    /** مفتاح اليوم: شهر×٣٢ + يوم (٣٢ أكبر من ٣١ فمفيش تصادم). */
    fun key(day: Int, month: Int): Int = month * 32 + day

    /** يقرأ نص JSON ويبني القايمة. نقي — بلا أندرويد. */
    fun parse(json: String): List<Entry> {
        val root = try { zadcore.Jx.map(zadcore.Json(json).parse()) } catch (e: Exception) {
            lastError = "json: " + e.javaClass.simpleName
            ErrLog.log("OTD", "parse failed: " + e.message)
            return emptyList()
        }
        val rows = zadcore.Jx.list(root?.get("entries")) ?: run { lastError = "no entries"; return emptyList() }
        val out = ArrayList<Entry>()
        for (r in rows) {
            val m = zadcore.Jx.map(r) ?: continue
            val d = zadcore.Jx.int(m["day"]) ?: continue
            val mo = zadcore.Jx.int(m["month"]) ?: continue
            val t = zadcore.Jx.str(m["title"]) ?: continue
            val x = zadcore.Jx.str(m["text"]) ?: continue
            if (d !in 1..31 || mo !in 1..12) continue
            out.add(Entry(d, mo, t, x, zadcore.Jx.str(m["source"]) ?: "", zadcore.Jx.str(m["sourceRef"]) ?: ""))
        }
        return out
    }

    /** يبني الفهرس من قايمة (نقي). الترتيب ثابت: العنوان ثم المرجع — فالاختيار ما بيتغيّرش لو الملف اتقرا بترتيب تاني. */
    fun adopt(entries: List<Entry>) {
        list = entries.sortedWith(compareBy({ it.month }, { it.day }, { it.title }, { it.sourceRef }))
        val map = LinkedHashMap<Int, MutableList<Entry>>()
        for (e in list) map.getOrPut(key(e.day, e.month)) { ArrayList() }.add(e)
        index = map
        loaded = true
    }

    fun load(context: android.content.Context): List<Entry> {
        if (loaded) return list
        synchronized(this) {
            if (loaded) return list
            val text = try {
                AssetIo.open(context.applicationContext, FILE).use { String(readCapped(it, MAX_ASSET_BYTES), Charsets.UTF_8) }
            } catch (e: Exception) {
                lastError = "assets: " + e.javaClass.simpleName
                ErrLog.log("OTD", "open failed: " + e.message)
                loaded = true
                return list
            }
            adopt(parse(text))
            return list
        }
    }

    fun all(): List<Entry> = list

    /** كل أحداث يوم/شهر — مرتبة. */
    fun candidates(day: Int, month: Int): List<Entry> = index[key(day, month)] ?: emptyList()

    /**
     * حدث اليوم. حتمي: نفس [date] بيرجّع نفس الحدث.
     * لو لليوم أكتر من حدث، الاختيار بيدور بعدد الأيام منذ ١٩٧٠ (epochDay) فاليوم بيتغيّر سنة ورا سنة
     * بدل ما يثبت على أول مدخل للأبد. لو مفيش حدث ⇒ null، والشاشة بتقول [EMPTY].
     */
    fun pickFor(date: LocalDate): Entry? {
        val c = candidates(date.dayOfMonth, date.monthValue)
        if (c.isEmpty()) return null
// 2026-12-13 (قرار main): ده **مقصود** على مرساة ١٩٧٠-٠١-٠١ الضمنية (`epochDay mod الحجم`).
        // «حديث اليوم» هو الوحيد اللي على `DailyHadith.CYCLE_ANCHOR_DAY`. ما توحّدهمش: تغيير المرساة هنا
        // بيغيّر اللي بيظهر لمستخدمين حاليين بلا سبب، ومفيش عيب في الدورة نفسها (دورة كاملة = حجم المجموعة).
                        val i = Math.floorMod(date.toEpochDay(), c.size.toLong()).toInt()
        return c[i]
    }

    /** عدد مفاتيح يوم/شهر المغطّاة — الرقم اللي البوابة بتقارنه بالمسجّل. */
    fun coverage(): Int = index.size

    fun count(): Int = list.size

    /** للاختبارات: يفكّ الحالة. */
    fun forget() { synchronized(this) { list = emptyList(); index = emptyMap(); loaded = false; lastError = "" } }
}

@Composable
fun OnThisDayScreen() {
    val ctx = LocalContext.current
    val today = remember { AppClock.today() }
    val entries = remember { OnThisDay.load(ctx) }
    val e = remember(entries, today) { OnThisDay.pickFor(today) }
    // 2026-12-12 (قرار المالك): المصدر بيفتح الكتاب. المسار بيتطابق مع عنوان شاشة مسجّلة؛ ولو مفيش
    // مطابقة الزر ما بيظهرش أصلًا — مفيش رابط ميت ومفيش ضغطة ولا حاجة.
    val bookId = remember(e) { e?.let { SourceBook.route(it.source, ZadIndex.titleRoutes()) } }
    // **الفراغ الميت:** الكارت كان بيلزق فوق ويسيب نص الشاشة فاضي. `heightIn(min = maxHeight)` بيدي
    // العمود ارتفاع الشاشة على الأقل، و`Arrangement.Center` بيوزّع الزيادة — ولما المحتوى يطول، بيسكرول عادي.
    BoxWithConstraints(Modifier.fillMaxSize().testTag("onthisday")) {
    val minH = maxHeight
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = minH).padding(Pad.s16),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("حدث في مثل هذا اليوم", style = MaterialTheme.typography.titleLarge)
        Text(AppClock.fullLabel(today), style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = Pad.s4).testTag("onthisday_date"))
        if (e == null) {
            Text(OnThisDay.EMPTY, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = Pad.s12).testTag("onthisday_empty"))
            Text("التغطية: ${ar(OnThisDay.coverage())} يومًا من ${ar(OnThisDay.TOTAL_DAYS)}، و${Digits.num(ar(OnThisDay.count()))} حدثًا مسجلًا.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = Pad.s4).testTag("onthisday_cover"))
            return@Column
        }
        CardGlass(Modifier.fillMaxWidth().padding(top = Pad.s12)) {
            Column(Modifier.padding(Pad.s12)) {
                Text(e.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("onthisday_title"))
                Text(e.text, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = Pad.s8).testTag("onthisday_text"))
                HorizontalDivider(Modifier.padding(vertical = Pad.s8))
                Text("المصدر: ${e.source}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("onthisday_source"))
                // **مفيش رابط خام على الشاشة:** `prettyRef` بتحوّل `https://…/wiki/معركة_نينوى` لاسم مفهوم.
                if (e.sourceRef.isNotEmpty())
                    Text(prettyRef(e.sourceRef), style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = Pad.s4).testTag("onthisday_ref"))
                if (bookId != null)
                    Text("افتح الكتاب: ${e.source}", style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = Pad.s8).testTag("onthisday_open")
                            .zadClickable { Nav.go(bookId, 1) })
            }
        }
        Text("التغطية: ${ar(OnThisDay.coverage())} يومًا من ${ar(OnThisDay.TOTAL_DAYS)}، و${Digits.num(ar(OnThisDay.count()))} حدثًا مسجلًا.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = Pad.s12).testTag("onthisday_cover_full"))
    }
    }
}
