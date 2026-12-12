/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import zadcore.Json
import zadcore.Jx

/**
 * Reader for the books that ship as plain data files rather than as the catalogue's lzma volumes.
 * Every shape is declared in the catalogue (`shape` + `glob` + `files`), so nothing here guesses: a file whose
 * payload is not the shape the catalogue promises returns null and the screen says so. FailClosed throughout.
 */
object Direct {
    // V65: ترتيب بالوصول (accessOrder=true) عشان الإخلاء يشيل الأقل استخدامًا مش الأقدم إدخالًا.
    private val cache = LinkedHashMap<String, Any?>(8, 0.75f, true)
    /** Which file (and which key inside it) backs each volume, for the shapes that split a book across files. */
    private val volSrc = HashMap<String, String>()
    private const val CACHE_MAX = 4

    private fun payload(file: String, marker: String): Any? {
        val hit = cache[file + "|" + marker]
        if (hit != null) return hit
        val js = BookPack.volumeJs(file) ?: return null
        val at = js.indexOf(marker)
        if (at < 0) return null
        val v = try { Json(js.substring(at + marker.length)).parsePrefix() } catch (e: Exception) { Faults.bad("direct.payload", Faults.MSG_BOOK, e); return null }
        // V65: الكاش لما يمتلى كان بيتمسح كله ⇒ أي كتاب بيتنقل بين أكتر من ٤ ملفات كان بيعيد قراءة
        // وتحليل الملف كامل كل مرة. بنشيل الأقل استخدامًا (أول عنصر في LinkedHashMap بترتيب الوصول).
        if (cache.size >= CACHE_MAX) { val it2 = cache.entries.iterator(); if (it2.hasNext()) { it2.next(); it2.remove() } }
        cache[file + "|" + marker] = v
        return v
    }

    /** The JS expression that holds a file's payload, built from the catalogue's shape and glob. */
    private fun marker(b: OiBook, file: String): String = when (b.shape) {
        "had", "mapdata", "zm" -> "window." + b.glob + "="
        "dp" -> "DB.dp["
        else -> "DB." + b.glob + "="
    }

    /** Files that assign one key at a time — `DB.asd[1]=…`, `DB.bz["001"]=…`, `DB.dp["name"]=…` — are not one JSON
     *  value after a single marker; each assignment carries its own payload. Collect them keyed by their own key. */
    private fun indexed(b: OiBook, file: String): Map<String, Any?>? {
        val js = BookPack.volumeJs(file) ?: return null
        val out = LinkedHashMap<String, Any?>()
        val head = if (js.contains("DB." + b.glob + "[")) "DB." + b.glob + "[" else b.glob + "["
        var i = 0
        while (i < js.length) {
            val at = js.indexOf(head, i)
            if (at < 0) break
            var p = at + head.length
            var key: String? = null
            if (p < js.length && js[p] == '"') {
                val e = js.indexOf('"', p + 1)
                if (e > p) { key = js.substring(p + 1, e); p = e + 1 }
            } else {
                val st = p
                while (p < js.length && js[p].isDigit()) p++
                if (p > st) key = js.substring(st, p)
            }
            if (key == null || p + 1 >= js.length || js[p] != ']' || js[p + 1] != '=') { i = at + head.length; continue }
            val v = try { Json(js.substring(p + 2)).parsePrefix() } catch (e: Exception) { Faults.bad("direct.indexed", Faults.MSG_BOOK, e); null }
            if (v != null) out[key] = v
            i = p + 2
        }
        return if (out.isEmpty()) null else out
    }

    private fun root(b: OiBook, file: String): Any? {
        val p = payload(file, marker(b, file))
        if (p is Map<*, *> || p is List<*>) return p
        val m = indexed(b, file) ?: return p
        // A dp file carries one book per file; its meta and secs are the value itself.
        if ((b.shape == "dp" || b.shape == "zm") && m.size == 1) return m.values.first()
        return m
    }

    private fun arr(v: Any?): List<Any?>? = Jx.list(v)

