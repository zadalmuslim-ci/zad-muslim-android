package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import zadcore.Json

/** Hadith collections (had_bukhari / had_muslim / had_tirmidhi in the pack): window.HAD_X={"name","kits","babs","h":[[num,kit,bab,text]],"src"}; each row gets idx = its position in "h". FailClosed. */
class HadithBook(val name: String, val src: String, val kits: List<String>, val babs: List<String>, val hadiths: List<HadithRow>, val parts: Int = 1) {
    /** أرقام الحديث المكررة داخل الكتاب نفسه: تكرار في المصدر، يتعلَّم «مكرر في المصدر» وميتصلحش. */
    val dupNums: Set<Int> by lazy {
        val seen = HashSet<Int>(); val dup = HashSet<Int>()
        for (r in hadiths) if (!seen.add(r.num)) dup.add(r.num)
        dup
    }

    /** مفتاح الحديث الوحيد = ترتيب الصف داخل الكتاب. رقم الحديث وحده مش مفتاح (٩٢٥٢ صفًا تحت أرقام مكررة). */
    fun at(i: Int): HadithRow? = hadiths.getOrNull(i)

}
class HadithRow(val idx: Int, val num: Int, val kit: Int, val bab: Int, val text: String)

object Hadiths {
    private fun num(x: Any?): Int? = zadcore.Jx.int(x)
    private fun str(x: Any?): String? = zadcore.Jx.str(x)
    private fun strs(x: Any?): List<String>? {
        if (x !is List<*>) return null
        val out = ArrayList<String>()
        for (s in x) { val v = str(s) ?: return null; out.add(v) }
        return out
    }

    /** Parse "window.HAD_X=<json>" out of the pack file text. */
    fun parse(js: String, varName: String): HadithBook? {
        val k = js.indexOf("window.$varName=")
        if (k < 0) return null
        val root = try { Json(js.substring(k + "window.$varName=".length)).parsePrefix() } catch (e: Exception) { Faults.bad("hadith.parse", Faults.MSG_HADITH, e); return null }
        if (root !is Map<*, *>) return null
        val name = str(root["name"]); val src = str(root["src"])
        val kits = strs(root["kits"]); val babs = strs(root["babs"]); val hs = root["h"]
        if (name == null || src == null || kits == null || babs == null || hs !is List<*>) return null
        val parts = num(root["parts"]) ?: 1
        val rows = ArrayList<HadithRow>(hs.size)
        for (r in hs) {
            if (r !is List<*> || r.size < 4) return null
            val n = num(r[0]); val kit = num(r[1]); val bab = num(r[2]); val t = str(r[3])
            if (n == null || kit == null || bab == null || t == null) return null
            rows.add(HadithRow(rows.size, n, kit, bab, t))
        }
        return HadithBook(name, src, kits, babs, rows, parts)
    }

    /** Cheap data-derived name for the screen probe: the file's own "name" field (first key), no full parse. */
    fun nameOf(js: String): String {
        val m = Regex("\"name\":\"([^\"]{1,80})\"").find(js.take(2048)) ?: return ""
        return m.groupValues[1]
    }

