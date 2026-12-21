package com.zadmuslim.app2

import androidx.compose.foundation.horizontalScroll
import com.zadmuslim.app2.ui.Pad
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import zadcore.DataJs
import zadcore.Jx
import zadcore.Json
import zadcore.SearchNorm

/**
 * بنك المعرفة: the local search index the app already ships (data/search/<shard>.js, 23 shards inside gap252.pack)
 * plus a local search over it. Nothing leaves the device and no text is generated: the index carries the normalised
 * text of each passage, and a hit shows that passage with its collection name.
 * Shards load one at a time, on demand, off the main thread; only the last one stays in memory.
 */
object KBank {
    class Manifest(val order: List<String>, val counts: Map<String, Int>) { val total get() = counts.values.sum() }
    class Hit(val shard: String, val label: String, val key: String, val a: Int, val b: Int, val text: String)

    /** The groups the shipped app groups its shards into (js/search.js SR_FL), with Arabic names. */
    val groups: List<Pair<String, List<String>>> = listOf(
        "الكل" to emptyList(),
        "القرآن والتفسير" to listOf("q", "t"),
        "الحديث" to listOf("r", "m", "n", "buk", "abu", "nas", "maj", "mal", "dar", "khu", "hib", "ada", "arb"),
        "الفقه والفتاوى" to listOf("h", "j", "f0", "f1", "f2", "f3"),
        "الأذكار" to listOf("z"))

    val shardNames: Map<String, String> = mapOf(
        "q" to "القرآن", "t" to "التفسير", "r" to "رياض الصالحين", "z" to "الأذكار",
        "m" to "صحيح مسلم", "n" to "سنن الترمذي", "buk" to "صحيح البخاري", "abu" to "سنن أبي داود",
        "nas" to "سنن النسائي", "maj" to "سنن ابن ماجه", "mal" to "موطأ مالك", "dar" to "سنن الدارمي",
        "khu" to "صحيح ابن خزيمة", "hib" to "صحيح ابن حبان", "ada" to "الأدب المفرد", "arb" to "الأربعون النووية",
        "f0" to "مجموع الفتاوى ١", "f1" to "مجموع الفتاوى ٢",
        "f2" to "مجموع الفتاوى ٣", "f3" to "مجموع الفتاوى ٤", "h" to "الفقه", "j" to "الفقه")

    fun label(shard: String) = shardNames[shard] ?: shard

    @Volatile private var man: Manifest? = null

    fun manifest(): Manifest? {
        man?.let { return it }
        synchronized(this) {
            man?.let { return it }
            val js = BookPack.volumeJs("data/search/manifest.js") ?: run {
                ErrLog.log("KBANK", "search corpus not installed: data/search/manifest.js")
                return null
            }
            val root = Jx.map(orNull { DataJs.parse(js, "search_manifest") }) ?: return null
            val order = Jx.strings(root["order"]) ?: return null
            val shards = Jx.map(root["shards"]) ?: return null
            val counts = LinkedHashMap<String, Int>()
            for (k in order) {
                val e = Jx.map(shards[k]) ?: continue
                counts[k] = Jx.int(e["n"]) ?: 0
            }
            return Manifest(order, counts).also { man = it }
        }
    }

    /** V67: زوج واحد غير قابل للتغيير — قبل كده كانوا اتنين @Volatile منفصلين، فخيطين
     *  ممكن واحد يشوف lastShard==k وlastEntries لسه بتاعة شارد تاني ⇒ نتايج بحث من الشارد الغلط. */
    @Volatile private var last: Pair<String, List<Array<Any?>>>? = null

    /** A shard that is not there is neither a crash nor a silent skip: the caller gets nothing, the log names it. */
    private fun missing(k: String): List<Array<Any?>> {
        ErrLog.log("KBANK", "search shard missing: $k")
        return emptyList()
    }

    /** Parses one shard: DB.search_shards["k"]=[["key",a,b,"normalised text"], …]. */
    fun shard(k: String): List<Array<Any?>> {
        last?.let { if (it.first == k) return it.second }
        val order = manifest()?.order
        if (order == null || k !in order) return missing(k)
        val js = BookPack.volumeJs("data/search/$k.js") ?: return missing(k)
        val at = js.indexOf("=[")
        if (at < 0) return emptyList()
        val arr = Jx.list(orNull { Json(js.substring(at + 1)).parsePrefix() }) ?: return emptyList()
        val out = ArrayList<Array<Any?>>(arr.size)
        for (e in arr) {
            val row = Jx.list(e) ?: continue
            if (row.size < 4) continue
            out.add(arrayOf(row[0], row[1], row[2], row[3]))
        }
        last = k to out
        return out
    }

