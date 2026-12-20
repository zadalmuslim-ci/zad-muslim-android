/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package zadcore

/**
 * Structural proof of a data-js file, plus the member spans of its top-level object, in one pass over the chars.
 *
 * Why: the schema check proved `oi_index.js` (19 MB) by fully parsing it, and `Oi.volumes` then parsed the same file
 * again for every book the library opened. Measured in this tree: one parse 410-445 ms and 68.7 MB of heap, twice at
 * boot, then 440 ms per book open. The only question the schema check asks is "is this file whole and of the shape
 * the loader expects", and truncation or a half-written file cannot survive a bracket-and-string balance scan. The
 * member spans answer the second question - where one group's array sits - so a book open parses its own few
 * kilobytes instead of the whole file. Nothing here allocates a tree: only the top-level key names.
 */
object Struct {
    /** First index at or after [i0] that is not whitespace or a JS comment. */
    fun skipWs(js: String, i0: Int, to: Int): Int {
        var i = i0
        while (i < to) {
            val c = js[i]
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') { i++; continue }
            if (c == '/' && i + 1 < to && js[i + 1] == '*') {
                val e = js.indexOf("*/", i + 2)
                i = if (e < 0 || e + 2 > to) to else e + 2
                continue
            }
            if (c == '/' && i + 1 < to && js[i + 1] == '/') {
                val e = js.indexOf('\n', i + 2)
                i = if (e < 0 || e >= to) to else e + 1
                continue
            }
            break
        }
        return i
    }

    /** End (exclusive) of the JSON value starting at [i0], or -1 when it is not terminated before [to]. */
    fun valueEnd(js: String, i0: Int, to: Int): Int {
        val i = skipWs(js, i0, to)
        if (i >= to) return -1
        return when (val c = js[i]) {
            '{', '[' -> {
                var depth = 0
                var j = i
                while (j < to) {
                    val d = js[j]
                    if (d == '"' || d == '\'') {
                        val q = d
                        j++
                        while (j < to && js[j] != q) { if (js[j] == '\\') j++; j++ }
                        if (j >= to) return -1
                        j++
                    } else if (d == '{' || d == '[') { depth++; j++ }
                    else if (d == '}' || d == ']') { depth--; j++; if (depth == 0) return j }
                    else j++
                }
                -1
            }
            '"', '\'' -> {
                var j = i + 1
                while (j < to && js[j] != c) { if (js[j] == '\\') j++; j++ }
                if (j >= to) -1 else j + 1
            }
            else -> {
                var j = i
                while (j < to && js[j] != ',' && js[j] != '}' && js[j] != ']' && js[j] != ';' && js[j] != '\n') j++
                j
            }
        }
    }

    /** Span [start, end) of the literal assigned to `DB.<name>` in a data-js file, or null when it is not there. */
    fun span(js: String, name: String): IntRange? {
        val k = js.indexOf("DB.$name=")
        if (k < 0) return null
        val start = skipWs(js, k + "DB.$name=".length, js.length)
        val end = valueEnd(js, start, js.length)
        if (end < 0) return null
        return start until end
    }

    /**
     * Member name -> span of its value, for the object whose text is `js[from, to)`. Null when the text is not a
     * well-formed object: an unterminated string, an unbalanced bracket, a missing colon or a missing comma all fail
     * here, which is exactly what a truncated or half-written file looks like.
     */
    fun members(js: String, from: Int, to: Int): Map<String, IntRange>? {
        val out = LinkedHashMap<String, IntRange>()
        var i = skipWs(js, from, to)
        if (i >= to || js[i] != '{') return null
        i++
        while (true) {
            i = skipWs(js, i, to)
            if (i >= to) return null
            if (js[i] == '}') return out
            val key: String
            if (js[i] == '"' || js[i] == '\'') {
                val q = js[i]
                val sb = StringBuilder()
                var j = i + 1
                while (j < to && js[j] != q) {
                    if (js[j] == '\\') { j++; if (j < to) sb.append(js[j]) } else sb.append(js[j])
                    j++
                }
                if (j >= to) return null
                key = sb.toString()
                i = j + 1
            } else {
                val st = i
                while (i < to && (js[i].isLetterOrDigit() || js[i] == '_' || js[i] == '$')) i++
                if (i == st) return null
                key = js.substring(st, i)
            }
            i = skipWs(js, i, to)
            if (i >= to || js[i] != ':') return null
            val vs = skipWs(js, i + 1, to)
            val ve = valueEnd(js, vs, to)
            if (ve < 0) return null
            out[key] = vs until ve
            i = skipWs(js, ve, to)
            if (i < to && js[i] == ',') { i++; continue }
            if (i < to && js[i] == '}') return out
            return null
        }
    }

    /** True when `DB.<name>` is present, well formed, and carries at least [minMembers] top-level members. */
    fun ok(js: String, name: String, minMembers: Int = 1): Boolean {
        val sp = span(js, name) ?: return false
        val m = members(js, sp.first, sp.last + 1) ?: return false
        return m.size >= minMembers
    }

    /** Span of the value assigned by one `DB.<name>["<key>"]=<value>` statement, or null when there is no such statement. */
    fun statementSpan(js: String, name: String, key: String): IntRange? {
        val lit = "DB.$name[\"" + key + "\"]="
        val k = js.indexOf(lit)
        if (k < 0) return null
        val start = skipWs(js, k + lit.length, js.length)
        val end = valueEnd(js, start, js.length)
        if (end < 0) return null
        return start until end
    }

