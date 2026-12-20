/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

import java.io.File

/** Parses "DB.<name>=<literal>;" out of a data js file (also takes the last statement if the file has several). */
object DataJs {
    fun parse(js: String, name: String): Any? {
        val k = js.indexOf("DB.$name=")
        if (k < 0) throw JsonError("DB.$name is missing from a " + js.length + "-char file")
        return Json(js.substring(k + "DB.$name=".length)).parsePrefix()
    }
    fun load(f: File, name: String) = parse(f.readText(), name)
}

/** Port of g2h from app.js (Umm al-Qura table). Returns hy, hm, hd or null when before the anchor. */
object Hijri {
    class Table(val anchor: Long, val baseYear: Int, val months: IntArray)
    // Every cast here used to be bare: a truncated table file threw ClassCastException with no field name (V72).
    fun table(v: Any?): Table {
        val m = v as? Map<*, *> ?: throw JsonError("umalqura table is " + (v?.javaClass?.simpleName ?: "null") + ", not an object")
        fun num(k: String) = (m[k] as? Number)?.toDouble() ?: throw JsonError("umalqura: '" + k + "' is missing or not a number")
        val months = (m["months"] as? List<*>) ?: throw JsonError("umalqura: 'months' is missing or not a list")
        val arr = months.map { (it as? Number)?.toInt() ?: throw JsonError("umalqura: a month length is not a number") }.toIntArray()
        // The shipped table is the whole Umm al-Qura run: 540 month lengths, 1437-1481 AH (measured from
        // assets/hijri.js: anchor 1444780800000, baseYear 1437, months has 540 entries, each 29 or 30).
        // g2h already walks across years (baseYear + mi / 12), so a 12-only guard rejected the good file,
        // left Data.hij uninitialised and broke both the hijri screen probe and the hijri date label.
        if (arr.size < 12 || arr.size % 12 != 0) throw JsonError("umalqura: " + arr.size + " month lengths, expected a multiple of 12")
        return Table(num("anchor").toLong(), num("baseYear").toInt(), arr)
    }
    private fun utcDays(y: Int, m: Int, d: Int): Long = java.time.LocalDate.of(y, m, d).toEpochDay() * 86400000L
    fun g2h(t: Table, y: Int, m: Int, d: Int): IntArray? {
        var diff = Math.floorDiv(utcDays(y, m, d) - t.anchor, 86400000L).toInt()
        if (diff < 0) return null
        var mi = 0
        while (mi < t.months.size && diff >= t.months[mi]) { diff -= t.months[mi]; mi++ }
        if (mi >= t.months.size) return null
        return intArrayOf(t.baseYear + mi / 12, mi % 12 + 1, diff + 1)
    }
}

/** Every top-level "DB.a.b = literal" assignment in a data js file, merged into a nested map (DB.content.x -> content -> x). Skips "DB.x=DB.x||{}" style lines. */
object DataAll {
    private val re = Regex("(?m)^DB\\.([A-Za-z0-9_.\\[\\]]+)\\s*=\\s*")
    private val reGlobal = Regex("(?m)^(?:window\\.)?([A-Z][A-Z0-9_]{2,})\\s*=\\s*")
    /** [onError] receives the key whose value failed to parse: a content key used to vanish with no trace (G14). */
    fun parse(js: String, into: MutableMap<String, Any?> = LinkedHashMap(), onError: ((String, Throwable) -> Unit)? = null): MutableMap<String, Any?> {
        for (m in re.findAll(js)) {
            val start = m.range.last + 1
            if (start >= js.length || js[start] !in "[{\"'-0123456789") continue
            val v = Json(js.substring(start)).parsePrefix()
            val segs = m.groupValues[1].split(".")
            var curAny: Any? = into
            for ((si, seg) in segs.withIndex()) {
                val name = seg.substringBefore("["); val idxs = Regex("\\[(\\d+)\\]").findAll(seg).map { it.groupValues[1].toInt() }.toList()
                val mm = curAny as? MutableMap<String, Any?> ?: continue
                val last = si == segs.size - 1
                if (idxs.isEmpty()) { if (last) { mm[name] = v } else curAny = mm.getOrPut(name) { LinkedHashMap<String, Any?>() } }
                else { var l = mm[name] as? MutableList<Any?> ?: continue
                    for ((k, ix) in idxs.withIndex()) { if (last && k == idxs.size - 1) l[ix] = v else { val e = l[ix]; if (e is MutableList<*>) { l = e as? MutableList<Any?> ?: break } else curAny = e } } }
            }
        }
        // Data files may also assign a bare global object (window.HAD_ARBAEEN = {...}). Keep that shape parseable too.
        for (m in reGlobal.findAll(js)) {
            val start = m.range.last + 1
            if (start >= js.length || js[start] !in "[{\"'-0123456789") continue
            try { into[m.groupValues[1]] = Json(js.substring(start)).parsePrefix() }
            catch (e: Throwable) { onError?.invoke(m.groupValues[1], e) }
        }
        return into
    }
}