    /**
     * Load one collection from the pack by its js variable name.
     *
     * الكتب الكبيرة بتتشحن أجزاءً `data/had_x__p01.js` … عشان كل مدخل يفضل تحت سقف القارئ (٨ ميجا).
     * الجزء الأول بيحمل `parts`، والباقي بيتقرا ويتدمج: الصفوف بتتجمّع بالترتيب، و`idx` بيفضل ترتيب
     * الصف في الكتاب كامل، و`kits`/`babs` من الجزء الأول. أي جزء ناقص ⇒ `null` (FailClosed) بدل كتاب مبتور.
     */
    fun load(varName: String, file: String, verify: (String) -> Boolean = { true }): HadithBook? {
        // V128: بصمة الأصل بتتأكد على الستريم قبل القراءة — مرة واحدة لكل ملف في عمر العملية، بلا نسخ وبلا String.
        // الشاشة بتمرّر التحقق؛ التستات بتستخدم الافتراضي (مفيش تحقق) فما بتتكسرش.
        if (!verify(file)) { ErrLog.log("HADITH", "pin mismatch: " + file); return null }
        val first = parse(BookPack.volumeJs(file) ?: "", varName) ?: return null
        if (first.parts <= 1) return first
        val rows = ArrayList<HadithRow>(first.hadiths.size * first.parts)
        rows.addAll(first.hadiths)
        val dir = file.substringBeforeLast('/', "")
        val base = file.substringAfterLast('/').removeSuffix(".js")
        for (p in 2..first.parts) {
            val suffix = "__p" + p.toString().padStart(2, '0')
            val name = (if (dir.isEmpty()) "" else dir + "/") + base + suffix + ".js"
            if (!verify(name)) { ErrLog.log("HADITH", "pin mismatch: " + name); return null }
            val js = BookPack.volumeJs(name)
            if (js == null) { ErrLog.log("HADITH", "part missing: $name"); return null }
            val part = parse(js, varName + suffix) ?: return null
            for (r in part.hadiths) rows.add(HadithRow(rows.size, r.num, r.kit, r.bab, r.text))
        }
        return HadithBook(first.name, first.src, first.kits, first.babs, rows, first.parts)
    }
}

private sealed class HadithView {
    object Kits : HadithView()
    class Babs(val kit: Int) : HadithView()
    class List(val kit: Int, val bab: Int) : HadithView()
    class HadithTextData(val kit: Int, val bab: Int, val row: HadithRow) : HadithView()
}