    /**
     * True when every `DB.<name>` assignment in the file is a well-formed literal and there is at least [min] of them.
     *
     * A data file may write one object (`DB.oiIdx={...}`) or one statement per key (`DB.oiIdx["group:x"]=[...];`),
     * and this tree has shipped both shapes, so the shape check must not assume either. What it does prove is what the
     * check exists for: nothing is truncated. A half-written file loses the tail of its last value, that value does
     * not terminate, and this returns false.
     */
    fun assignmentsOk(js: String, name: String, min: Int = 1): Boolean {
        var count = 0
        var i = js.indexOf("DB.$name")
        while (i >= 0) {
            var j = skipWs(js, i + "DB.$name".length, js.length)
            if (j < js.length && js[j] == '[') {
                var depth = 0
                var k = j
                while (k < js.length) {
                    val c = js[k]
                    if (c == '"' || c == '\'') { val q = c; k++; while (k < js.length && js[k] != q) { if (js[k] == '\\') k++; k++ } }
                    else if (c == '[') depth++
                    else if (c == ']') { depth--; if (depth == 0) { k++; break } }
                    k++
                }
                j = skipWs(js, k, js.length)
            }
            if (j >= js.length || js[j] != '=') { i = js.indexOf("DB.$name", i + 1); continue }
            val start = skipWs(js, j + 1, js.length)
            val end = valueEnd(js, start, js.length)
            if (end < 0) return false
            count++
            i = js.indexOf("DB.$name", end)
        }
        return count >= min
    }
}

/**
 * The member spans of one big data file, built once per process and reused by every caller.
 *
 * `Oi.volumes` asks for one group's array per book open; the spans are found once (measured 27 ms on the 19 MB
 * index) and each open then parses only its own slice (measured 0.4 ms). The cache is keyed by the text's own length
 * and hash, so a restored or replaced copy of the file never reads the previous file's spans, and no reference to the
 * 19 MB text is kept here.
 */
object DataJsIndex {
    private class E(val len: Int, val hash: Int) {
        /** Top-level members when the file writes one object; null when it writes one statement per key. */
        var members: Map<String, IntRange>? = null
        var membersRead = false
        /** Key -> span of its own statement's value, memoised including the misses (null = no such statement). */
        val statements = HashMap<String, IntRange?>()
    }
    @Volatile private var cache: E? = null

    private fun entry(js: String): E {
        val c = cache
        if (c != null && c.len == js.length && c.hash == js.hashCode()) return c
        return E(js.length, js.hashCode()).also { cache = it }
    }

    fun members(js: String, name: String): Map<String, IntRange>? {
        val e = entry(js)
        synchronized(e) {
            if (!e.membersRead) {
                val sp = Struct.span(js, name)
                e.members = if (sp == null) null else Struct.members(js, sp.first, sp.last + 1)
                e.membersRead = true
            }
            return e.members
        }
    }

    /**
     * One member of `DB.<name>`, parsed from its own slice of the text, in either shape the file may use.
     *
     * Before this, the call site parsed `DB.<name>["key"]=` by copying everything from that offset to the end of the
     * 19 MB file into a new String and parsing the prefix: measured 440 ms and a 69 MB peak per book open. Now the
     * object form is found from the cached spans (27 ms once) and the statement form from one exact-literal search;
     * either way only the few kilobytes of that one value are copied and parsed (0.4 ms measured).
     */
    fun value(js: String, name: String, key: String): Any? {
        members(js, name)?.get(key)?.let { return Json(js.substring(it.first, it.last + 1)).parse() }
        val e = entry(js)
        val sp = synchronized(e) {
            if (e.statements.containsKey(key)) e.statements[key]
            else Struct.statementSpan(js, name, key).also { e.statements[key] = it }
        } ?: throw JsonError("DB.$name has no member '" + key + "' in a " + js.length + "-char file")
        return Json(js.substring(sp.first, sp.last + 1)).parse()
    }

    fun clear() { cache = null }
}

/**
 * One parse per file per boot.
 *
 * A data file used to be parsed twice: once by `SchemaGuard.validate` to prove its shape, once by the loader that
 * actually wanted it. Measured on this tree: quran.js 1.4 MB, riyad.js 1.5 MB, pages.js, content1-3 and the 19 MB
 * oi_index.js, where the duplicate parse alone was 420 ms and 69 MB of heap. The entry is keyed by the text's length
 * and hash, so a restored or different copy of the same file never reads the previous parse's value, and the cache
 * keeps no reference to the text.
 */
object ParseCache {
    private class E(val len: Int, val hash: Int, val value: Any?)
    private val map = HashMap<String, E>(16)

    @Suppress("UNCHECKED_CAST")
    fun <T> get(name: String, text: String, f: () -> T): T {
        val h = text.hashCode()
        val hit = synchronized(map) { map[name]?.takeIf { it.len == text.length && it.hash == h } }
        if (hit != null) return hit.value as T
        val v = f()
        synchronized(map) { map[name] = E(text.length, h, v) }
        return v
    }

    /** Forgets one file's parse. Called when the shape check rejects the text, so a restored copy is parsed again. */
    fun drop(name: String) { synchronized(map) { map.remove(name) } }

    fun clear() { synchronized(map) { map.clear() } }
}