    /** Volume list. A shape that has no natural parts is one volume named after the book. */
    fun volumes(b: OiBook): List<BookVolume>? {
        val files = b.files
        if (files.isEmpty()) return null
        val out = ArrayList<BookVolume>()
        when (b.shape) {
            "had" -> {
                val m = Jx.map(root(b, files[0])) ?: return null
                val kits = Jx.strings(m["kits"]) ?: return null
                for ((i, k) in kits.withIndex()) out.add(BookVolume(i, k, hadTitles(m, i)))
            }
            "verses" -> {
                val l = Jx.list(root(b, files[0])) ?: return null
                out.add(BookVolume(1, b.name, l.map { verseTitle(it) }))
            }
            "vols", "fatwa" -> {
                for (f in files) {
                    val m = Jx.map(root(b, f)) ?: continue
                    for (k in m.keys) {
                        val name = Jx.str(k) ?: continue
                        val arr = Jx.list(m[name]) ?: continue
                        volSrc[b.key + "|" + (out.size + 1)] = f + "\u0000" + name
                        out.add(BookVolume(out.size + 1, "الجزء " + name.trimStart('0'), arr.map { entryTitle(it) }))
                    }
                }
            }
            "zm" -> {
                for ((i, f) in files.withIndex()) {
                    val l = arr(root(b, f)) ?: continue
                    out.add(BookVolume(i + 1, b.name + if (files.size > 1) " — " + (i + 1) else "", emptyList()))
                }
            }
            "dp" -> {
                for ((i, f) in files.withIndex()) {
                    val m = Jx.map(root(b, f)) ?: continue
                    val meta = Jx.map(m["meta"])
                    val title = Jx.str(meta?.get("title")) ?: b.name
                    val secs = secsOf(m) ?: continue
                    out.add(BookVolume(i + 1, title + if (files.size > 1) " — " + (i + 1) else "", secs.map { it.title }))
                }
            }
            "nested" -> {
                val l = arr(root(b, files[0])) ?: return null
                for ((i, g) in l.withIndex()) {
                    val inner = Jx.list(g) ?: continue
                    out.add(BookVolume(i + 1, "القسم " + (i + 1), inner.map { pairTitle(it) }))
                }
            }
            "suras" -> {
                val m = Jx.map(root(b, files[0])) ?: return null
                val suras = Jx.list(m["suras"]) ?: return null
                for (s in suras) {
                    val sm = Jx.map(s) ?: continue
                    val n = Jx.int(sm["n"]) ?: continue
                    val ayahs = Jx.list(sm["a"]) ?: continue
                    out.add(BookVolume(n, "سورة " + n, ayahs.map { pairTitle(it) }))
                }
            }
            "riyad" -> {
                val m = Jx.map(root(b, files[0])) ?: return null
                val chs = Jx.list(m["chapters"]) ?: return null
                for (c in chs) {
                    val cm = Jx.map(c) ?: continue
                    val id = Jx.int(cm["id"]) ?: continue
                    val title = Jx.str(cm["title"]) ?: ""
                    out.add(BookVolume(id, title, emptyList()))
                }
            }
            "mutun" -> {
                val l = arr(root(b, files[0])) ?: return null
                for ((i, x) in l.withIndex()) {
                    val m = Jx.map(x) ?: continue
                    out.add(BookVolume(i + 1, Jx.str(m["title"]) ?: b.name, emptyList()))
                }
            }
            "blocks" -> {
                val l = arr(root(b, files[0])) ?: return null
                for ((i, x) in l.withIndex()) {
                    val m = Jx.map(x) ?: continue
                    out.add(BookVolume(i + 1, Jx.str(m["title"]) ?: b.name, emptyList()))
                }
            }
            "group" -> {
                for ((i, part) in b.parts.withIndex()) {
                    val nm = part.substringAfter('|', part)
                    out.add(BookVolume(i + 1, nm, emptyList()))
                }
            }
            else -> out.add(BookVolume(1, b.name, emptyList()))
        }
        return if (out.isEmpty()) null else out
    }

    /** Sections of one volume. */
    /** النص بيتعرض بعد تمرير ماركرات القالب عليه — الملف على القرص ما بيتغيّرش (Markers). */
    fun sections(b: OiBook, vol: BookVolume): List<BookSection>? =
        // القصّ قبل resolve (نفس سبب OiLib.sections).
        sectionsRaw(b, vol)?.mapIndexed { i, s -> Markers.resolve(Footnotes.cut(b.key, vol.id, i, s)) }

