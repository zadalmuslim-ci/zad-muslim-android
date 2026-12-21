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
 * «حقائق إسلامية وتاريخية» — حقيقة قصيرة كل مرة، بمصدرها تحتها.
 *
 * المحرّك نقي زي OnThisDay: [parse] و[adopt] و[pick] بلا أندرويد، فالتست بيقيسها على JVM.
 * الحقيقة بتتغيّر بالتاريخ (كل يوم حقيقة) وبتتغيّر كمان بزرار «حقيقة أخرى» جوه نفس اليوم.
 * الاختيار حتمي: (يوم + رقم النقلة) بعدد الحقائق — نفس اليوم ونفس النقلة بيرجّعوا نفس الحقيقة دايمًا.
 *
 * صفر حقيقة بلا مصدر: كل مدخل له source و sourceRef، والبوابة G71 بتفشل لو واحد فاضي.
 */
object DailyFacts {
    class Fact(val id: Int, val cat: String, val title: String, val text: String,
               val source: String, val sourceRef: String)

    const val FILE = "facts.json"
    const val EMPTY = "مفيش حقيقة مسجلة"

    @Volatile private var list: List<Fact> = emptyList()
    @Volatile var loaded = false
    @Volatile var lastError: String = ""

    fun parse(json: String): List<Fact> {
        val root = try { zadcore.Jx.map(zadcore.Json(json).parse()) } catch (e: Exception) {
            lastError = "json: " + e.javaClass.simpleName
            ErrLog.log("FACTS", "parse failed: " + e.message)
            return emptyList()
        }
        val rows = zadcore.Jx.list(root?.get("entries")) ?: run { lastError = "no entries"; return emptyList() }
        val out = ArrayList<Fact>()
        for (r in rows) {
            val m = zadcore.Jx.map(r) ?: continue
            val t = zadcore.Jx.str(m["title"]) ?: continue
            val x = zadcore.Jx.str(m["text"]) ?: continue
            out.add(Fact(zadcore.Jx.int(m["id"]) ?: 0, zadcore.Jx.str(m["cat"]) ?: "",
                t, x, zadcore.Jx.str(m["source"]) ?: "", zadcore.Jx.str(m["sourceRef"]) ?: ""))
        }
        return out
    }

    /** ترتيب ثابت (id ثم العنوان) عشان الاختيار ما يتغيّرش مع ترتيب الملف. */
    fun adopt(facts: List<Fact>) {
        list = facts.sortedWith(compareBy({ it.id }, { it.title }))
        loaded = true
    }

    fun load(context: android.content.Context): List<Fact> {
        if (loaded) return list
        synchronized(this) {
            if (loaded) return list
            val text = try {
                AssetIo.open(context.applicationContext, FILE).use { String(readCapped(it, MAX_ASSET_BYTES), Charsets.UTF_8) }
            } catch (e: Exception) {
                lastError = "assets: " + e.javaClass.simpleName
                ErrLog.log("FACTS", "open failed: " + e.message)
                loaded = true
                return list
            }
            adopt(parse(text))
            return list
        }
    }

    fun all(): List<Fact> = list
    fun count(): Int = list.size

    /** حقيقة [step] بعد تاريخ [date]. حتمي، وبيعيد الدورة على القايمة كلها. */
    fun pick(date: LocalDate, step: Int = 0): Fact? {
        if (list.isEmpty()) return null
// 2026-12-13 (قرار main): ده **مقصود** على مرساة ١٩٧٠-٠١-٠١ الضمنية (`epochDay mod الحجم`).
        // «حديث اليوم» هو الوحيد اللي على `DailyHadith.CYCLE_ANCHOR_DAY`. ما توحّدهمش: تغيير المرساة هنا
        // بيغيّر اللي بيظهر لمستخدمين حاليين بلا سبب، ومفيش عيب في الدورة نفسها (دورة كاملة = حجم المجموعة).
                        val i = Math.floorMod(date.toEpochDay() + step.toLong(), list.size.toLong()).toInt()
        return list[i]
    }

    fun forget() { synchronized(this) { list = emptyList(); loaded = false; lastError = "" } }
}

@Composable
fun FactsScreen() {
    val ctx = LocalContext.current
    val today = remember { AppClock.today() }
    val facts = remember { DailyFacts.load(ctx) }
    var step by remember { mutableIntStateOf(0) }
    val f = remember(facts, today, step) { DailyFacts.pick(today, step) }
    // 2026-12-12 (قرار المالك): المصدر بيفتح الكتاب — نفس قاعدة «حدث في اليوم»: مفيش مطابقة ⇒ مفيش زر.
    val bookId = remember(f) { f?.let { SourceBook.route(it.source, ZadIndex.titleRoutes()) } }
    // **الفراغ الميت:** نفس شكل «حدث في اليوم» — كارت فوق ومساحة فاضية. الارتفاع الأدنى = الشاشة والتوسيط.
    BoxWithConstraints(Modifier.fillMaxSize().testTag("facts_root")) {
    val minH = maxHeight
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = minH).padding(Pad.s16).testTag("facts"),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("حقائق إسلامية وتاريخية", style = MaterialTheme.typography.titleLarge)
        Text(AppClock.fullLabel(today), style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = Pad.s4).testTag("facts_date"))
        if (f == null) {
            Text(DailyFacts.EMPTY, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = Pad.s12).testTag("facts_empty"))
            return@Column
        }
        if (f.cat.isNotEmpty())
            Text(f.cat, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = Pad.s12).testTag("facts_cat"))
        CardGlass(Modifier.fillMaxWidth().padding(top = Pad.s4)) {
            Column(Modifier.padding(Pad.s12)) {
                Text(f.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("facts_title"))
                Text(f.text, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = Pad.s8).testTag("facts_text"))
                HorizontalDivider(Modifier.padding(vertical = Pad.s8))
                Text("المصدر: ${f.source}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("facts_source"))
                // **نفس باگ «حدث في اليوم»:** الرابط الخام كان بيتطبع زي ما هو. `prettyRef` بتحوّله اسم مفهوم.
                if (f.sourceRef.isNotEmpty())
                    Text(prettyRef(f.sourceRef), style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = Pad.s4).testTag("facts_ref"))
                if (bookId != null)
                    Text("افتح الكتاب: ${f.source}", style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = Pad.s8).testTag("facts_open")
                            .zadClickable { Nav.go(bookId, 1) })
            }
        }
        ZadTextButton(onClick = { step += 1 }, modifier = Modifier.padding(top = Pad.s12).testTag("facts_next")) {
            Text("حقيقة أخرى")
        }
        Text("${Digits.num(ar(DailyFacts.count()))} حقيقة مسجّلة، كلها بمصادرها.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = Pad.s8).testTag("facts_count"))
    }
    }
}
