/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import zadcore.Jx
import zadcore.Json

/**
 * Proof-contract items ١١٧ (ويكي بيانات) and ١١٨ (مقتطفات ويكيبيديا).
 * Both files are already in the shipped tree and are read verbatim from the pack:
 *  data/wd117.js   -> globalThis.WD117 = {..., "n":139, "entries":[{q,k,g,n,d,w}]}   license CC0-1.0
 *  data/wiki118.js -> window.WIKI118   = {..., "articles":[{id,k,t,cl,u,h,p,rev,rts,f,x,fm}]}  license CC BY-SA 4.0
 * Nothing here writes or edits the text; the license and source URLs travel with the data and are shown on screen.
 */
object Wd117 {
    class Entry(val group: String, val name: String, val desc: String)

    @Volatile private var cached: List<Entry>? = null

    fun entries(): List<Entry> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val out = ArrayList<Entry>(160)
            val vol = "data/wd117.js"
            val js = BookPack.volumeJs(vol)
            // 2026-12-14 (تشخيص main): التست بيقرأ صفر بلا رسالة ولا استثناء. الحاجة دي بترجّع قايمة
            // فاضية من تلات مسارات صامتة (الملف مش مقروء · العلامة مش موجودة · التحليل رمى واتبلع في
            // orNull). السطور دي بتطبع أي مسار منهم اتاخد، وبتخرج في XML التست كـsystem-out.
            println("WD117_LOAD js=" + (if (js == null) "NULL" else js.length.toString()))
            if (js != null) {
                val at = js.indexOf("globalThis.WD117")
                val st = if (at >= 0) js.indexOf('{', at) else -1
                println("WD117_LOAD markerAt=" + at + " braceAt=" + st)
                val root = if (st >= 0) Jx.map(orNull { Json(js.substring(st)).parsePrefix() }) else null
                println("WD117_LOAD root=" + (if (root == null) "NULL" else root.size.toString()) +
                    " entries=" + (Jx.list(root?.get("entries"))?.size ?: -1))
                for (e in Jx.list(root?.get("entries")) ?: emptyList<Any?>()) {
                    val m = Jx.map(e) ?: continue
                    val name = Jx.str(m["n"]) ?: continue
                    out.add(Entry(Jx.str(m["g"]) ?: "", name, Jx.str(m["d"]) ?: ""))
                }
            }
            if (out.isEmpty()) throw IllegalStateException(
                "WD117_VOLUME_EMPTY: " + vol + " — " +
                    (if (js == null) "المجلد مش مقروء من الحزمة (volumeJs رجّع null)" else "المجلد اتقرأ " + js.length + " حرفًا") +
                    " وطلعت صفر مدخل")
            println("WD117_LOAD out=" + out.size)
            cached = out
            return out
        }
    }
}

object Wiki118 {
    class Art(val title: String, val body: String, val source: String)

    @Volatile private var cached: List<Art>? = null

    fun articles(): List<Art> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val out = ArrayList<Art>(80)
            val js = BookPack.volumeJs("data/wiki118.js")
            if (js != null) {
                val at = js.indexOf("window.WIKI118")
                val st = if (at >= 0) js.indexOf('{', at) else -1
                val root = if (st >= 0) Jx.map(orNull { Json(js.substring(st)).parsePrefix() }) else null
                for (e in Jx.list(root?.get("articles")) ?: emptyList<Any?>()) {
                    val m = Jx.map(e) ?: continue
                    val title = Jx.str(m["t"]) ?: continue
                    out.add(Art(title, Jx.str(m["x"]) ?: "", Jx.str(m["h"]) ?: (Jx.str(m["u"]) ?: "")))
                }
            }
            cached = out
            return out
        }
    }
}

/** ١١٧ — ويكي بيانات: أعلام وأماكن وتصنيفات، كل مدخل مع وصفه. */
@Composable
fun Wd117Screen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)

    val es = Wd117.entries()
    // الصفوف بتتبنى مرة لكل قائمة مصادر، مش كل بناء للشاشة.
    val rows = remember(es) { es.map { Row(it.name, it.group.ifBlank { null }, it.desc) } }
    CategoryTemplate(rows, tag = "wd117_cats", d = d, p = p) { listOf(it) }
}

/** ١١٨ — مقتطفات من ويكيبيديا العربية، مع رابط المصدر والترخيص. */
@Composable
fun Wiki118Screen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)

    val asr = Wiki118.articles()
    CategoryTemplate(remember(asr) { asr.map { Row(it.title, null, it.body) } }, tag = "wiki118_cats", d = d, p = p) { r ->
        listOf(r, Row("المصدر: ويكيبيديا العربية — " + "CC BY-SA 4.0", null, r.body?.let { asr.firstOrNull { a -> a.body == it }?.source } ?: ""))
    }
}

/**
 * بند ١٢٠ — ويكاموس العربي (CC BY-SA 4.0). data/wikt120.js = window.ZadWikt120={meta:{...},entries:[{w,d:[...]}]}
 * الملف كائن JS بمفاتيح بلا علامات تنصيص، والقارئ zadcore.Json يقبلها. المحتوى غير مراجَع شرعيًا كما في الشاشة القديمة.
 */
object Wikt120 {
    class Word(val word: String, val defs: List<String>)

    @Volatile private var cached: List<Word>? = null

    fun words(): List<Word> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val out = ArrayList<Word>(160)
            val js = BookPack.volumeJs("data/wikt120.js")
            if (js != null) {
                val at = js.indexOf("window.ZadWikt120")
                val st = if (at >= 0) js.indexOf('{', at) else -1
                val root = if (st >= 0) Jx.map(orNull { Json(js.substring(st)).parsePrefix() }) else null
                for (e in Jx.list(root?.get("entries")) ?: emptyList<Any?>()) {
                    val m = Jx.map(e) ?: continue
                    val w = Jx.str(m["w"]) ?: continue
                    val ds = ArrayList<String>()
                    for (d in Jx.list(m["d"]) ?: emptyList<Any?>()) {
                        val t = Jx.str(d) ?: continue
                        if (t.isNotBlank()) ds.add(t)
                    }
                    out.add(Word(w, ds))
                }
            }
            cached = out
            return out
        }
    }
}

/** ١٢٠ — ويكاموس: كل كلمة مع معانيها من الصفحة. */
@Composable
fun Wikt120Screen() {
    val d = ZadIdentity.current
    val p = zadPalette(d)

    val ws = Wikt120.words()
    // نفس الحكاية: بناء الصفوف مرة واحدة.
    val rows = remember(ws) { ws.map { Row(it.word, "${it.defs.size} معنى", it.defs.joinToString("\n")) } }
    CategoryTemplate(rows, tag = "wikt120_cats", d = d, p = p) { listOf(it) }
}