    private fun sectionsRaw(b: OiBook, vol: BookVolume): List<BookSection>? {
        val files = b.files
        if (files.isEmpty()) return null
        return when (b.shape) {
            "had" -> {
                val m = Jx.map(root(b, files[0])) ?: return null
                val hadiths = Jx.list(m["h"]) ?: return null
                val babs = Jx.strings(m["babs"]) ?: emptyList()
                val out = ArrayList<BookSection>()
                for (row in hadiths) {
                    val r = Jx.list(row) ?: continue
                    if (r.size < 4) continue
                    val kit = Jx.int(r[1]) ?: continue
                    if (kit != vol.id) continue
                    val n = Jx.int(r[0]) ?: 0
                    val bab = Jx.int(r[2])?.let { babs.getOrNull(it) } ?: ""
                    val text = Jx.str(r[3]) ?: continue
                    val title = "حديث " + n + (if (bab.isNotEmpty()) " — " + bab else "")
                    out.add(BookSection(title, text))
                }
                out
            }
            "vols", "fatwa" -> {
                val src = volSrc[b.key + "|" + vol.id]
                val f = src?.substringBefore('\u0000') ?: files.getOrNull(vol.id - 1) ?: files.firstOrNull() ?: return null
                val want = src?.substringAfter('\u0000', "") ?: ""
                val m = Jx.map(root(b, f)) ?: return null
                val key = if (want.isNotEmpty() && m.containsKey(want)) want
                          else m.keys.mapNotNull { Jx.str(it) }.getOrNull(vol.id - 1) ?: return null
                val arr = Jx.list(m[key]) ?: return null
                arr.mapNotNull { entrySection(it) }
            }
            "dp" -> {
                val f = files.getOrNull(vol.id - 1) ?: return null
                val m = Jx.map(root(b, f)) ?: return null
                secsOf(m)
            }
            "verses" -> {
                val l = Jx.list(root(b, files[0])) ?: return null
                l.mapNotNull { verseSection(it) }
            }
            "secs" -> {
                val l = arr(root(b, files[0])) ?: return null
                l.mapNotNull { x -> val m = Jx.map(x) ?: return@mapNotNull null; BookSection(Jx.str(m["t"]) ?: "", Jx.str(m["x"]) ?: "") }
            }
            "stages" -> {
                val l = arr(root(b, files[0])) ?: return null
                val out = ArrayList<BookSection>()
                for (st in l) {
                    val sm = Jx.map(st) ?: continue
                    val stage = Jx.str(sm["stage"]) ?: ""
                    val its = Jx.list(sm["items"]) ?: continue
                    for (it in its) {
                        val im = Jx.map(it) ?: continue
                        val t = Jx.str(im["t"]) ?: ""
                        val d = Jx.str(im["d"]) ?: ""
                        val s = Jx.str(im["s"]) ?: ""
                        out.add(BookSection(if (stage.isEmpty()) t else stage + " — " + t, if (s.isEmpty()) d else d + "\n\n" + s))
                    }
                }
                out
            }
            "nested" -> {
                val l = arr(root(b, files[0])) ?: return null
                val g = l.getOrNull(vol.id - 1) ?: return null
                Jx.list(g)?.mapNotNull { p -> val ps = Jx.strings(p) ?: return@mapNotNull null; if (ps.size < 2) null else BookSection(ps[0], ps[1]) }
            }
            "terms" -> {
                val l = arr(root(b, files[0])) ?: return null
                l.mapNotNull { x -> val m = Jx.map(x) ?: return@mapNotNull null; BookSection(Jx.str(m["t"]) ?: "", Jx.str(m["m"]) ?: "") }
            }
            "blocks" -> {
                val l = arr(root(b, files[0])) ?: return null
                val book = Jx.map(l.getOrNull(vol.id - 1)) ?: return null
                val blocks = Jx.list(book["blocks"]) ?: return null
                blocks.mapNotNull { x ->
                    val m = Jx.map(x) ?: return@mapNotNull null
                    val t = Jx.str(m["t"]) ?: ""
                    val xs = Jx.strings(m["x"]) ?: emptyList()
                    BookSection(t, xs.joinToString("\n\n"))
                }
            }
            "texts" -> {
                val m = Jx.map(root(b, files[0])) ?: return null
                val t = Jx.strings(m["texts"]) ?: return null
                t.mapIndexed { i, s -> BookSection("مقطع " + (i + 1), s) }
            }
            "ayah" -> ayahSections(b, files[0]) { _, v -> Jx.str(v) ?: "" }
            "ayahwords" -> ayahSections(b, files[0]) { _, v ->
                val l = Jx.list(v) ?: return@ayahSections ""
                l.mapNotNull { e ->
                    val m = Jx.map(e) ?: return@mapNotNull null
                    val w = Jx.str(m["w"]) ?: ""
                    val mean = Jx.str(m["m"]) ?: Jx.str(m["t"]) ?: ""
                    if (w.isEmpty() && mean.isEmpty()) null else w + ": " + mean
                }.joinToString("\n\n")
            }
            "qiraat" -> ayahSections(b, files[0]) { _, v ->
                val l = Jx.list(v) ?: return@ayahSections ""
                l.mapNotNull { e ->
                    val m = Jx.map(e) ?: return@mapNotNull null
                    val w = Jx.str(m["w"]) ?: ""
                    val t = Jx.str(m["t"]) ?: ""
                    val q = Jx.strings(m["q"])?.joinToString("، ") ?: ""
                    w + "\n" + t + (if (q.isEmpty()) "" else "\n[" + q + "]")
                }.joinToString("\n\n")
            }
            "suras" -> {
                val m = Jx.map(root(b, files[0])) ?: return null
                val suras = Jx.list(m["suras"]) ?: return null
                val sura = suras.firstOrNull { Jx.int(Jx.map(it)?.get("n") ?: null) == vol.id } ?: return null
                val ayahs = Jx.list(Jx.map(sura)?.get("a")) ?: return null
                ayahs.mapNotNull { p ->
                    val ps = Jx.list(p) ?: return@mapNotNull null
                    if (ps.size < 2) return@mapNotNull null
                    val n = Jx.int(ps[0]) ?: 0
                    BookSection("آية " + ar(n), Jx.str(ps[1]) ?: "")
                }
            }
            "riyad" -> {
                val m = Jx.map(root(b, files[0])) ?: return null
                val hadiths = Jx.list(m["hadiths"]) ?: return null
                hadiths.mapNotNull { h ->
                    val hm = Jx.map(h) ?: return@mapNotNull null
                    if ((Jx.int(hm["ch"]) ?: -1) != vol.id) return@mapNotNull null
                    BookSection("حديث " + (Jx.int(hm["id"]) ?: 0), Jx.str(hm["t"]) ?: "")
                }
            }
            "mutun" -> {
                val l = arr(root(b, files[0])) ?: return null
                val book = Jx.map(l.getOrNull(vol.id - 1)) ?: return null
                val its = Jx.list(book["items"]) ?: return null
                its.mapNotNull { x ->
                    val m = Jx.map(x) ?: return@mapNotNull null
                    val n = Jx.int(m["n"]) ?: 0
                    val w = Jx.str(m["w"]) ?: ""
                    BookSection((if (w.isEmpty()) "" else w + " — ") + n, Jx.str(m["t"]) ?: "")
                }
            }
            "zm" -> {
                val l = arr(root(b, files.getOrNull(vol.id - 1) ?: files[0])) ?: return null
                l.mapNotNull { x ->
                    val m = Jx.map(x) ?: return@mapNotNull null
                    val body = Jx.str(m["t"]) ?: Jx.strings(m["t"])?.joinToString(" ") ?: ""
                    BookSection(Jx.str(m["s"]) ?: "", body)
                }
            }
            "mapdata" -> {
                val m = Jx.map(root(b, files[0])) ?: return null
                val evs = Jx.list(m["events"]) ?: return null
                evs.mapNotNull { x ->
                    val e = Jx.map(x) ?: return@mapNotNull null
                    val n = Jx.str(e["n"]) ?: ""
                    val y = Jx.int(e["y"])
                    val p = Jx.str(e["p"]) ?: ""
                    val d = Jx.str(e["d"]) ?: ""
                    val src = Jx.str(e["src"]) ?: ""
                    BookSection(n + (if (y == null) "" else " — السنة " + y),
                        d + (if (p.isEmpty()) "" else "\nالمكان: " + p) + (if (src.isEmpty()) "" else "\nالمصدر: " + src))
                }
            }
            "group" -> {
                val part = b.parts.getOrNull(vol.id - 1) ?: return null
                val key = part.substringBefore('|')
                Oi.sections(OiBook(key, b.cat, b.name, "", "", b.lic, 1, null), 1)
            }
            else -> null
        }
    }

