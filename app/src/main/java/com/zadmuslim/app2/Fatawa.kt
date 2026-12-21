package com.zadmuslim.app2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

import zadcore.DataJs

/** Typed access to the Ibn Baz fatwa collections (bz, bzd, bzj, bzn). Every shape is checked; a wrong shape returns null (FailClosed). */
class FatwaMeta(val collection: String, val source: String)
class FatwaEntry(val n: Int, val title: String, val file: String, val cat: String)
class Fatwa(val n: Int, val t: String, val q: String, val a: String)

object Fatawa {
    private fun num(x: Any?): Int? = zadcore.Jx.int(x)

    /** DB.<coll>Meta = {"collection": ..., "source": ...}. */
    fun meta(js: String, metaName: String): FatwaMeta? {
        val root = try { DataJs.parse(js, metaName) } catch (e: Exception) { Faults.bad("fatawa.meta", Faults.MSG_FATAWA, e); return null }
        if (root !is Map<*, *>) return null
        val c = root["collection"]; val s = root["source"]
        if (c !is String || s !is String) return null
        return FatwaMeta(c, s)
    }

    /** DB.<coll>Index = [[n, title, file, pos, pageFrom, pageTo, category], ...]. */
    fun index(js: String, idxName: String): List<FatwaEntry>? {
        val root = try { DataJs.parse(js, idxName) } catch (e: Exception) { Faults.bad("fatawa.index", Faults.MSG_FATAWA, e); return null }
        if (root !is List<*>) return null
        val out = ArrayList<FatwaEntry>()
        for (r in root) {
            if (r !is List<*> || r.size < 7) return null
            val n = num(r[0]); val t = r[1]; val f = r[2]; val c = r[6]
            if (n == null || t !is String || f !is String || c !is String) return null
            out.add(FatwaEntry(n, t, f, c))
        }
        return out
    }

    /** One chunk file such as bz_001.js (DB.<coll>["<file>"] = [{"n","t","q","a"}, ...]). */
    fun chunk(js: String, coll: String, file: String): List<Fatwa>? {
        val root = try { DataJs.parse(js, "$coll[\"$file\"]") } catch (e: Exception) { Faults.bad("fatawa.chunk", Faults.MSG_FATAWA, e); return null }
        if (root !is List<*>) return null
        val out = ArrayList<Fatwa>()
        for (r in root) {
            if (r !is Map<*, *>) return null
            val n = num(r["n"]); val t = r["t"]; val q = r["q"]; val a = r["a"]
            if (n == null || t !is String || q !is String || a !is String) return null
            out.add(Fatwa(n, t, q, a))
        }
        return out
    }
}

private sealed class FatwaView {
    object Cats : FatwaView()
    class Items(val cat: String, val rows: List<FatwaEntry>) : FatwaView()
    class Detail(val cat: String, val rows: List<FatwaEntry>, val f: Fatwa?) : FatwaView()
}

/** Template for a fatwa collection: categories -> fatwas -> fatwa (question + answer + source). Attribution lines come from the data file's own meta. */
@Composable
fun FatawaScreen(
    idxJs: String,
    metaName: String,
    idxName: String,
    coll: String,
    tag: String,
    /**
     * 2026-12-21 (طلب محمد): تصفية الأبواب قبل العرض — «قسم النساء» بيستخدمها.
     * `null` = المجموعة كلها زي ما هي (كل المنادين القدامى ما بيتغيّرش عندهم حاجة).
     */
    only: ((String) -> Boolean)? = null,
) {
    val d = ZadIdentity.current
    val p = zadPalette(d)

    val meta = remember { Fatawa.meta(idxJs, metaName) }
    val idx = remember { Fatawa.index(idxJs, idxName) }
    if (meta == null || idx == null) { Text("تعذّر قراءة فهرس المجموعة", Modifier.testTag("${tag}_bad")); return }
    val byCat = remember(only) { idx.filter { only == null || only(it.cat) }.groupBy { it.cat } }
    val cats = remember { byCat.keys.toList() }
    var view by remember { mutableStateOf<FatwaView>(FatwaView.Cats) }
    var cache by remember { mutableStateOf<Pair<String, List<Fatwa>?>>(Pair("", null)) }
    fun load(file: String): List<Fatwa>? {
        if (cache.first == file) return cache.second
        val items = Fatawa.chunk(BookPack.volumeJs("data/$coll/${coll}_$file.js") ?: "", coll, file)
        cache = Pair(file, items)
        return items
    }
    when (val cur = view) {
        is FatwaView.Cats -> ZadListState(
            count = cats.size,
            modifier = Modifier.fillMaxSize(),
            emptyTitle = if (only == null) "مفيش أقسام في هذه المجموعة" else "مفيش أبواب مطابقة في هذه المجموعة",
            emptyBody = "حزمة المحتوى ناقصة — استوردها من الإعدادات",
            emptyAction = { Nav.go("corpusImport", 1) },
            emptyActionLabel = "استورد حزمة المحتوى",
        ) {
        LazyColumn(Modifier.fillMaxSize()) {
            items(cats.size, key = { cats[it] }) { i ->
                val c = cats[i]
                val rows = byCat[c] ?: emptyList()
                ZadListRow(d, p, c, "${rows.size}", tag = "${tag}_cat_$i",
                    onClick = { view = FatwaView.Items(c, rows) }, showDivider = i != cats.size - 1)
            }
        }
        }
        is FatwaView.Items -> Column(Modifier.fillMaxSize()) {
            ZadTextButton({ view = FatwaView.Cats }, Modifier.testTag("${tag}_back")) { Text("الأقسام") }
            LazyColumn {
                items(cur.rows.size, key = { cur.rows[it].n }) { i ->
                    val e = cur.rows[i]
                    ZadListRow(d, p, e.title.ifBlank { "فتوى ${e.n}" }, tag = "${tag}_item_$i",
                        onClick = {
                            val f = load(e.file)?.firstOrNull { it.n == e.n }
                            view = FatwaView.Detail(cur.cat, cur.rows, f)
                        }, showDivider = i != cur.rows.size - 1)
                }
            }
        }
        is FatwaView.Detail -> Column(Modifier.fillMaxSize()) {
            ZadTextButton({ view = FatwaView.Items(cur.cat, cur.rows) }, Modifier.testTag("${tag}_back2")) { Text(cur.cat) }
            val f = cur.f
            if (f == null) Text("ملف بيانات هذه الفتوى غير متاح الآن", Modifier.testTag("${tag}_missing"))
            else {
                Text(f.t.ifBlank { "فتوى ${f.n}" }, style = ZadStyle(ZadIdentity.Role.TITLE, d), modifier = Modifier.testTag("${tag}_title"))
                LazyColumn {
                    item(key = "q") { Text(f.q, Modifier.testTag("${tag}_q")) }
                    item(key = "a") { Text(f.a, Modifier.testTag("${tag}_a")) }
                    item(key = "src") {
                        Text(meta.collection, style = ZadStyle(ZadIdentity.Role.CAPTION, d), modifier = Modifier.testTag("${tag}_coll"))
                        Text(meta.source, style = ZadStyle(ZadIdentity.Role.CAPTION, d), modifier = Modifier.testTag("${tag}_src"))
                    }
                }
            }
        }
    }
}