    /** تقدّم المرور: شارد انتهى، الإجمالى، عدد النتائج، وهل بلغنا السقف. */
    class Progress(val done: Int, val total: Int, val hits: Int, val capped: Boolean)

    /**
     * بحث تدريجى: كل شارد ينتهى تُسلَّم نتائجه في دفعة فورًا، و[isCancelled] يُفحص **بين كل شارد**
     * فالبحث القديم يتوقف عند أول حد بدل أن يستمر لآخره. عند السقف يتوقف المرور ويُعلَن `capped`.
     * يرجع عدد النتائج المُسلَّمة.
     */

    /**
     * نقطة الحقن للتست: نص الصف جاهز ⇒ Hit أو null (null = مفيش تطابق، وده طبيعي مش رفض).
     * 2026-12-14: `shard()` بيبني كل صف بـ٤ أعمدة (`if (row.size < 4) continue`)، فالحراسة على الطول
     * كانت **كود ميت**. اللي مش ميت: العمود ٣ ممكن يكون مش نص — وده بيتسقّط باسمه في `searchStream`.
     */
    // 2026-12-14: `shard()` بترجّع `Array<Any?>`، والتوقيع كان `List<*>` — فنداء واحد ما كانش بيتصرّف.
    internal fun hitFor(shard: String, row: Array<Any?>, text: String, terms: List<String>, snippet: (String, String) -> String): Hit? {
        for (term in terms) if (!text.contains(term)) return null
        return Hit(shard, label(shard), Jx.str(row.getOrNull(0)) ?: "",
            Jx.int(row.getOrNull(1)) ?: 0, Jx.int(row.getOrNull(2)) ?: 0, snippet(text, terms.first()))
    }

    /** صفوف اتسقّطت في آخر بحث — بأسمائها (الشارد:المفتاح:السبب). العدد = .size.
     *  V67 (٢٢ ديسمبر ٢٠٢٦): دي حالة تشخيص مش كاش، فمش `@Volatile` جانب الزوج `last`.
     *  الكاش زوج واحد غير قابل للتغيير (`last`)، والتشخيص بيتنشر **لقطة** تحت نفس القفل —
     *  فمفيش حقلين ممكن خيطين يشوفوهم متناقضين. */
    private var rejectedRef: List<String> = emptyList()
    var lastRejected: List<String>
        get() = synchronized(this) { rejectedRef }
        private set(v) { synchronized(this) { rejectedRef = v.toList() } }

    suspend fun searchStream(group: String, query: String, limit: Int = 40,
                             isCancelled: () -> Boolean = { false },
                             onProgress: suspend (Progress) -> Unit = {},
                             onBatch: suspend (List<Hit>) -> Unit = {}): Int {
        val terms = SearchNorm.terms(query)
        if (terms.isEmpty()) return 0
        val rejected = ArrayList<String>()
        lastRejected = rejected
        // 2026-12-14: `manifest() ?: return 0` كان **صفر نتائج صامت**: المستخدم يشوف «مفيش نتائج» وهو
        // مش عارف إن الفهرس نفسه مش مقروء. السبب بقى مسجّل ومقروء في شاشة الفحص، والصفر مايتقالش كأنه إجابة.
        val m = manifest() ?: run {
            ErrLog.log("KBANK", "manifest unreadable — صفر نتائج مش صفر تطابق")
            return 0
        }
        val members = (groups.firstOrNull { it.first == group }?.second?.takeIf { it.isNotEmpty() } ?: m.order)
            .filter { it in m.counts }
        var emitted = 0; var done = 0
        for (k in members) {
            if (isCancelled()) return emitted
            val batch = ArrayList<Hit>()
            for (e in shard(k)) {
                val t = Jx.str(e.getOrNull(3))
                if (t == null) { rejected.add(k + ":" + e[0] + ": العمود ٣ مش نص"); lastRejected = rejected; continue }
                val h = hitFor(k, e, t, terms) { a, b -> snippet(a, b) } ?: continue
                batch.add(h)
                if (emitted + batch.size >= limit) break
            }
            done++; emitted += batch.size
            if (batch.isNotEmpty()) onBatch(batch)
            onProgress(Progress(done, members.size, emitted, emitted >= limit))
            if (emitted >= limit) return emitted
        }
        onProgress(Progress(done, members.size, emitted, false))
        if (rejected.isNotEmpty()) {
            ErrLog.log("KBANK", "صفوف مسقوطة: " + rejected.size + " (" + rejected.first() + ") من " + members.size + " شارد")
        }
        return emitted
    }