    private fun ayahSections(b: OiBook, file: String, body: (String, Any?) -> String): List<BookSection>? {
        val m = Jx.map(root(b, file)) ?: return null
        val out = ArrayList<BookSection>()
        for ((k, v) in m) {
            val key = Jx.str(k) ?: continue
            val text = body(key, v)
            if (text.isNotBlank()) out.add(BookSection(key, text))
        }
        return out
    }

    /** عنوان قصيدة: حقل `t`، ولو مش موجود أول شطر. */
    private fun verseTitle(v: Any?): String {
        val m = Jx.map(v) ?: return ""
        val t = Jx.str(m["t"])
        if (!t.isNullOrEmpty()) return t
        val l = Jx.list(m["v"])
        val first = l?.firstOrNull()
        return Jx.strings(first)?.firstOrNull() ?: ""
    }

    /** قصيدة = سيكشن واحد: العنوان `t`، والمتن أزواج [صدر, عجز] كل زوج في سطر. */
    private fun verseSection(v: Any?): BookSection? {
        val m = Jx.map(v) ?: return null
        val title = verseTitle(v)
        val rows = Jx.list(m["v"]) ?: return BookSection(title, "")
        val body = StringBuilder()
        for (r in rows) {
            val ps = Jx.strings(r) ?: continue
            if (ps.isEmpty()) continue
            if (body.isNotEmpty()) body.append('\n')
            body.append(ps.joinToString("   "))
        }
        return BookSection(title, body.toString())
    }