/** One collection: kits -> babs -> hadiths -> text. Parsed off the main thread (4-5 MB per collection). */
@Composable
fun HadithScreen(varName: String, file: String, tag: String, initialRow: Int = -1) {
    val d = ZadIdentity.current
    val p = zadPalette(d)

    val ctx = androidx.compose.ui.platform.LocalContext.current
    var book by remember { mutableStateOf<HadithBook?>(null) }
    var failed by remember { mutableStateOf(false) }
    var broken by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(varName, attempt) {
        failed = false; broken = false; book = null
        // V128: البصمة قبل القراءة. الستريم بيتقرا ويتحسب في بافر ٦٤ كيلو، صفر نسخ وصفر String.
        val st = withContext(Dispatchers.IO) { AssetPins.state(ctx, file) }
        if (st != AssetPins.State.OK) { broken = st == AssetPins.State.MISMATCH; failed = true; return@LaunchedEffect }
        val b = withContext(Dispatchers.Default) {
            Hadiths.load(varName, file) { n -> AssetPins.state(ctx, n) == AssetPins.State.OK }
        }
        if (b == null) failed = true else book = b
    }
    val b = book
    if (failed) {
        // صفر صفحة بيضا: سطر بيقول اللي حصل، وزرار بيعيد التحقق من الأصل المشحون.
        Column(Modifier.fillMaxSize()) {
            Text(
                if (broken) "ملف الكتاب مش مطابق للنسخة المشحونة، والتطبيق ما بيفتحش نصًا مش متحقق منه. اضغط «أصلح»؛ ولو فضل كده فالنسخة اللي جوه التطبيق هي التالفة."
                else "ملف هذا الكتاب غير متاح الآن",
                Modifier.testTag("${tag}_missing"),
            )
            ZadTextButton(onClick = { AssetPins.forget(file); attempt++ }, Modifier.testTag("${tag}_repair")) { Text("أصلح") }
        }
        return
    }
    if (b == null) { Text("جارٍ التحميل…", Modifier.testTag("${tag}_loading")); return }
    var view by remember { mutableStateOf<HadithView>(HadithView.Kits) }
    // قفزة من شاشة الراوي: بنفتح الحديث نفسه مرة واحدة، وبعدها الحالة العادية (كتب ← أبواب ← أحاديث).
    var jump by remember(initialRow) { mutableStateOf(initialRow) }
    LaunchedEffect(b, jump) {
        val at = jump
        if (at >= 0 && at < b.hadiths.size) {
            val r = b.hadiths[at]
            view = HadithView.HadithTextData(r.kit, r.bab, r)
        }
        jump = -1
    }
    // فهرس واحد لكل كتاب: مرور واحد على الأحاديث (١٨٩٦ في رياض الصالحين) بدل ما كل بناء
    // يشيّك كل باب على كل حديث. قبل كده بابلز(0) كانت ٥٦٤٦٦٢ مقارنة في البناء الواحد.
    val index = remember(b) {
        val byKitBab = HashMap<Int, HashMap<Int, MutableList<HadithRow>>>()
        for (r in b.hadiths) byKitBab.getOrPut(r.kit) { HashMap() }.getOrPut(r.bab) { ArrayList() }.add(r)
        val babsByKit = HashMap<Int, List<Int>>()
        for ((k, m) in byKitBab) babsByKit[k] = b.babs.indices.filter { it in m }
        Pair(babsByKit, byKitBab)
    }
    val kitCounts = remember(b) { IntArray(b.kits.size) { i -> b.hadiths.count { it.kit == i } } }
    fun babsOf(kit: Int): List<Int> = index.first[kit] ?: emptyList()
    fun rowsOf(kit: Int, bab: Int): List<HadithRow> = index.second[kit]?.get(bab) ?: emptyList()
    when (val cur = view) {
        is HadithView.Kits -> ZadListState(
            count = b.kits.size,
            modifier = Modifier.fillMaxSize(),
            emptyTitle = "مفيش كتب في هذه المجموعة",
            emptyBody = "حزمة المحتوى ناقصة — استوردها من الإعدادات",
            emptyAction = { Nav.go("corpusImport", 1) },
            emptyActionLabel = "استورد حزمة المحتوى",
        ) {
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = "hdr") {
                Column {
                    Text(b.name, style = ZadStyle(ZadIdentity.Role.TITLE, d), modifier = Modifier.testTag("${tag}_name"))
                    Text(b.src, style = ZadStyle(ZadIdentity.Role.CAPTION, d), modifier = Modifier.testTag("${tag}_src"))
                }
            }
            items(b.kits.size, key = { it }) { i ->
                ZadListRow(d, p, b.kits[i], "${kitCounts[i]}", tag = "${tag}_kit_$i",
                    onClick = { view = HadithView.Babs(i) }, showDivider = i != b.kits.size - 1)
            }
        }
        }
        is HadithView.Babs -> Column(Modifier.fillMaxSize()) {
            ZadTextButton({ view = HadithView.Kits }, Modifier.testTag("${tag}_back")) { Text("الأبواب") }
            Text(b.kits[cur.kit], style = ZadStyle(ZadIdentity.Role.TITLE, d))
            val idx = babsOf(cur.kit)
            LazyColumn {
                items(idx.size, key = { idx[it] }) { j -> val bab = idx[j]
                    ZadListRow(d, p, b.babs[bab], tag = "${tag}_bab_$j",
                        onClick = { view = HadithView.List(cur.kit, bab) }, showDivider = j != idx.size - 1) }
            }
        }
        is HadithView.List -> Column(Modifier.fillMaxSize()) {
            ZadTextButton({ view = HadithView.Babs(cur.kit) }, Modifier.testTag("${tag}_back2")) { Text("الفصول") }
            Text(b.babs[cur.bab], style = ZadStyle(ZadIdentity.Role.TITLE, d))
            val rows = rowsOf(cur.kit, cur.bab)
            LazyColumn {
                items(rows.size, key = { rows[it].idx }) { j -> val r = rows[j]
                    ZadListRow(d, p, r.text.take(90), if (r.num in b.dupNums) "${r.num} · مكرر في المصدر" else "${r.num}", tag = "${tag}_h_$j",
                        onClick = { view = HadithView.HadithTextData(cur.kit, cur.bab, r) }, showDivider = j != rows.size - 1) }
            }
        }
        is HadithView.HadithTextData -> HadithTextView(d, p, cur.row, tag, if (cur.row.num in b.dupNums) ar("${cur.row.num}") + " · مكرر في المصدر" else ar("${cur.row.num}")) {
            view = HadithView.List(cur.kit, cur.bab)
        }
    }
}