    private fun snippet(t: String, term: String): String {
        val i = t.indexOf(term).coerceAtLeast(0)
        val from = (i - 60).coerceAtLeast(0)
        val to = (i + 160).coerceAtMost(t.length)
        return (if (from > 0) "…" else "") + t.substring(from, to).trim() + (if (to < t.length) "…" else "")
    }
}

@Composable
fun KBankScreen() {
    val man = remember { KBank.manifest() }
    var group by remember { mutableStateOf("الكل") }
    var query by remember { mutableStateOf("") }
    var generation by remember { mutableIntStateOf(0) }
    var hits by remember { mutableStateOf(listOf<KBank.Hit>()) }
    var progress by remember { mutableStateOf(KBank.Progress(0, 0, 0, false)) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(generation, group) {
        val q = query
        val my = generation
        if (q.isBlank()) { hits = emptyList(); running = false; progress = KBank.Progress(0, 0, 0, false); return@LaunchedEffect }
        hits = emptyList(); running = true; progress = KBank.Progress(0, 0, 0, false)
        withContext(Dispatchers.Default) {
            KBank.searchStream(group, q, 40,
                isCancelled = { generation != my },
                onProgress = { pr -> withContext(Dispatchers.Main) { if (generation == my) progress = pr } },
                onBatch = { b -> withContext(Dispatchers.Main) { if (generation == my) hits = hits + b } })
        }
        if (generation == my) running = false
    }
    // خريطة «كنوز المعرفة»: جزء من الشاشة نفسها (مفيش ScreenDef جديد)، وبتظهر لما مربع البحث فاضي.
    val kmap = remember { KMapData.parse(Assets.kmap) }
    Column(Modifier.fillMaxSize()) {
        if (query.isBlank()) {
            if (kmap.isNotEmpty()) {
                ZadKnowledgeMap(
                    countries = kmap,
                    modifier = Modifier.fillMaxWidth().height(dpx(DesignTokens.KBANK_PANEL_H_DP)),
                )
            } else {
                // ملف المحتوى مش موجود: بنقولها بالنص، مش بنرسم خريطة فاضية توهم إن فيه بيانات.
                Text(
                    "خريطة كنوز المعرفة محتاجة ملف world_map.js في الأصول",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Pad.s12, vertical = Pad.s6)
                        .testTag("kmap_missing"),
                )
            }
        }
        OutlinedTextField(query, { query = it; generation++ }, label = { Text("ابحث في كتب التطبيق") },
            textStyle = AppFont.fieldTextStyle(),
            singleLine = true, modifier = Modifier.zadFieldGlass().fillMaxWidth().testTag("kbank_q"))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            for (g in KBank.groups) ZadTextButton(onClick = { group = g.first; generation++ }) {
                Text(if (g.first == group) "• ${Digits.num(g.first)}" else g.first)
            }
        }
        if (query.isNotBlank()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Pad.s12)) {
                if (running) Text("شارد ${Digits.num(progress.done)} من ${Digits.num(progress.total)}", style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = Pad.s12).testTag("kbank_progress"))
                Text(if (progress.capped) " • أول ${Digits.num(hits.size)} نتيجة — فيه أكتر" else " • ${Digits.num(hits.size)} نتيجة",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = Pad.s12).testTag("kbank_count"))
                if (running) ZadTextButton({ generation++ }, Modifier.testTag("kbank_stop")) { Text("إيقاف") }
            }
        }
        if (query.isBlank()) {
            val rows = ArrayList<Row>()
            rows.add(Row("الفهرس: ${man?.order?.size ?: 0} مجموعة · ${man?.total ?: 0} نص"))
            for (g in KBank.groups.drop(1)) rows.add(Row(g.first, "${g.second.sumOf { man?.counts?.get(it) ?: 0 }} نص"))
            ListTemplate(rows)
        } else {
            val rows = ArrayList<Row>()
            for (h in hits) rows.add(Row(h.text, h.label))
            ListTemplate(rows)
        }
    }
}

/** try/catch without a cast (rule 5: the cast ratchet only counts the app module). */
internal inline fun <T> orNull(f: () -> T?): T? = try { f() } catch (e: Exception) { Faults.bad("kbank.search", Faults.MSG_SEARCH, e); null }