    private fun secsOf(m: Map<*, *>): List<BookSection>? {
        val secs = Jx.list(m["secs"]) ?: Jx.list(m["verses"]) ?: return null
        val out = ArrayList<BookSection>()
        for (s in secs) {
            val l = Jx.list(s)
            if (l != null) { val ps = Jx.strings(l) ?: continue; if (ps.size >= 2) out.add(BookSection(ps[0], ps[1])); continue }
            val sm = Jx.map(s) ?: continue
            out.add(BookSection(Jx.str(sm["t"]) ?: "", Jx.str(sm["x"]) ?: ""))
        }
        return if (out.isEmpty()) null else out
    }

    private fun hadTitles(m: Map<*, *>, kit: Int): List<String> {
        val hadiths = Jx.list(m["h"]) ?: return emptyList()
        val babs = Jx.strings(m["babs"]) ?: emptyList()
        val out = ArrayList<String>()
        for (row in hadiths) {
            val r = Jx.list(row) ?: continue
            if (r.size < 4) continue
            if ((Jx.int(r[1]) ?: -1) != kit) continue
            val bab = Jx.int(r[2])?.let { babs.getOrNull(it) } ?: ""
            out.add(if (bab.isEmpty()) "حديث " + (Jx.int(r[0]) ?: 0) else "حديث " + (Jx.int(r[0]) ?: 0) + " — " + bab)
        }
        return out
    }

    private fun pairTitle(v: Any?): String {
        val l = Jx.list(v) ?: return ""
        return Jx.str(l.getOrNull(0)) ?: ""
    }

    private fun entryTitle(v: Any?): String {
        val m = Jx.map(v)
        if (m != null) return Jx.str(m["t"]) ?: ""
        return pairTitle(v)
    }

    /** علامة «|» في نصوص OpenITI فاصل أقسام في الترميز، مش حرف في المتن. لو وصلت للشاشة بتظهر
     *  كخط عمودي في وسط الصفحة — قِيس على ١١٤٣ مدخلًا من أسد الغابة (١٠ ديسمبر ٢٠٢٦). بتتحول لسطر جديد
     *  فتفصل الفقرات بدل ما تبان حرفًا. */
    /** أسطر واجهة مشغّل الصوت اللي بتتلزق في نص مصدر مسحوب من موقع (فتوى data/bz/bz_005.js · المدخل n=3813).
     *  المطابقة على السطر كامل بعد trim — أي سطر فيه كلمة زيادة ما بيتشالش، فمفيش خطر على نص شرعي. */
    private val SCRAPER_CHROME = setOf(
        "play", "max volume", "play max volume", "تحميل المادة", "play max volume تحميل المادة"
    )

    private fun bodyText(s: String): String {
        val a = if (s.contains('|')) s.replace("|", "\n").replace(Regex("\n{3,}"), "\n\n").trim('\n') else s
        if (!a.contains("play") && !a.contains("max volume") && !a.contains("تحميل المادة")) return a
        val lines = a.split('\n')
        val kept = lines.filter { it.trim() !in SCRAPER_CHROME }
        if (kept.size == lines.size) return a
        return kept.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim('\n')
    }

    private fun entrySection(v: Any?): BookSection? {
        val l = Jx.list(v)
        if (l != null) {
            val ps = Jx.strings(l) ?: return null
            return if (ps.size >= 2) BookSection(bodyText(ps[0]), bodyText(ps[1])) else null
        }
        val m = Jx.map(v) ?: return null
        val t = Jx.str(m["t"]) ?: ""
        val q = Jx.str(m["q"])
        val a = Jx.str(m["a"])
        if (q != null || a != null) return BookSection(bodyText(t), bodyText((q ?: "") + (if (a != null) "\n\n" + a else "")))
        val c = Jx.str(m["c"])
        if (c != null) return BookSection(bodyText(t), bodyText(c))
        val s = Jx.str(m["s"])
        if (s != null) return BookSection(bodyText(t), bodyText(s))
        val x = Jx.str(m["x"])
        if (x != null) return BookSection(bodyText(t), bodyText(x))
        return null
    }
}
